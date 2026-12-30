/**
 * 站内内容导航的前端纯逻辑：默认分组定义、字段读写、顺序与覆盖处理。
 * 字段命名与后端 NavConfig.SiteContent / NavValidator.normalizeSiteContent 保持一致，
 * 所有函数都不依赖 DOM，可直接在 Node 中做单元测试。
 */
import type {
  NavSiteAdminGroup,
  NavSiteAdminItem,
  NavSiteContent,
  NavSiteCustomGroup,
  NavSiteCustomItem,
  NavSiteOverride,
} from "@/types/nav";
import { MAX_SITE_COUNT, MAX_SITE_ITEM_NAME, MAX_SITE_ITEM_ORDER, MAX_SITE_TITLE, firstRunes, newId, parseSiteCount, runeLength } from "./nav.ts";

export type SiteDefaultKey = "posts" | "pages" | "categories" | "tags";

export interface SiteDefaultDef {
  key: SiteDefaultKey;
  label: string;
  defaultTitle: string;
  defaultPath: string;
}

/** 四个默认分组的固定定义（顺序与后端 groupOrder 默认顺序一致）。 */
export const SITE_DEFAULT_DEFS: SiteDefaultDef[] = [
  { key: "posts", label: "最新文章", defaultTitle: "最新文章", defaultPath: "/archives/" },
  { key: "pages", label: "独立页面", defaultTitle: "独立页面", defaultPath: "/pages/" },
  { key: "categories", label: "内容分类", defaultTitle: "内容分类", defaultPath: "/categories/" },
  { key: "tags", label: "内容标签", defaultTitle: "内容标签", defaultPath: "/tags/" },
];

export const SITE_DEFAULT_KEYS: SiteDefaultKey[] = SITE_DEFAULT_DEFS.map((d) => d.key);

export function isDefaultSiteKey(key: string): key is SiteDefaultKey {
  return SITE_DEFAULT_KEYS.includes(key as SiteDefaultKey);
}

export function siteDefaultDef(key: SiteDefaultKey): SiteDefaultDef {
  return SITE_DEFAULT_DEFS.find((d) => d.key === key) ?? SITE_DEFAULT_DEFS[0];
}

/* ---------------- 默认分组字段读写 ---------------- */

export function siteDefaultEnabled(sc: NavSiteContent, key: SiteDefaultKey): boolean {
  switch (key) {
    case "posts":
      return sc.postsEnabled !== false;
    case "pages":
      return sc.pagesEnabled !== false;
    case "categories":
      return sc.categoriesEnabled !== false;
    default:
      return sc.tagsEnabled !== false;
  }
}

export function setSiteDefaultEnabled(sc: NavSiteContent, key: SiteDefaultKey, on: boolean): void {
  switch (key) {
    case "posts":
      sc.postsEnabled = on;
      break;
    case "pages":
      sc.pagesEnabled = on;
      break;
    case "categories":
      sc.categoriesEnabled = on;
      break;
    default:
      sc.tagsEnabled = on;
  }
}

export function siteDefaultTitle(sc: NavSiteContent, key: SiteDefaultKey): string {
  switch (key) {
    case "posts":
      return String(sc.postsTitle ?? "");
    case "pages":
      return String(sc.pagesTitle ?? "");
    case "categories":
      return String(sc.categoriesTitle ?? "");
    default:
      return String(sc.tagsTitle ?? "");
  }
}

export function setSiteDefaultTitle(sc: NavSiteContent, key: SiteDefaultKey, v: string): void {
  const t = firstRunes(String(v ?? ""), MAX_SITE_TITLE);
  switch (key) {
    case "posts":
      sc.postsTitle = t;
      break;
    case "pages":
      sc.pagesTitle = t;
      break;
    case "categories":
      sc.categoriesTitle = t;
      break;
    default:
      sc.tagsTitle = t;
  }
}

export function siteDefaultMax(sc: NavSiteContent, key: SiteDefaultKey): number {
  switch (key) {
    case "posts":
      return Number(sc.maxPosts ?? 0);
    case "pages":
      return Number(sc.maxPages ?? 0);
    case "categories":
      return Number(sc.maxCategories ?? 0);
    default:
      return Number(sc.maxTags ?? 0);
  }
}

export function setSiteDefaultMax(sc: NavSiteContent, key: SiteDefaultKey, n: number): void {
  switch (key) {
    case "posts":
      sc.maxPosts = n;
      break;
    case "pages":
      sc.maxPages = n;
      break;
    case "categories":
      sc.maxCategories = n;
      break;
    default:
      sc.maxTags = n;
  }
}

export function siteDefaultPath(sc: NavSiteContent, key: SiteDefaultKey): string {
  switch (key) {
    case "posts":
      return String(sc.postsPath ?? "");
    case "pages":
      return String(sc.pagesPath ?? "");
    case "categories":
      return String(sc.categoriesPath ?? "");
    default:
      return String(sc.tagsPath ?? "");
  }
}

export function setSiteDefaultPath(sc: NavSiteContent, key: SiteDefaultKey, v: string): void {
  const p = String(v ?? "").trim();
  switch (key) {
    case "posts":
      sc.postsPath = p;
      break;
    case "pages":
      sc.pagesPath = p;
      break;
    case "categories":
      sc.categoriesPath = p;
      break;
    default:
      sc.tagsPath = p;
  }
}

/* ---------------- 分组顺序 ---------------- */

/** 展示顺序：只保留存在的组键，并补齐缺失的默认分组与自定义分组（与后端归一结果一致）。 */
export function siteGroupOrder(sc: NavSiteContent): string[] {
  const custom = Array.isArray(sc.customGroups) ? sc.customGroups : [];
  const valid = new Set<string>([...SITE_DEFAULT_KEYS, ...custom.map((g) => g.id)]);
  const out: string[] = [];
  const raw = Array.isArray(sc.groupOrder) ? sc.groupOrder : [];
  const push = (k: unknown) => {
    const key = String(k ?? "").trim();
    if (valid.has(key) && !out.includes(key)) out.push(key);
  };
  if (raw.length === 0) SITE_DEFAULT_KEYS.forEach(push);
  else raw.forEach(push);
  SITE_DEFAULT_KEYS.forEach(push);
  custom.forEach((g) => push(g.id));
  return out;
}

export function ensureSiteGroupOrder(sc: NavSiteContent): void {
  sc.groupOrder = siteGroupOrder(sc);
}

/** 添加自定义分组并追加到顺序末尾。 */
export function addSiteCustomGroup(sc: NavSiteContent, title = "新分组"): NavSiteCustomGroup {
  const g: NavSiteCustomGroup = {
    id: newId(),
    title: firstRunes(String(title ?? "").trim() || "新分组", MAX_SITE_TITLE),
    path: "",
    enabled: true,
    maxItems: 12,
    items: [],
  };
  if (!Array.isArray(sc.customGroups)) sc.customGroups = [];
  sc.customGroups.push(g);
  ensureSiteGroupOrder(sc);
  return g;
}

/** 删除分组（默认分组不能删除，只能关闭显示）。 */
export function removeSiteGroup(sc: NavSiteContent, key: string): boolean {
  if (isDefaultSiteKey(key)) return false;
  const list = Array.isArray(sc.customGroups) ? sc.customGroups : [];
  const idx = list.findIndex((g) => g.id === key);
  if (idx < 0) return false;
  list.splice(idx, 1);
  sc.groupOrder = siteGroupOrder(sc).filter((k) => k !== key);
  if (sc.itemOrders && typeof sc.itemOrders === "object") delete sc.itemOrders[key];
  return true;
}

/** 按当前展示顺序移动分组；delta 为 -1 上移 / +1 下移。返回是否发生移动。 */
export function moveSiteGroup(sc: NavSiteContent, key: string, delta: number): boolean {
  const order = siteGroupOrder(sc);
  const from = order.indexOf(key);
  const to = from + delta;
  if (from < 0 || to < 0 || to >= order.length) return false;
  const [moved] = order.splice(from, 1);
  order.splice(to, 0, moved);
  sc.groupOrder = order;
  return true;
}

/** 拖拽排序：把 dragKey 移动到 targetKey 之前或之后。 */
export function reorderSiteGroup(sc: NavSiteContent, dragKey: string, targetKey: string, after: boolean): boolean {
  if (!dragKey || !targetKey || dragKey === targetKey) return false;
  const order = siteGroupOrder(sc);
  const from = order.indexOf(dragKey);
  if (from < 0) return false;
  const [moved] = order.splice(from, 1);
  let to = order.indexOf(targetKey);
  if (to < 0) to = order.length;
  else if (after) to += 1;
  order.splice(to, 0, moved);
  sc.groupOrder = order;
  return true;
}

/** 按点击顺序保存分组排序：选中的分组按点击先后排到最前，其余保持原顺序。返回实际排在最前的分组数。 */
export function applySiteGroupSort(sc: NavSiteContent, pickedKeys: string[]): number {
  const order = siteGroupOrder(sc);
  const picked = pickedKeys.filter((k, i) => order.includes(k) && pickedKeys.indexOf(k) === i);
  if (picked.length < 2) return 0;
  const rest = order.filter((k) => !picked.includes(k));
  sc.groupOrder = [...picked, ...rest];
  return picked.length;
}

/* ---------------- 分组内条目顺序 itemOrders ---------------- */

/** 读取某分组已保存的自定义条目顺序（没有时返回空数组）。 */
export function siteItemOrder(sc: NavSiteContent, key: string): string[] {
  const map = sc.itemOrders && typeof sc.itemOrders === "object" ? sc.itemOrders : {};
  const list = map[key];
  return Array.isArray(list) ? list.slice() : [];
}

/** 写入某分组自定义条目顺序；传入空数组时移除该分组记录。 */
export function setSiteItemOrder(sc: NavSiteContent, key: string, urls: string[]): void {
  const map: Record<string, string[]> = sc.itemOrders && typeof sc.itemOrders === "object" ? sc.itemOrders : {};
  const out: string[] = [];
  for (const raw of urls ?? []) {
    const u = String(raw ?? "").trim();
    if (!u || out.includes(u)) continue;
    if (out.length >= MAX_SITE_ITEM_ORDER) break;
    out.push(u);
  }
  if (out.length) map[key] = out;
  else delete map[key];
  sc.itemOrders = map;
}

/**
 * 按点击顺序排列某分组的自动条目（内存视图）：把选中的条目按点击先后排到最前，其余保持原顺序。
 * 持久化顺序记录在 itemOrders[groupKey] 中（只记录选中项，后端据此把未选中项按默认顺序补在后面）。
 * 返回排序后的自动条目数组；未选中至少 2 条时原样返回。
 */
export function sortSiteAutoItemsByClick(auto: NavSiteAdminItem[], pickedUrls: string[]): NavSiteAdminItem[] {
  const byUrl = new Map(auto.map((it) => [it.url, it]));
  const picked = pickedUrls.map((u) => byUrl.get(u)).filter((it): it is NavSiteAdminItem => !!it);
  if (picked.length < 2) return auto.slice();
  const pickedSet = new Set(picked.map((it) => it.url));
  return [...picked, ...auto.filter((it) => !pickedSet.has(it.url))];
}

/* ---------------- 胶囊与选中分组 ---------------- */

export interface SiteGroupChip {
  key: string;
  kind: string;
  title: string;
  path: string;
  enabled: boolean;
  max: number;
  /** 自定义分组时的分组对象，默认分组为 null。 */
  custom: NavSiteCustomGroup | null;
}

/** 按展示顺序生成胶囊数据（标题为空时回退默认标题）。 */
export function siteGroupChips(sc: NavSiteContent): SiteGroupChip[] {
  const out: SiteGroupChip[] = [];
  for (const key of siteGroupOrder(sc)) {
    if (isDefaultSiteKey(key)) {
      const def = siteDefaultDef(key);
      const title = siteDefaultTitle(sc, key).trim() || def.defaultTitle;
      const max = siteDefaultMax(sc, key);
      out.push({
        key,
        kind: key,
        title,
        path: siteDefaultPath(sc, key) || def.defaultPath,
        enabled: siteDefaultEnabled(sc, key),
        max: Number.isFinite(max) && max > 0 ? Math.min(MAX_SITE_COUNT, Math.floor(max)) : 12,
        custom: null,
      });
    } else {
      const g = (sc.customGroups ?? []).find((x) => x.id === key);
      if (!g) continue;
      const max = Number(g.maxItems);
      out.push({
        key,
        kind: "custom",
        title: String(g.title ?? "").trim() || "自定义分组",
        path: String(g.path ?? ""),
        enabled: g.enabled !== false,
        max: Number.isFinite(max) && max > 0 ? Math.min(MAX_SITE_COUNT, Math.floor(max)) : 12,
        custom: g,
      });
    }
  }
  return out;
}

/** 规范化分组标题输入：按码点截断到 20 字（与后端口径一致）。 */
export function clampSiteTitle(v: string): string {
  return firstRunes(String(v ?? ""), MAX_SITE_TITLE);
}

/** 规范化分组标题用于保存前的空白：空串交给后端回退默认标题，这里原样保留以便提示。 */
export function cleanSiteTitle(v: string): string {
  return String(v ?? "").trim();
}

/* ---------------- 条目覆盖 overrides ---------------- */

/** 读取某条自动条目的覆盖设置（没有时返回 undefined）。 */
export function findSiteOverride(sc: NavSiteContent, url: string): NavSiteOverride | undefined {
  const list = Array.isArray(sc.overrides) ? sc.overrides : [];
  return list.find((o) => o.url === url);
}

/** 写入/更新一条覆盖设置；全部字段为空时删除该覆盖项。pinned 为三态：true 置顶、false 显式取消内容置顶、null 清除（跟随内容）。 */
export function upsertSiteOverride(
  sc: NavSiteContent,
  url: string,
  patch: { hidden?: boolean; pinned?: boolean | null; title?: string; link?: string },
): void {
  const key = String(url ?? "").trim();
  if (!key) return;
  if (!Array.isArray(sc.overrides)) sc.overrides = [];
  const idx = sc.overrides.findIndex((o) => o.url === key);
  const base: NavSiteOverride = idx >= 0 ? { ...sc.overrides[idx] } : { url: key };
  if (patch.hidden !== undefined) base.hidden = patch.hidden === true ? true : undefined;
  if (patch.pinned !== undefined) {
    if (patch.pinned === null) base.pinned = undefined;
    else base.pinned = patch.pinned === true;
  }
  if (patch.title !== undefined) {
    const t = firstRunes(String(patch.title ?? "").trim(), MAX_SITE_ITEM_NAME);
    base.title = t || undefined;
  }
  if (patch.link !== undefined) {
    const l = String(patch.link ?? "").trim();
    base.link = l || undefined;
  }
  const hasAny = base.hidden === true || typeof base.pinned === "boolean" || !!base.title || !!base.link;
  if (!hasAny) {
    if (idx >= 0) sc.overrides.splice(idx, 1);
    return;
  }
  const clean: NavSiteOverride = { url: key };
  if (base.hidden) clean.hidden = true;
  if (typeof base.pinned === "boolean") clean.pinned = base.pinned;
  if (base.title) clean.title = base.title;
  if (base.link) clean.link = base.link;
  if (idx >= 0) sc.overrides[idx] = clean;
  else sc.overrides.push(clean);
}

/** 删除一条覆盖设置（恢复条目原始名称、链接与显示状态）。 */
export function clearSiteOverride(sc: NavSiteContent, url: string): void {
  const list = Array.isArray(sc.overrides) ? sc.overrides : [];
  const idx = list.findIndex((o) => o.url === url);
  if (idx >= 0) list.splice(idx, 1);
}

/* ---------------- 手动条目 ---------------- */

/** 自定义分组的原始手动条目（名称保持原样，供编辑用）。 */
export function siteManualItems(group: NavSiteCustomGroup): NavSiteCustomItem[] {
  return Array.isArray(group.items) ? group.items : [];
}

export function addSiteManualItem(group: NavSiteCustomGroup): NavSiteCustomItem {
  const it: NavSiteCustomItem = { id: newId(), name: "", url: "" };
  if (!Array.isArray(group.items)) group.items = [];
  group.items.push(it);
  return it;
}

export function removeSiteManualItem(group: NavSiteCustomGroup, id: string): boolean {
  const list = Array.isArray(group.items) ? group.items : [];
  const idx = list.findIndex((it) => it.id === id);
  if (idx < 0) return false;
  list.splice(idx, 1);
  return true;
}

/** 批量启用 / 禁用某分组的手动条目（直接写 customGroups[].items[].hidden）。 */
export function setManualItemsHidden(group: NavSiteCustomGroup, ids: string[], hidden: boolean): number {
  const set = new Set(ids);
  let count = 0;
  for (const it of siteManualItems(group)) {
    if (!set.has(it.id)) continue;
    if (hidden) it.hidden = true;
    else delete it.hidden;
    count += 1;
  }
  return count;
}

/** 复制手动条目到另一个自定义分组（保持传入顺序，名称加「副本」后缀，id 重新生成）。 */
export function copyManualItemsTo(dst: NavSiteCustomGroup, items: NavSiteCustomItem[]): number {
  if (!Array.isArray(dst.items)) dst.items = [];
  for (const it of items) {
    dst.items.push({ id: newId(), name: firstRunes(`${it.name || "未命名"} 副本`, MAX_SITE_ITEM_NAME), url: it.url });
  }
  return items.length;
}

/** 从源自定义分组移动手动条目到目标分组（保持传入顺序），返回移动数量。 */
export function moveManualItemsTo(src: NavSiteCustomGroup, dst: NavSiteCustomGroup, ids: string[]): number {
  const set = new Set(ids);
  const list = siteManualItems(src);
  const moving = list.filter((it) => set.has(it.id));
  if (!moving.length) return 0;
  src.items = list.filter((it) => !set.has(it.id));
  if (!Array.isArray(dst.items)) dst.items = [];
  for (const it of moving) dst.items.push(it);
  return moving.length;
}

/** 某分组当前在后台可编辑的条目数（自动 + 手动）。 */
export function siteGroupItemCount(chip: SiteGroupChip, admin?: NavSiteAdminGroup | null): number {
  if (admin) return admin.auto.length + admin.manual.length;
  return chip.custom ? siteManualItems(chip.custom).length : 0;
}

/* ---------------- 后台条目视图合并 ---------------- */

/** 把 GET /site-groups 的返回按分组 key 建索引。 */
export function indexSiteAdminGroups(list: NavSiteAdminGroup[] | null | undefined): Record<string, NavSiteAdminGroup> {
  const out: Record<string, NavSiteAdminGroup> = {};
  for (const g of list ?? []) {
    if (g && g.key) out[g.key] = g;
  }
  return out;
}

/** 判断条目是否被覆盖（隐藏 / 置顶 / 改名 / 改链接）。 */
export function siteItemOverridden(item: NavSiteAdminItem): boolean {
  return item.hidden || item.pinned || !!item.title || !!item.link;
}

/** 条目展示名：优先覆盖名称，其次原始名称。 */
export function siteItemName(item: NavSiteAdminItem): string {
  return (item.title || item.name || item.url || "").trim();
}

/** 校验一条覆盖设置：名称过长、链接非法时返回错误文案，通过返回空串。 */
export function siteOverrideError(title: string, link: string, url: string): string {
  const t = String(title ?? "").trim();
  if (runeLength(t) > MAX_SITE_ITEM_NAME) return `站内内容条目名称「${t}」过长（最多 ${MAX_SITE_ITEM_NAME} 字）`;
  const l = String(link ?? "").trim();
  if (l && !isHttpUrl(l)) return `站内内容条目「${t || url}」的链接不合法（需以 http:// 或 https:// 开头）`;
  return "";
}

function isHttpUrl(v: string): boolean {
  if (!v || v.length > 2048) return false;
  if (/[\s\u0000-\u001f\u007f"'<>\\`]/.test(v)) return false;
  if (!/^https?:\/\//i.test(v)) return false;
  try {
    return !!new URL(v).hostname;
  } catch {
    return false;
  }
}

/** 解析分组条数输入框（留空 = 0，由后端补默认 12）。 */
export function parseSiteItemsInput(raw: string): number {
  return parseSiteCount(raw);
}

/** 当前分组条数的展示值（0/非法显示空串）。 */
export function siteMaxDisplay(n: unknown): string {
  const v = Number(n);
  return Number.isFinite(v) && v > 0 ? String(v) : "";
}

/** 自定义分组条数输入框的默认上限处理：1~50，留空为 0（交给后端补 12）。 */
export function clampSiteMax(v: number): number {
  if (!Number.isFinite(v) || v <= 0) return 0;
  return Math.max(1, Math.min(MAX_SITE_COUNT, Math.floor(v)));
}
