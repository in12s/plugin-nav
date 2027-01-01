/**
 * 与旧后台 web/admin.html 及前台 nav.html 保持一致的纯逻辑：
 * 首字/徽标、图标地址解析、搜索引擎校验、站内内容默认值、字段上限等。
 * 这些函数不依赖 DOM 或宿主，可直接在 Node 中做单元测试。
 */
import type {
  EngineErrors,
  NavAiDraftGroup,
  NavAiDraftItem,
  NavAiMode,
  NavAiResult,
  NavEngine,
  NavGroup,
  NavItem,
  NavSettings,
  NavSiteContent,
  NavSiteCustomGroup,
  NavSiteCustomItem,
  NavSiteOverride,
  NavSpec,
} from "@/types/nav";
import { normalizeTheme } from "./theme.ts";
import {
  DESIGN_ID_RE,
  MAX_DESIGNS,
  normalizeActiveDesignId,
  normalizeDesigns,
  validateDesignMeta,
} from "./designs.ts";

export const MAX_GROUPS = 30;
export const MAX_ITEMS_PER_GROUP = 60;
export const MAX_ENGINES = 20;
export const MAX_ENGINE_NAME = 20;
export const MAX_GROUP_NAME = 20;
export const MAX_ITEM_NAME = 40;
export const MAX_TITLE = 60;
export const MAX_FOOTER = 500;
export const MAX_IMAGE_BYTES = 200 * 1024;
export const MAX_SITE_TITLE = 20;
export const MAX_SITE_COUNT = 50;
export const MAX_SITE_PATH = 48;
export const MAX_SITE_CUSTOM_GROUPS = 12;
export const MAX_SITE_MANUAL_ITEMS = 50;
export const MAX_SITE_ITEM_NAME = 24;
export const MAX_SITE_OVERRIDES = 200;
/** 单个分组自定义条目顺序最多记录的 url 数量（与后端一致）。 */
export const MAX_SITE_ITEM_ORDER = 50;
/** 默认站内分组键与二级地址（与后端 NavValidator 一致）。 */
export const SITE_DEFAULT_GROUP_KEYS = ["posts", "pages", "categories", "tags"] as const;
export const SITE_DEFAULT_PATHS: Record<string, string> = {
  posts: "/archives/",
  pages: "/pages/",
  categories: "/categories/",
  tags: "/tags/",
};
export const FAVICON_SERVICE = "https://favicon.im/";
/** 后台预览默认 Logo：按 Console 所在上下文路径推导，兼容子路径部署。 */
const CONSOLE_CONTEXT_PATH = typeof window === "undefined" ? "" : window.location.pathname.replace(/\/console\/.*$/, "");
export const DEFAULT_LOGO_URL = `${CONSOLE_CONTEXT_PATH}/nav/logo.png`;

const HEX_COLOR_RE = /^#[0-9a-f]{6}$/i;
const IMAGE_DATA_RE = /^data:image\/(png|jpe?g|webp|gif);base64,/i;
const SITE_PATH_RE = /^\/[a-z0-9_-]+(\/[a-z0-9_-]+)*\/$/;
export const ACCEPTED_IMAGE_TYPES = ["image/png", "image/jpeg", "image/webp", "image/gif"];

export const SITE_CONTENT_DEFAULTS: NavSiteContent = {
  enabled: true,
  siteBaseUrl: "",
  postsEnabled: true,
  maxPosts: 12,
  postsTitle: "最新文章",
  postsPath: "/archives/",
  pagesEnabled: true,
  maxPages: 12,
  pagesTitle: "独立页面",
  pagesPath: "/pages/",
  categoriesEnabled: true,
  maxCategories: 12,
  categoriesTitle: "内容分类",
  categoriesPath: "/categories/",
  tagsEnabled: true,
  maxTags: 20,
  tagsTitle: "内容标签",
  tagsPath: "/tags/",
  customGroups: [],
  groupOrder: ["posts", "pages", "categories", "tags"],
  overrides: [],
  itemOrders: {},
};

/** 生成 8 位十六进制 id，用于新分类、新站点、新引擎（后端会再次校验并补齐）。 */
export function newId(): string {
  const bytes = new Uint8Array(4);
  if (typeof crypto !== "undefined" && crypto.getRandomValues) {
    crypto.getRandomValues(bytes);
  } else {
    for (let i = 0; i < bytes.length; i += 1) {
      bytes[i] = Math.floor(Math.random() * 256);
    }
  }
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

/** 按 Unicode 码点计算长度，与后端 runeLength 一致（emoji 算 1 个字）。 */
export function runeLength(v: string): number {
  return [...String(v ?? "")].length;
}

/** 截取前 n 个码点。 */
export function firstRunes(v: string, n: number): string {
  return [...String(v ?? "")].slice(0, n).join("");
}

/** 后端 validUrl 的简化镜像：只允许 http(s)、无空白/控制字符/引号/尖括号。 */
export function validUrl(v: string): boolean {
  const raw = String(v ?? "").trim();
  if (!raw || raw.length > 2048) return false;
  if (/[\s\u0000-\u001f\u007f"'<>\\`]/.test(raw)) return false;
  if (!/^https?:\/\//i.test(raw)) return false;
  try {
    const u = new URL(raw);
    return !!u.hostname;
  } catch {
    return false;
  }
}

/** 搜索地址允许 %s 占位符，其它地址不允许。 */
export function validEngineURL(v: string, allowPlaceholder: boolean): boolean {
  const raw = String(v ?? "").trim();
  if (!raw) return false;
  if (!allowPlaceholder && raw.includes("%s")) return false;
  return validUrl(raw.replace(/%s/g, "test"));
}

/** 图片引用：http(s) 地址或 png/jpeg/webp/gif 的 base64 data URI（与后端一致，拒绝 SVG）。 */
export function validImageRef(v: string): boolean {
  const raw = String(v ?? "").trim();
  return validUrl(raw) || IMAGE_DATA_RE.test(raw);
}

export function isHexColor(v: string): boolean {
  return HEX_COLOR_RE.test(String(v ?? ""));
}

/** 把用户填写的域名整理成纯主机名，与后端 faviconHost 一致。 */
export function iconHostOf(raw: string): string {
  let h = String(raw ?? "").trim();
  if (!h) return "";
  const scheme = h.indexOf("://");
  if (scheme >= 0) h = h.slice(scheme + 3);
  if (h.startsWith("//")) h = h.slice(2);
  const cut = h.search(/[/?#]/);
  if (cut >= 0) h = h.slice(0, cut);
  return h.trim().replace(/\/+$/g, "");
}

/** 徽标首字：优先自定义首字，其次名称里第一个字母/数字，都没有时用「·」。 */
export function letterOf(item: Pick<NavItem, "initial" | "name">): string {
  const initial = String(item.initial ?? "").trim();
  if (initial) return [...initial][0].toUpperCase();
  for (const ch of String(item.name ?? "")) {
    if (/[\p{L}\p{N}]/u.test(ch)) return ch.toUpperCase();
  }
  return "·";
}

/** 站点徽标的图标地址：单独设置的图标始终生效；按域名取 favicon 仅在开关开启时使用。 */
export function iconSrcOf(
  item: Pick<NavItem, "icon" | "iconHost">,
  faviconEnabled: boolean
): string {
  const icon = String(item.icon ?? "").trim();
  if (icon) return icon;
  if (!faviconEnabled) return "";
  const host = iconHostOf(item.iconHost);
  return host ? `${FAVICON_SERVICE}${encodeURIComponent(host)}?size=64` : "";
}

/** 徽标底色（无底色时返回空串）与首字颜色（未设置时：有底色默认白色，否则空）。 */
export function badgeColors(item: Pick<NavItem, "tint" | "letterColor">): {
  tint: string;
  letterColor: string;
} {
  const tint = isHexColor(item.tint) ? item.tint : "";
  const letterColor = isHexColor(item.letterColor)
    ? item.letterColor
    : tint
      ? "#ffffff"
      : "";
  return { tint, letterColor };
}

/** 搜索引擎预览地址（与旧后台 engineFavicon 一致）。 */
export function engineFavicon(e: Pick<NavEngine, "icon" | "home" | "search">, faviconEnabled: boolean): string {
  const icon = String(e.icon ?? "").trim();
  if (icon) return icon;
  if (!faviconEnabled) return "";
  const raw = String(e.home || e.search || "").replace(/%s/g, "q");
  if (!raw) return "";
  try {
    const host = new URL(raw).hostname;
    return host ? `${FAVICON_SERVICE}${host}?size=64` : "";
  } catch {
    return "";
  }
}

export function isEngineOn(e: Pick<NavEngine, "enabled">): boolean {
  return e.enabled !== false;
}

/** 搜索引擎字段校验：返回 { 字段名: 错误文案 }，无错误时为空对象。 */
export function engineErrors(e: Pick<NavEngine, "name" | "search" | "home" | "icon">): EngineErrors {
  const errs: EngineErrors = {};
  if (!String(e.name ?? "").trim()) errs.name = "请填写搜索引擎名称";
  const s = String(e.search ?? "").trim();
  if (!s) errs.search = "请填写搜索地址，例如 https://www.bing.com/search?q=";
  else if (!validEngineURL(s, true)) errs.search = "搜索地址需为 http:// 或 https:// 开头的网址";
  if (String(e.home ?? "").trim() && !validEngineURL(e.home, false)) {
    errs.home = "主页地址需为 http:// 或 https:// 开头的网址";
  }
  const ic = String(e.icon ?? "").trim();
  if (ic && !validEngineURL(ic, false) && !IMAGE_DATA_RE.test(ic)) {
    errs.icon = "图标地址需为 http(s) 链接或以 data:image/png、jpeg、webp、gif 开头";
  }
  return errs;
}

export function firstEngineError(errs: EngineErrors): string {
  return errs.name || errs.search || errs.home || errs.icon || "";
}

/** 站内分组二级地址归一：补前导/末尾斜杠并折叠多余斜杠；空值返回 fallback。 */
export function normalizeSitePath(v: unknown, fallback: string): string {
  const raw = String(v ?? "").trim();
  if (!raw) return fallback;
  let p = raw;
  if (!p.startsWith("/")) p = "/" + p;
  if (!p.endsWith("/")) p = p + "/";
  p = p.replace(/\/{2,}/g, "/");
  return p;
}

/** 站内分组二级地址校验：返回中文错误，通过时返回空串（与后端 NavValidator.sitePath 一致）。 */
export function sitePathError(v: unknown): string {
  const raw = String(v ?? "").trim();
  if (!raw) return "";
  let p = raw;
  if (!p.startsWith("/")) p = "/" + p;
  if (!p.endsWith("/")) p = p + "/";
  p = p.replace(/\/{2,}/g, "/");
  if (p.length > MAX_SITE_PATH) {
    return `站内内容分组二级地址「${raw}」过长（最多 ${MAX_SITE_PATH} 个字符）`;
  }
  if (p !== "/" && !SITE_PATH_RE.test(p)) {
    return `站内内容分组二级地址「${raw}」不合法，只能包含小写字母、数字、- 与 _，并以 / 开头和结尾`;
  }
  return "";
}

/* ---------------- 站内内容链接基址（博客站点地址） ---------------- */

/** 博客站点地址最大长度（与后端 MAX_SITE_BASE_URL 一致）。 */
export const MAX_SITE_BASE_URL = 300;
/** 常见二级公共后缀：这些后缀下主域名保留三段（例如 liix.com.cn / example.co.jp）。 */
const SECOND_LEVEL_SUFFIXES = new Set([
  "com.cn", "net.cn", "org.cn", "gov.cn", "edu.cn", "ac.cn",
  "com.hk", "net.hk", "org.hk", "edu.hk", "gov.hk",
  "com.tw", "net.tw", "org.tw", "edu.tw", "gov.tw",
  "com.mo", "net.mo", "org.mo", "edu.mo", "gov.mo",
  "co.jp", "ne.jp", "or.jp", "ac.jp", "go.jp",
  "co.uk", "org.uk", "ac.uk", "gov.uk",
  "com.au", "net.au", "org.au", "edu.au", "gov.au",
  "co.kr", "or.kr", "ac.kr", "go.kr",
  "com.sg", "net.sg", "org.sg", "edu.sg", "gov.sg",
  "com.br", "net.br", "org.br", "com.mx", "com.tr", "com.ru", "com.ua", "co.in", "co.nz", "co.za", "co.id",
]);
const SITE_HOST_RE = /^[a-z0-9._\-]+$/;
const SITE_BASE_URL_ERROR = "博客站点地址不合法（仅支持 http:// 或 https:// 域名，例如 https://liix.cn）";
const SITE_BASE_RAW_ERROR = /[\s\u0000-\u001f\u007f"'<>\\`]/;

/**
 * 取主机名的主域名：IPv4 / localhost / IPv6 原样返回；一般域名保留后两段（nav.liix.cn → liix.cn），
 * 命中常见二级公共后缀时保留后三段（blog.liix.com.cn → liix.com.cn）。与后端 NavValidator.mainDomain 一致。
 */
export function mainDomainOf(host: string): string {
  const h = String(host ?? "").trim().toLowerCase();
  if (!h || h.startsWith("[") || h.includes(":") || h === "localhost") return h;
  const parts = h.split(".");
  if (parts.length <= 2) return h;
  const ipv4 = parts.length === 4 && parts.every((p) => /^\d{1,3}$/.test(p));
  if (ipv4) return h;
  const lastTwo = `${parts[parts.length - 2]}.${parts[parts.length - 1]}`;
  if (SECOND_LEVEL_SUFFIXES.has(lastTwo) && parts.length >= 3) {
    return `${parts[parts.length - 3]}.${lastTwo}`;
  }
  return lastTwo;
}

/**
 * 解析博客站点地址：返回规范化结果或错误文案。
 * 允许省略协议（默认补 https://）；只接受 http/https 域名，统一整理为 `scheme://host[:port]`
 * （小写、去路径 / 查询 / 末尾斜杠、去默认端口、拒绝用户名密码）。
 */
export function parseSiteBaseUrl(v: unknown): { ok: boolean; base: string; error: string } {
  const raw = String(v ?? "").trim();
  if (!raw) return { ok: true, base: "", error: "" };
  const fail = (error: string) => ({ ok: false, base: raw, error });
  if (raw.length > MAX_SITE_BASE_URL) {
    return fail(`博客站点地址过长（最多 ${MAX_SITE_BASE_URL} 个字符）`);
  }
  if (SITE_BASE_RAW_ERROR.test(raw)) return fail(SITE_BASE_URL_ERROR);
  const lower = raw.toLowerCase();
  let u = raw;
  if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
    if (raw.includes("://")) return fail(SITE_BASE_URL_ERROR);
    u = `https://${raw}`;
  }
  const idx = u.indexOf("://");
  const scheme = u.slice(0, idx).toLowerCase();
  if (scheme !== "http" && scheme !== "https") return fail(SITE_BASE_URL_ERROR);
  let rest = u.slice(idx + 3);
  const cut = rest.search(/[/?#]/);
  if (cut >= 0) rest = rest.slice(0, cut);
  if (rest.includes("@")) return fail("博客站点地址不合法（不能包含用户名或密码）");
  let host = rest;
  let portText = "";
  if (host.startsWith("[")) {
    const end = host.indexOf("]");
    if (end > 0 && end + 1 < host.length && host[end + 1] === ":") {
      portText = host.slice(end + 2);
    }
    host = end > 0 ? host.slice(0, end + 1) : host;
  } else {
    const colon = host.lastIndexOf(":");
    if (colon > 0 && host.indexOf(":") === colon) {
      portText = host.slice(colon + 1);
      host = host.slice(0, colon);
    }
  }
  host = host.toLowerCase();
  if (
    !host ||
    !SITE_HOST_RE.test(host) ||
    host.startsWith(".") ||
    host.startsWith("-") ||
    host.endsWith(".") ||
    host.endsWith("-")
  ) {
    return fail(SITE_BASE_URL_ERROR);
  }
  let port = -1;
  if (portText) {
    if (!/^\d+$/.test(portText)) return fail(SITE_BASE_URL_ERROR);
    port = Number(portText);
    if (port < 1 || port > 65535) return fail(SITE_BASE_URL_ERROR);
  }
  const defaultPort = port < 0 || (scheme === "http" && port === 80) || (scheme === "https" && port === 443);
  return { ok: true, base: `${scheme}://${host}${defaultPort ? "" : `:${port}`}`, error: "" };
}

/** 博客站点地址归一键：空值返回空串；合法值返回规范化基址；非法值原样保留，交给校验报错。 */
export function normalizeSiteBaseUrl(v: unknown): string {
  return parseSiteBaseUrl(v).base;
}

/** 博客站点地址校验：返回中文错误，通过时返回空串（与后端 NavValidator.siteBaseUrl 一致）。 */
export function siteBaseUrlError(v: unknown): string {
  return parseSiteBaseUrl(v).error;
}

/**
 * 默认博客站点基址：由导航站访问地址推导，只保留主域名（nav.liix.cn → liix.cn），
 * 保留显式非默认端口；IP、localhost 原样保留。与后端 NavValidator.defaultSiteBase 一致。
 */
export function defaultSiteBaseOf(scheme: string, hostHeader: string): string {
  let s = String(scheme ?? "").trim().toLowerCase();
  if (s !== "http" && s !== "https") s = "https";
  let h = String(hostHeader ?? "").trim();
  if (!h) return "";
  const at = h.lastIndexOf("@");
  if (at >= 0) h = h.slice(at + 1);
  let host = h;
  let port = -1;
  if (host.startsWith("[")) {
    const end = host.indexOf("]");
    if (end > 0 && end + 1 < host.length && host[end + 1] === ":") port = Number(host.slice(end + 2)) || -1;
    if (end > 0) host = host.slice(0, end + 1);
  } else {
    const colon = host.lastIndexOf(":");
    if (colon > 0 && host.indexOf(":") === colon) {
      port = /^\d+$/.test(host.slice(colon + 1)) ? Number(host.slice(colon + 1)) : -1;
      host = host.slice(0, colon);
    }
  }
  host = host.toLowerCase();
  if (!host || !/^[a-z0-9._\-\[\]:]+$/.test(host)) return "";
  const main = mainDomainOf(host);
  const validPort = port > 0 && port <= 65535 ? port : -1;
  const defaultPort = validPort < 0 || (s === "http" && validPort === 80) || (s === "https" && validPort === 443);
  return `${s}://${main}${defaultPort ? "" : `:${validPort}`}`;
}

/** 当前导航站地址推导出的默认博客站点基址（仅浏览器端可用，SSR/Node 下返回空串）。 */
export function defaultSiteBaseFromLocation(): string {
  if (typeof window === "undefined" || !window.location) return "";
  const { protocol, host } = window.location;
  return defaultSiteBaseOf(protocol.replace(/:$/, ""), host);
}

/**
 * 把站内自动条目的链接拼接到基址上（与后端 NavSiteContentService.joinBase 一致）：
 * 基址为空时原样返回；条目已是绝对地址时保持原样；相对路径与基址拼接为绝对地址。
 */
export function resolveSiteLink(base: string, url: string): string {
  const b = String(base ?? "").trim().replace(/\/+$/, "");
  const u = String(url ?? "").trim();
  if (!b) return u;
  if (/^https?:\/\//i.test(u)) return u;
  let path = u;
  const m = /^https?:\/\/[^/?#]*(.*)$/i.exec(u);
  if (m) path = m[1] || "";
  path = path.replace(/[?#].*$/, "");
  if (!path) return b;
  return b + (path.startsWith("/") ? path : `/${path}`);
}

/** 补齐站内内容导航缺省字段（旧配置没有 siteContent 时也安全）。 */
export function normalizeSiteContent(raw: Partial<NavSiteContent> | null | undefined): NavSiteContent {
  const src = (raw ?? {}) as Partial<NavSiteContent> & Record<string, unknown>;
  const bool = (v: unknown, fallback: boolean) => (v === false ? false : v === true ? true : fallback);
  const title = (v: unknown, fallback: string) => {
    const t = String(v ?? "").trim();
    return t ? t : fallback;
  };
  const count = (v: unknown, fallback: number) => {
    const n = Number(v);
    return Number.isFinite(n) && n > 0 ? Math.min(MAX_SITE_COUNT, Math.floor(n)) : fallback;
  };
  const defaultKeys: readonly string[] = SITE_DEFAULT_GROUP_KEYS;

  // 自定义分组：补齐 id、标题、二级地址、条数与手动条目（与后端 normalizeSiteContent 对齐）
  const seenIds = new Set<string>();
  const customGroups: NavSiteCustomGroup[] = [];
  for (const g of Array.isArray(src.customGroups) ? src.customGroups : []) {
    if (!g || typeof g !== "object") continue;
    const gs = g as Partial<NavSiteCustomGroup> & Record<string, unknown>;
    let gid = String(gs.id ?? "").trim();
    if (!gid || gid.length > 40 || defaultKeys.includes(gid) || seenIds.has(gid)) gid = newId();
    seenIds.add(gid);
    const seenItemIds = new Set<string>();
    const items: NavSiteCustomItem[] = [];
    for (const it of Array.isArray(gs.items) ? gs.items : []) {
      if (!it || typeof it !== "object") continue;
      const is = it as Partial<NavSiteCustomItem>;
      let iid = String(is.id ?? "").trim();
      if (!iid || iid.length > 40 || seenItemIds.has(iid)) iid = newId();
      seenItemIds.add(iid);
      const item: NavSiteCustomItem = {
        id: iid,
        name: String(is.name ?? "").trim(),
        url: String(is.url ?? "").trim(),
      };
      if (is.hidden === true) item.hidden = true;
      items.push(item);
    }
    customGroups.push({
      id: gid,
      title: title(gs.title, "自定义分组"),
      path: normalizeSitePath(gs.path, ""),
      enabled: bool(gs.enabled, true),
      maxItems: count(gs.maxItems, 12),
      items,
    });
  }

  // 分组排序：只保留存在的分组键，并补齐四默认分组与自定义分组
  const validKeys = new Set<string>([...SITE_DEFAULT_GROUP_KEYS, ...customGroups.map((g) => g.id)]);
  const groupOrder: string[] = [];
  const pushOrder = (k: unknown) => {
    const key = String(k ?? "").trim();
    if (validKeys.has(key) && !groupOrder.includes(key)) groupOrder.push(key);
  };
  const rawOrder = Array.isArray(src.groupOrder) ? src.groupOrder : [];
  if (rawOrder.length === 0) {
    SITE_DEFAULT_GROUP_KEYS.forEach(pushOrder);
  } else {
    rawOrder.forEach(pushOrder);
  }
  SITE_DEFAULT_GROUP_KEYS.forEach(pushOrder);
  customGroups.forEach((g) => pushOrder(g.id));

  // 条目覆盖：去掉空 url / 重复 url 与无实际改动的项
  const overrides: NavSiteOverride[] = [];
  const seenUrls = new Set<string>();
  for (const o of Array.isArray(src.overrides) ? src.overrides : []) {
    if (!o || typeof o !== "object") continue;
    const os = o as Partial<NavSiteOverride>;
    const url = String(os.url ?? "").trim();
    if (!url || url.length > 2048 || seenUrls.has(url)) continue;
    seenUrls.add(url);
    const ovTitle = String(os.title ?? "").trim();
    const ovLink = String(os.link ?? "").trim();
    const hidden = os.hidden === true;
    // pinned 三态：true 置顶、false 显式取消内容自带置顶、缺省跟随内容
    const pinned = typeof os.pinned === "boolean" ? os.pinned : undefined;
    if (!hidden && pinned === undefined && !ovTitle && !ovLink) continue;
    const ov: NavSiteOverride = { url };
    if (hidden) ov.hidden = true;
    if (pinned !== undefined) ov.pinned = pinned;
    if (ovTitle) ov.title = ovTitle;
    if (ovLink) ov.link = ovLink;
    overrides.push(ov);
  }

  // 分组内条目自定义顺序：只保留存在的分组键，url 去空白 / 去空 / 去重，单组最多 50 条
  const itemOrders: Record<string, string[]> = {};
  if (src.itemOrders && typeof src.itemOrders === "object") {
    for (const [k, list] of Object.entries(src.itemOrders as Record<string, unknown>)) {
      const key = String(k ?? "").trim();
      if (!validKeys.has(key) || !Array.isArray(list)) continue;
      const urls: string[] = [];
      for (const raw of list) {
        const u = String(raw ?? "").trim();
        if (!u || u.length > 2048 || urls.includes(u)) continue;
        if (urls.length >= MAX_SITE_ITEM_ORDER) break;
        urls.push(u);
      }
      if (urls.length) itemOrders[key] = urls;
    }
  }

  return {
    enabled: bool(src.enabled, SITE_CONTENT_DEFAULTS.enabled),
    siteBaseUrl: normalizeSiteBaseUrl(src.siteBaseUrl),
    postsEnabled: bool(src.postsEnabled, SITE_CONTENT_DEFAULTS.postsEnabled),
    maxPosts: count(src.maxPosts, SITE_CONTENT_DEFAULTS.maxPosts),
    postsTitle: title(src.postsTitle, SITE_CONTENT_DEFAULTS.postsTitle),
    postsPath: normalizeSitePath(src.postsPath, SITE_CONTENT_DEFAULTS.postsPath),
    pagesEnabled: bool(src.pagesEnabled, SITE_CONTENT_DEFAULTS.pagesEnabled),
    maxPages: count(src.maxPages, SITE_CONTENT_DEFAULTS.maxPages),
    pagesTitle: title(src.pagesTitle, SITE_CONTENT_DEFAULTS.pagesTitle),
    pagesPath: normalizeSitePath(src.pagesPath, SITE_CONTENT_DEFAULTS.pagesPath),
    categoriesEnabled: bool(src.categoriesEnabled, SITE_CONTENT_DEFAULTS.categoriesEnabled),
    maxCategories: count(src.maxCategories, SITE_CONTENT_DEFAULTS.maxCategories),
    categoriesTitle: title(src.categoriesTitle, SITE_CONTENT_DEFAULTS.categoriesTitle),
    categoriesPath: normalizeSitePath(src.categoriesPath, SITE_CONTENT_DEFAULTS.categoriesPath),
    tagsEnabled: bool(src.tagsEnabled, SITE_CONTENT_DEFAULTS.tagsEnabled),
    maxTags: count(src.maxTags, SITE_CONTENT_DEFAULTS.maxTags),
    tagsTitle: title(src.tagsTitle, SITE_CONTENT_DEFAULTS.tagsTitle),
    tagsPath: normalizeSitePath(src.tagsPath, SITE_CONTENT_DEFAULTS.tagsPath),
    customGroups,
    groupOrder,
    overrides,
    itemOrders,
  };
}

/** 补齐整份配置缺省值，保证界面里每个字段都可读写。 */
export function normalizeSpec(raw: Partial<NavSpec> | null | undefined): NavSpec {
  const src = raw ?? {};
  const s = (src.settings ?? {}) as Partial<NavSettings>;
  const theme = normalizeTheme(s.theme);
  const designs = normalizeDesigns(s.designs);
  const activeDesignId = normalizeActiveDesignId(s.activeDesignId, designs, theme);
  const settings: NavSettings = {
    title: String(s.title ?? ""),
    footer: String(s.footer ?? ""),
    logo: String(s.logo ?? ""),
    showClock: s.showClock !== false,
    iconMode: "letter",
    faviconEnabled: s.faviconEnabled === true,
    engineFaviconEnabled: s.engineFaviconEnabled === true,
    engines: Array.isArray(s.engines)
      ? s.engines.map((e) => ({
          id: String(e.id || newId()),
          name: String(e.name ?? ""),
          search: String(e.search ?? ""),
          home: String(e.home ?? ""),
          icon: String(e.icon ?? ""),
          enabled: e.enabled !== false,
        }))
      : [],
    siteContent: normalizeSiteContent(s.siteContent),
    theme,
    designs,
    activeDesignId,
  };
  const groups: NavGroup[] = Array.isArray(src.groups)
    ? src.groups.map((g) => ({
        id: String(g.id || newId()),
        name: String(g.name ?? ""),
        disabled: g.disabled === true,
        items: Array.isArray(g.items)
          ? g.items.map((it) => ({
              id: String(it.id || newId()),
              name: String(it.name ?? ""),
              url: String(it.url ?? ""),
              icon: String(it.icon ?? ""),
              iconHost: String(it.iconHost ?? ""),
              tint: String(it.tint ?? ""),
              letterColor: String(it.letterColor ?? ""),
              initial: String(it.initial ?? ""),
              disabled: it.disabled === true,
            }))
          : [],
      }))
    : [];
  return {
    settings,
    groups,
    updatedAt: String(src.updatedAt ?? ""),
    rev: Number(src.rev ?? 0),
  };
}

/** 分类下站点统计：总数与禁用数。 */
export function groupStats(group: Pick<NavGroup, "items">): { total: number; disabled: number } {
  const items = group.items ?? [];
  return { total: items.length, disabled: items.filter((it) => it.disabled).length };
}

/** 复制站点时生成的新名称：追加「 副本」，超过 40 字截断。 */
export function copyItemName(name: string): string {
  const base = String(name ?? "").trim() || "新站点";
  return firstRunes(`${base} 副本`, MAX_ITEM_NAME);
}

/** 校验待上传的图片文件：返回中文错误，通过时返回空串（与旧后台提示一致）。 */
export function checkImageFile(file: { type: string; size: number } | null | undefined): string {
  if (!file) return "";
  if (!ACCEPTED_IMAGE_TYPES.includes(String(file.type || "").toLowerCase())) {
    return "仅支持 PNG / JPEG / WebP / GIF 图片";
  }
  if (file.size > MAX_IMAGE_BYTES) {
    return "图片太大，请选择 200KB 以内的图片";
  }
  return "";
}

/** 站内内容分组条数输入：空串按 0（交给后端补默认值），其余夹到 1~50。 */
export function parseSiteCount(raw: string): number {
  const t = String(raw ?? "").trim();
  if (t === "") return 0;
  const n = Number.parseInt(t, 10);
  if (!Number.isFinite(n)) return 0;
  return Math.max(1, Math.min(MAX_SITE_COUNT, n));
}

/** 把后端返回的 ISO 时间显示成「YYYY-MM-DD HH:mm」，解析失败返回空串。 */
export function formatTime(iso: string): string {
  const raw = String(iso ?? "").trim();
  if (!raw) return "";
  const d = new Date(raw);
  if (Number.isNaN(d.getTime())) return "";
  const p = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`;
}

/** 把字符串中出现的链接拆出来，用于在后台页脚里渲染可点击链接（与前台一致）。 */
export interface FooterSegment {
  text: string;
  href?: string;
}

const FOOTER_LINK_RE =
  /https?:\/\/[^\s<>"']+|(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,}(?:\/[^\s<>"']*)?/gi;
/** 链接末尾允许剥离的标点（中英文）与粘连在后的中文标点之后的文字。 */
const FOOTER_TAIL_RE = /[.,;:!?)\]）】》」，。；：！？、'"]+$/;
/** 中文标点：出现在链接片段中间时，从这里截断，避免把「。或者」吞进链接；不误伤中文路径。 */
const FOOTER_CJK_PUNCT_RE = /[。，、；：！？）」』】》〉]/;

export function parseFooterLinks(text: string): FooterSegment[] {
  const src = String(text ?? "");
  const out: FooterSegment[] = [];
  let last = 0;
  FOOTER_LINK_RE.lastIndex = 0;
  let m: RegExpExecArray | null;
  while ((m = FOOTER_LINK_RE.exec(src))) {
    if (m.index > last) out.push({ text: src.slice(last, m.index) });
    let raw = m[0];
    let tail = "";
    // 链接后面如果粘连着以中文标点开头的内容（如「https://a.com。或者」），从该标点起剥离
    const pm = raw.match(FOOTER_CJK_PUNCT_RE);
    if (pm && pm.index !== undefined && pm.index > 0) {
      tail = raw.slice(pm.index);
      raw = raw.slice(0, pm.index);
    }
    const tm = raw.match(FOOTER_TAIL_RE);
    if (tm) {
      tail = tm[0] + tail;
      raw = raw.slice(0, raw.length - tm[0].length);
    }
    if (raw) {
      out.push({ text: raw, href: /^https?:\/\//i.test(raw) ? raw : `https://${raw}` });
    }
    if (tail) out.push({ text: tail });
    last = m.index + m[0].length;
  }
  if (last < src.length) out.push({ text: src.slice(last) });
  return out;
}

/**
 * 把保存后后端规范化过的配置原地同步到当前编辑对象：
 * 尽量保留站点与分类对象的引用，避免列表重建导致展开/选中状态丢失；结构变化（如 id 被重新生成）时整体替换。
 */
export function syncSpecInPlace(target: NavSpec, next: NavSpec): void {
  target.updatedAt = next.updatedAt;
  target.rev = next.rev;

  const s = target.settings;
  const ns = next.settings;
  s.title = ns.title;
  s.footer = ns.footer;
  s.logo = ns.logo;
  s.showClock = ns.showClock;
  s.iconMode = ns.iconMode;
  s.faviconEnabled = ns.faviconEnabled;
  s.engineFaviconEnabled = ns.engineFaviconEnabled;
  s.engines = ns.engines.map((e) => ({ ...e }));
  Object.assign(s.siteContent, ns.siteContent);
  s.theme = normalizeTheme(ns.theme);
  s.designs = normalizeDesigns(ns.designs);
  s.activeDesignId = ns.activeDesignId;

  const sameShape =
    target.groups.length === next.groups.length &&
    target.groups.every(
      (g, i) =>
        g.id === next.groups[i].id &&
        g.items.length === next.groups[i].items.length &&
        g.items.every((it, j) => it.id === next.groups[i].items[j].id)
    );
  if (!sameShape) {
    target.groups = next.groups;
    return;
  }
  target.groups.forEach((g, i) => {
    const ng = next.groups[i];
    g.name = ng.name;
    g.disabled = ng.disabled;
    g.items.forEach((it, j) => {
      const ni = ng.items[j];
      it.name = ni.name;
      it.url = ni.url;
      it.icon = ni.icon;
      it.iconHost = ni.iconHost;
      it.tint = ni.tint;
      it.letterColor = ni.letterColor;
      it.initial = ni.initial;
      it.disabled = ni.disabled;
    });
  });
}

/** 保存前在前端做一层快速校验：返回中文错误，无错误返回空串。 */
export function validateSpec(spec: NavSpec): string {
  const s = spec.settings;
  if (spec.groups.length === 0) return "至少保留一个分类";
  if (spec.groups.length > MAX_GROUPS) return `分类不能超过 ${MAX_GROUPS} 个`;
  if (runeLength(String(s.title).trim()) > MAX_TITLE) return `页面标题过长（最多 ${MAX_TITLE} 字）`;
  if (runeLength(String(s.footer).trim()) > MAX_FOOTER) return `页脚文字过长（最多 ${MAX_FOOTER} 字）`;
  if (s.logo.trim() && !validImageRef(s.logo)) {
    return "网站 Logo 地址不合法（需为 http://、https:// 或 png/jpeg/webp/gif 的 data:image/ 地址）";
  }
  if (s.engines.length > MAX_ENGINES) return `搜索引擎不能超过 ${MAX_ENGINES} 个`;
  if (!s.engines.some(isEngineOn)) return "至少开启一个搜索引擎";
  for (const e of s.engines) {
    const errs = engineErrors(e);
    const first = firstEngineError(errs);
    if (first) return `搜索引擎「${e.name || "未命名"}」：${first}`;
  }
  for (const g of spec.groups) {
    const name = String(g.name ?? "").trim();
    if (!name) return "分类名称不能为空";
    if (runeLength(name) > MAX_GROUP_NAME) return `分类「${name}」名称过长（最多 ${MAX_GROUP_NAME} 字）`;
    if (g.items.length > MAX_ITEMS_PER_GROUP) {
      return `分类「${name}」站点过多（最多 ${MAX_ITEMS_PER_GROUP} 个）`;
    }
    for (const it of g.items) {
      const itemName = String(it.name ?? "").trim();
      if (!itemName) return `分类「${name}」中有站点缺少名称`;
      if (runeLength(itemName) > MAX_ITEM_NAME) return `站点「${itemName}」名称过长`;
      if (!validUrl(it.url)) {
        return `站点「${itemName}」的链接不合法（需以 http:// 或 https:// 开头）`;
      }
      if (String(it.icon ?? "").trim() && !validImageRef(it.icon)) {
        return `站点「${itemName}」的图标地址不合法（需为 http://、https:// 或 png/jpeg/webp/gif 的 data:image/ 地址）`;
      }
    }
  }
  if (s.designs.length > MAX_DESIGNS) return `页面设计最多 ${MAX_DESIGNS} 个`;
  const seenDesignIds = new Set<string>();
  for (const d of s.designs) {
    const metaError = validateDesignMeta(d.name, d.description);
    if (metaError) return `页面设计「${String(d.name ?? "").trim() || "未命名"}」：${metaError}`;
    if (!DESIGN_ID_RE.test(d.id)) return `页面设计「${d.name}」的标识不合法`;
    if (seenDesignIds.has(d.id)) return `页面设计「${d.name}」的标识重复`;
    seenDesignIds.add(d.id);
  }
  const sc = s.siteContent;
  const baseErr = siteBaseUrlError(sc.siteBaseUrl);
  if (baseErr) return baseErr;
  if (sc.enabled) {
    const titles: Array<[string, string]> = [
      [sc.postsTitle, "最新文章"],
      [sc.pagesTitle, "独立页面"],
      [sc.categoriesTitle, "内容分类"],
      [sc.tagsTitle, "内容标签"],
    ];
    for (const [t] of titles) {
      if (runeLength(String(t ?? "").trim()) > MAX_SITE_TITLE) {
        return `站内内容分组标题「${String(t ?? "").trim()}」过长（最多 ${MAX_SITE_TITLE} 字）`;
      }
    }
    for (const n of [sc.maxPosts, sc.maxPages, sc.maxCategories, sc.maxTags]) {
      // 0 表示留空，后端会按默认条数补齐（旧后台行为一致）
      if (!Number.isFinite(n) || n < 0 || n > MAX_SITE_COUNT) {
        return "站内内容分组最多显示条数需在 1~50 之间";
      }
    }
    // 四个默认分组的二级地址：格式、长度与唯一性（默认键顺序与后端一致）
    const defaultPaths: Array<[string, string]> = [
      [sc.postsPath, "最新文章"],
      [sc.pagesPath, "独立页面"],
      [sc.categoriesPath, "内容分类"],
      [sc.tagsPath, "内容标签"],
    ];
    const seenPaths = new Set<string>();
    const pathKeys = ["posts", "pages", "categories", "tags"];
    for (let i = 0; i < defaultPaths.length; i += 1) {
      const [raw] = defaultPaths[i];
      const pathErr = sitePathError(raw);
      if (pathErr) return pathErr;
      const norm = normalizeSitePath(raw, SITE_DEFAULT_PATHS[pathKeys[i]]);
      if (seenPaths.has(norm)) {
        return `站内内容分组二级地址「${norm}」重复，请为每个分组设置不同的二级地址`;
      }
      seenPaths.add(norm);
    }
    // 自定义分组
    const customGroups = Array.isArray(sc.customGroups) ? sc.customGroups : [];
    if (customGroups.length > MAX_SITE_CUSTOM_GROUPS) {
      return `站内内容自定义分组不能超过 ${MAX_SITE_CUSTOM_GROUPS} 个`;
    }
    for (const g of customGroups) {
      const gTitle = String(g.title ?? "").trim() || "自定义分组";
      if (runeLength(gTitle) > MAX_SITE_TITLE) {
        return `站内内容分组标题「${gTitle}」过长（最多 ${MAX_SITE_TITLE} 字）`;
      }
      const gPath = g.path;
      if (!String(gPath ?? "").trim()) {
        return `站内内容分组「${gTitle}」的二级地址不能为空`;
      }
      const pathErr = sitePathError(gPath);
      if (pathErr) return pathErr;
      const norm = normalizeSitePath(gPath, "/");
      if (seenPaths.has(norm)) {
        return `站内内容分组二级地址「${norm}」重复，请为每个分组设置不同的二级地址`;
      }
      seenPaths.add(norm);
      const max = Number(g.maxItems);
      // 0 表示留空，后端会按默认 12 条补齐
      if (!Number.isFinite(max) || max < 0 || max > MAX_SITE_COUNT) {
        return "站内内容分组最多显示条数需在 1~50 之间";
      }
      const items = Array.isArray(g.items) ? g.items : [];
      if (items.length > MAX_SITE_MANUAL_ITEMS) {
        return `站内内容分组「${gTitle}」手动条目不能超过 ${MAX_SITE_MANUAL_ITEMS} 个`;
      }
      for (const it of items) {
        const itemName = String(it.name ?? "").trim();
        if (!itemName) return `站内内容分组「${gTitle}」中有手动条目缺少名称`;
        if (runeLength(itemName) > MAX_SITE_ITEM_NAME) {
          return `站内内容分组「${gTitle}」手动条目名称「${itemName}」过长（最多 ${MAX_SITE_ITEM_NAME} 字）`;
        }
        if (!validUrl(it.url)) {
          return `站内内容分组「${gTitle}」手动条目「${itemName}」的链接不合法（需以 http:// 或 https:// 开头）`;
        }
      }
    }
    // 条目覆盖
    const overrides = Array.isArray(sc.overrides) ? sc.overrides : [];
    if (overrides.length > MAX_SITE_OVERRIDES) {
      return `站内内容条目覆盖设置不能超过 ${MAX_SITE_OVERRIDES} 条`;
    }
    for (const ov of overrides) {
      const url = String(ov.url ?? "").trim();
      if (!url || url.length > 2048) continue;
      const ovTitle = String(ov.title ?? "").trim();
      if (runeLength(ovTitle) > MAX_SITE_ITEM_NAME) {
        return `站内内容条目名称「${ovTitle}」过长（最多 ${MAX_SITE_ITEM_NAME} 字）`;
      }
      const link = String(ov.link ?? "").trim();
      if (link && !validUrl(link)) {
        return `站内内容条目「${ovTitle || url}」的链接不合法（需以 http:// 或 https:// 开头）`;
      }
    }
  }
  return "";
}

/* ============ AI 创作：草稿转换与应用 ============ */

export interface AppliedDraft {
  groups: NavGroup[];
  summary: {
    addedGroups: number;
    mergedGroups: number;
    addedItems: number;
    skippedDuplicates: number;
    renamedGroups: string[];
  };
}

/** 把后端返回的草稿结果转成带勾选状态的界面草稿（默认全部选中）。 */
export function toDraftGroups(result: Pick<NavAiResult, "groups">): NavAiDraftGroup[] {
  const list = Array.isArray(result?.groups) ? result.groups : [];
  return list.map((g) => ({
    id: String(g.id || newId()),
    name: String(g.name ?? "").trim(),
    items: (Array.isArray(g.items) ? g.items : []).map((it) => ({
      id: String(it.id || newId()),
      name: String(it.name ?? "").trim(),
      url: String(it.url ?? "").trim(),
      selected: true,
    })),
  }));
}

/** 在现有分类里为同名新分类找可用名称：「原名 2」「原名 3」…，不超过 20 字。 */
function uniqueGroupName(base: string, used: Set<string>): string {
  const clean = firstRunes(String(base ?? "").trim() || "新分类", MAX_GROUP_NAME);
  if (!used.has(clean.toLowerCase())) return clean;
  for (let n = 2; n < 1000; n += 1) {
    const suffix = ` ${n}`;
    const candidate = `${firstRunes(clean, MAX_GROUP_NAME - suffix.length)}${suffix}`.trim();
    if (!used.has(candidate.toLowerCase())) return candidate;
  }
  return firstRunes(`${clean} ${newId()}`, MAX_GROUP_NAME);
}

/** URL 去重键：忽略协议、大小写、www. 前缀、片段与末尾斜杠（与后端 dedupeKey 一致）。 */
export function draftUrlKey(url: string): string {
  let u = String(url ?? "").trim();
  const hash = u.indexOf("#");
  if (hash >= 0) u = u.slice(0, hash);
  const scheme = u.indexOf("://");
  if (scheme >= 0) u = u.slice(scheme + 3);
  const slash = u.indexOf("/");
  let host = (slash >= 0 ? u.slice(0, slash) : u).toLowerCase();
  let path = slash >= 0 ? u.slice(slash) : "";
  if (host.startsWith("www.")) host = host.slice(4);
  path = path.replace(/\/+$/g, "");
  return host + path;
}

function draftItemToNavItem(it: Pick<NavAiDraftItem, "id" | "name" | "url">): NavItem {
  return {
    id: String(it.id || newId()),
    name: firstRunes(String(it.name ?? "").trim(), MAX_ITEM_NAME),
    url: String(it.url ?? "").trim(),
    icon: "",
    iconHost: "",
    tint: "",
    letterColor: "",
    initial: "",
    disabled: false,
  };
}

/**
 * 按应用方式把草稿中「已勾选的分类与站点」写入现有分类列表，返回新列表与摘要（不修改入参）。
 * - append：新增分类；与现有分类同名时自动改名为「原名 2」并记录，便于区分；
 * - merge：与同名分类合并（忽略大小写），跳过 URL 相同的站点；不存在同名分类则新增；
 * - replace：用草稿分类整体替换现有分类（草稿里未勾选的分类/站点不会写入）；
 * 合并时单一分类的站点上限为 60，超出部分不再加入并计入 summary.addedItems 之外。
 */
export function applyDraft(
  groups: NavGroup[],
  draft: NavAiDraftGroup[],
  mode: NavAiMode
): AppliedDraft {
  const next: NavGroup[] = groups.map((g) => ({
    ...g,
    items: g.items.map((it) => ({ ...it })),
  }));
  const summary: AppliedDraft["summary"] = {
    addedGroups: 0,
    mergedGroups: 0,
    addedItems: 0,
    skippedDuplicates: 0,
    renamedGroups: [],
  };

  const kept = draft
    .map((g) => ({
      name: String(g.name ?? "").trim(),
      items: g.items.filter((it) => it.selected && validUrl(it.url) && String(it.name ?? "").trim()),
    }))
    .filter((g) => g.name && g.items.length > 0);

  if (mode === "replace") {
    const replaced: NavGroup[] = kept.map((g) => ({
      id: newId(),
      name: firstRunes(g.name, MAX_GROUP_NAME),
      items: g.items.slice(0, MAX_ITEMS_PER_GROUP).map(draftItemToNavItem),
      disabled: false,
    }));
    summary.addedGroups = replaced.length;
    summary.addedItems = replaced.reduce((sum, g) => sum + g.items.length, 0);
    return { groups: replaced, summary };
  }

  const usedNames = new Set(next.map((g) => String(g.name ?? "").trim().toLowerCase()));
  const seenByGroup = new Map<string, Set<string>>();
  const keysOf = (g: NavGroup): Set<string> => {
    let set = seenByGroup.get(g.id);
    if (!set) {
      set = new Set(g.items.map((it) => draftUrlKey(it.url)));
      seenByGroup.set(g.id, set);
    }
    return set;
  };

  for (const g of kept) {
    const key = g.name.toLowerCase();
    const existing = mode === "merge" ? next.find((x) => String(x.name ?? "").trim().toLowerCase() === key) : undefined;
    if (existing) {
      const keys = keysOf(existing);
      let mergedAny = false;
      for (const it of g.items) {
        const k = draftUrlKey(it.url);
        if (keys.has(k)) {
          summary.skippedDuplicates += 1;
          continue;
        }
        if (existing.items.length >= MAX_ITEMS_PER_GROUP) continue;
        existing.items.push(draftItemToNavItem(it));
        keys.add(k);
        summary.addedItems += 1;
        mergedAny = true;
      }
      if (mergedAny) summary.mergedGroups += 1;
      continue;
    }

    const finalName = uniqueGroupName(g.name, usedNames);
    if (finalName.toLowerCase() !== key) summary.renamedGroups.push(finalName);
    usedNames.add(finalName.toLowerCase());
    const items = g.items.slice(0, MAX_ITEMS_PER_GROUP).map(draftItemToNavItem);
    const created: NavGroup = { id: newId(), name: finalName, items, disabled: false };
    keysOf(created);
    next.push(created);
    summary.addedGroups += 1;
    summary.addedItems += items.length;
  }

  return { groups: next, summary };
}
