/**
 * 页面设计的纯逻辑：模板库（6 套预制模板 = 一套主题参数 + 一个内置皮肤标识 skin）、设计归一、设计与设计名校验。
 * 不依赖 DOM / 宿主，可直接在 Node 中单测；与后端 NavValidator.normalizeDesigns 保持同一套规则。
 */
import type { NavDesign, NavSkin, NavTheme, NavThemeColors } from "@/types/nav";
import { THEME_PRESET_RE, THEME_PRESETS, THEME_SKINS, defaultTheme, normalizeTheme, themeOfPreset } from "./theme.ts";

export const MAX_DESIGNS = 20;
export const MAX_DESIGN_NAME = 40;
export const MAX_DESIGN_DESC = 120;
export const MAX_DESIGN_UPDATED_AT = 40;
export const DESIGN_ID_RE = /^[a-z0-9-]{1,32}$/;
const COLOR_KEYS = ["accent", "bgTop", "bgBottom"] as const;
const HEX_RE = /^#[0-9a-fA-F]{6}$/;

export interface NavDesignTemplate {
  /** 模板 id（也用于 /nav-design/new?template=... 的路由参数）。 */
  id: string;
  name: string;
  description: string;
  theme: NavTheme;
}

function firstRunes(v: string, n: number): string {
  return Array.from(v).slice(0, n).join("");
}

function runeLength(v: string): number {
  return Array.from(v).length;
}

function template(
  id: string,
  name: string,
  description: string,
  presetId: string,
  overrides: Partial<NavTheme>,
  colors: { light?: Partial<NavThemeColors>; dark?: Partial<NavThemeColors> } = {}
): NavDesignTemplate {
  const base = THEME_PRESETS.find((p) => p.preset === presetId) ?? THEME_PRESETS[0];
  const theme = themeOfPreset(base);
  // 6 套预制模板各自绑定一个内置皮肤（白名单标识）：专属外观由前台 nav.html 的静态 CSS 与固定脚本按 data-skin 呈现，
  // 模板不携带也不接受任何 CSS / JavaScript 源码。
  const skin: NavSkin = (THEME_SKINS as readonly string[]).includes(id) ? (id as NavSkin) : "none";
  const merged: NavTheme = {
    ...theme,
    ...overrides,
    preset: THEME_PRESET_RE.test(id) ? id : theme.preset,
    light: { ...theme.light, ...(colors.light ?? {}) },
    dark: { ...theme.dark, ...(colors.dark ?? {}) },
    skin,
  };
  return { id, name, description, theme: normalizeTheme(merged) };
}

/**
 * 预制模板：按通用起点模板的配色思路设计 6 套风格各不相同的起点，
 * 覆盖明暗、背景（渐变/纯色/网格/点阵）、字体（默认/衬线/圆体/等宽）、卡片（柔和/描边/实底/无底）、
 * 圆角（直角/小/标准/大）、密度（紧凑/标准/宽松）、列数（4/5/6）与最大宽度（960/1120/1280/1440）。
 */
export const DESIGN_TEMPLATES: NavDesignTemplate[] = [
  template(
    "liquid-glass",
    "液态玻璃",
    "浅雾蓝与樱粉流光渐变，亮蓝主色、毛玻璃大圆角卡片，通透轻盈",
    "mist",
    {
      defaultMode: "system",
      radius: "lg",
      card: "glass",
      density: "normal",
      columns: 5,
      maxWidth: 1280,
      background: "gradient",
      font: "system",
      effectBg: "blobs",
      interactive: "sheen",
      speed: "normal",
      entrance: "fade",
    },
    {
      light: { accent: "#0058d0", bgTop: "#eef3ff", bgBottom: "#ffe4f1" },
      dark: { accent: "#6cb6ff", bgTop: "#0b0c1a", bgBottom: "#1a1230" },
    }
  ),
  template(
    "forest-ink",
    "森林墨绿",
    "雾青与墨绿渐变，衬线字体、柔和卡片与宽松 4 列，沉静耐读",
    "forest",
    {
      defaultMode: "light",
      radius: "md",
      card: "soft",
      density: "cozy",
      columns: 4,
      maxWidth: 1120,
      background: "gradient",
      font: "serif",
      effectBg: "mesh",
      interactive: "lift",
      speed: "slow",
    },
    {
      light: { accent: "#176b62", bgTop: "#eef4f3", bgBottom: "#d7e9e4" },
      dark: { accent: "#5fc9b9", bgTop: "#0b1f1c", bgBottom: "#123f39" },
    }
  ),
  template(
    "aurora-night",
    "极光夜色",
    "深靛夜空缀星点，紫蓝极光主色、实底大圆角卡片与圆体字",
    "midnight",
    {
      defaultMode: "dark",
      radius: "lg",
      card: "solid",
      density: "normal",
      columns: 5,
      maxWidth: 1280,
      background: "dots",
      font: "round",
      effectBg: "aurora",
      interactive: "glow",
      speed: "normal",
    },
    {
      light: { accent: "#5446e5", bgTop: "#f4f2ff", bgBottom: "#e2f5ff" },
      dark: { accent: "#8b7cff", bgTop: "#090b16", bgBottom: "#1b1640" },
    }
  ),
  template(
    "dawn-blush",
    "晨光渐变",
    "樱粉到暖杏的晨光渐变，玫瑰主色、圆体字与柔和卡片，明亮温柔",
    "berry",
    {
      defaultMode: "light",
      radius: "lg",
      card: "soft",
      density: "normal",
      columns: 4,
      maxWidth: 960,
      background: "gradient",
      font: "round",
      effectBg: "flow",
      interactive: "lift",
      speed: "normal",
    },
    {
      light: { accent: "#d6487f", bgTop: "#ffe3ec", bgBottom: "#fff4dd" },
      dark: { accent: "#ff9ebd", bgTop: "#221226", bgBottom: "#1a1020" },
    }
  ),
  template(
    "minimal-mono",
    "极简黑白",
    "纯白留白、近黑主色与细描边卡片，紧凑 6 列、关闭动效，克制安静",
    "paper",
    {
      defaultMode: "light",
      radius: "none",
      card: "outline",
      density: "compact",
      columns: 6,
      maxWidth: 1120,
      background: "plain",
      font: "system",
      motion: false,
      effectBg: "none",
      interactive: "none",
      speed: "normal",
    },
    {
      light: { accent: "#111111", bgTop: "#ffffff", bgBottom: "#f6f6f7" },
      dark: { accent: "#f2f2f2", bgTop: "#0b0b0c", bgBottom: "#141416" },
    }
  ),
  template(
    "star-tech",
    "星点科技",
    "深海青与午夜蓝网格，亮青主色、等宽字体与无底卡片，小圆角 6 列",
    "neon",
    {
      defaultMode: "dark",
      radius: "sm",
      card: "ghost",
      density: "compact",
      columns: 6,
      maxWidth: 1440,
      background: "grid",
      font: "mono",
      effectBg: "laser",
      interactive: "sheen",
      speed: "fast",
      fxIntensity: "bold",
      entrance: "stagger",
    },
    {
      light: { accent: "#0b7f99", bgTop: "#ecfeff", bgBottom: "#dff3ff" },
      dark: { accent: "#22d3ee", bgTop: "#0b3b4a", bgBottom: "#0f172a" },
    }
  ),
];

export const BLANK_TEMPLATE_ID = "blank";
export const BLANK_TEMPLATE_NAME = "空白设计";
export const BLANK_TEMPLATE_DESC = "从默认主题「晨雾蓝」开始，自由组合配色、形状与布局";

/** 空白起点（默认主题）。每次调用返回新对象。 */
export function blankTemplate(): NavDesignTemplate {
  return {
    id: BLANK_TEMPLATE_ID,
    name: BLANK_TEMPLATE_NAME,
    description: BLANK_TEMPLATE_DESC,
    theme: defaultTheme(),
  };
}

/** 所有起点：6 个预制模板 + 空白设计。 */
export function designStarters(): NavDesignTemplate[] {
  return [...DESIGN_TEMPLATES, blankTemplate()];
}

/** 按模板 id 取起点（含空白）；找不到返回 null。 */
export function starterById(id: string | null | undefined): NavDesignTemplate | null {
  const key = String(id ?? "").trim();
  if (!key) return null;
  if (key === BLANK_TEMPLATE_ID) return blankTemplate();
  const hit = DESIGN_TEMPLATES.find((t) => t.id === key);
  return hit ? { ...hit, theme: normalizeTheme(hit.theme) } : null;
}

export function newDesignId(): string {
  const bytes = new Uint8Array(6);
  if (typeof crypto !== "undefined" && typeof crypto.getRandomValues === "function") {
    crypto.getRandomValues(bytes);
  } else {
    for (let i = 0; i < bytes.length; i++) bytes[i] = Math.floor(Math.random() * 256);
  }
  return "d-" + Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

/** 主题指纹（归一化后的稳定 JSON），用于比较两份主题是否一致。 */
export function themeFingerprint(theme: NavTheme | null | undefined): string {
  return JSON.stringify(normalizeTheme(theme));
}

/** 两份主题在归一化后是否完全一致。 */
export function sameTheme(a: NavTheme | null | undefined, b: NavTheme | null | undefined): boolean {
  return themeFingerprint(a) === themeFingerprint(b);
}

export function cloneDesign(design: NavDesign): NavDesign {
  return {
    id: design.id,
    name: design.name,
    description: design.description,
    theme: normalizeTheme(JSON.parse(JSON.stringify(design.theme ?? null)) as Partial<NavTheme>),
    updatedAt: design.updatedAt ?? "",
  };
}

/** 归一设计列表（与后端相同的容错：非法 id 重新生成、名称/说明截断、主题归一；最多保留 20 个）。 */
export function normalizeDesigns(raw: unknown): NavDesign[] {
  if (!Array.isArray(raw)) return [];
  const out: NavDesign[] = [];
  const seen = new Set<string>();
  for (const item of raw) {
    if (out.length >= MAX_DESIGNS) break;
    if (!item || typeof item !== "object") continue;
    const r = item as Partial<NavDesign>;
    let id = String(r.id ?? "").trim().toLowerCase();
    if (!DESIGN_ID_RE.test(id) || seen.has(id)) {
      let tries = 0;
      do {
        id = newDesignId();
        tries += 1;
      } while (seen.has(id) && tries < 20);
      if (seen.has(id)) id = `d-${seen.size}-${Date.now().toString(36)}`.slice(0, 32);
    }
    seen.add(id);
    const name = firstRunes(String(r.name ?? "").trim(), MAX_DESIGN_NAME).trim() || "未命名设计";
    const description = firstRunes(String(r.description ?? "").trim(), MAX_DESIGN_DESC).trim();
    const updatedAt = String(r.updatedAt ?? "").trim();
    out.push({
      id,
      name,
      description,
      theme: normalizeTheme((r.theme ?? null) as Partial<NavTheme> | null),
      updatedAt: updatedAt.length > MAX_DESIGN_UPDATED_AT ? "" : updatedAt,
    });
  }
  return out;
}

/** 归一「使用中」设计 id：必须指向存在的设计且其主题与当前主题一致，否则为空串。 */
export function normalizeActiveDesignId(
  raw: unknown,
  designs: NavDesign[],
  theme: NavTheme | null | undefined
): string {
  const id = String(raw ?? "").trim();
  if (!id) return "";
  const hit = designs.find((d) => d.id === id);
  if (!hit) return "";
  return sameTheme(hit.theme, theme) ? id : "";
}

/** 校验设计名称与说明（前端快速校验），通过返回空串。 */
export function validateDesignMeta(name: string, description: string): string {
  const n = String(name ?? "").trim();
  if (!n) return "请填写设计名称";
  if (runeLength(n) > MAX_DESIGN_NAME) return `设计名称过长（最多 ${MAX_DESIGN_NAME} 字）`;
  const d = String(description ?? "").trim();
  if (runeLength(d) > MAX_DESIGN_DESC) return `设计说明过长（最多 ${MAX_DESIGN_DESC} 字）`;
  return "";
}

/** 复制设计时的新名称：追加「 副本」，超过 40 字截断。 */
export function copyDesignName(name: string): string {
  const base = String(name ?? "").trim() || "未命名设计";
  const suffix = " 副本";
  if (runeLength(base) + Array.from(suffix).length <= MAX_DESIGN_NAME) return base + suffix;
  return firstRunes(base, MAX_DESIGN_NAME - Array.from(suffix).length).trimEnd() + suffix;
}

/** 供「页面设计」列表/工作室展示：把 ISO 时间转成相对时间（失败返回空串）。 */
export function relativeTime(iso: string, now = Date.now()): string {
  const raw = String(iso ?? "").trim();
  if (!raw) return "";
  const t = new Date(raw).getTime();
  if (Number.isNaN(t)) return "";
  const diff = now - t;
  if (diff < 0) return "刚刚";
  const minute = 60_000;
  const hour = 60 * minute;
  const day = 24 * hour;
  if (diff < minute) return "刚刚";
  if (diff < hour) return `${Math.floor(diff / minute)} 分钟前`;
  if (diff < day) return `${Math.floor(diff / hour)} 小时前`;
  if (diff < 7 * day) return `${Math.floor(diff / day)} 天前`;
  const d = new Date(t);
  const p = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}
