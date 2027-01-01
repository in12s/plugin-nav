<script setup lang="ts">
/**
 * 配置页：基本信息、网站 Logo、搜索引擎、站内内容导航、数据导出（静态 HTML）。
 * 表单控件对齐 Halo Console 设置页（36px 输入框、.nav-label 14px/500）。
 */
import { computed, nextTick, ref, watch } from "vue";
import { Dialog, Toast, VButton, VCard, VSwitch } from "@halo-dev/components";
import type {
  NavEngine,
  NavGroup,
  NavSettings,
  NavSiteAdminGroup,
  NavSiteAdminItem,
  NavSpec,
  NavSiteCustomItem,
} from "@/types/nav";
import {
  DEFAULT_LOGO_URL,
  MAX_ENGINES,
  MAX_ENGINE_NAME,
  MAX_SITE_COUNT,
  MAX_SITE_CUSTOM_GROUPS,
  MAX_SITE_ITEM_NAME,
  MAX_SITE_MANUAL_ITEMS,
  MAX_SITE_PATH,
  MAX_SITE_TITLE,
  checkImageFile,
  engineErrors,
  firstEngineError,
  isEngineOn,
  MAX_SITE_BASE_URL,
  defaultSiteBaseFromLocation,
  newId,
  normalizeSitePath,
  parseSiteBaseUrl,
  resolveSiteLink,
  siteBaseUrlError,
  sitePathError,
  validUrl,
} from "@/utils/nav";
import {
  SITE_DEFAULT_DEFS,
  addSiteCustomGroup,
  addSiteManualItem,
  applySiteGroupSort,
  clampSiteMax,
  clampSiteTitle,
  clearSiteOverride,
  copyManualItemsTo,
  findSiteOverride,
  indexSiteAdminGroups,
  isDefaultSiteKey,
  moveManualItemsTo,
  parseSiteItemsInput,
  removeSiteGroup,
  removeSiteManualItem,
  reorderSiteGroup,
  setManualItemsHidden,
  setSiteDefaultEnabled,
  setSiteDefaultMax,
  setSiteDefaultPath,
  setSiteDefaultTitle,
  setSiteItemOrder,
  siteDefaultEnabled,
  siteDefaultMax,
  siteDefaultPath,
  siteDefaultTitle,
  siteGroupChips,
  siteItemOrder,
  siteManualItems,
  siteMaxDisplay,
  siteOverrideError,
  sortSiteAutoItemsByClick,
  upsertSiteOverride,
  type SiteDefaultKey,
  type SiteGroupChip,
} from "@/utils/siteNav";
import { compressImage, dataUriBytes, fileSizeKb } from "@/utils/file";
import { exportHtml, errorMessage, fetchSiteGroups } from "@/api/nav";
import NavIcon from "./NavIcon.vue";
import NavTriCheckbox from "./NavTriCheckbox.vue";
import NavPickGroupModal from "./NavPickGroupModal.vue";
import EngineIcon from "./EngineIcon.vue";

const props = defineProps<{ spec: NavSpec }>();
const emit = defineEmits<{ (e: "dirty"): void; (e: "save-now"): void }>();

const settings = computed(() => props.spec.settings);
const engines = computed(() => settings.value.engines);
const sc = computed(() => settings.value.siteContent);

function markDirty() {
  emit("dirty");
}

/** 开关类控件切换后直接保存（父级保存成功后提示「已保存」），无需再点底部「保存」。 */
function saveNow() {
  markDirty();
  emit("save-now");
}

/* ---------------- 基本信息 ---------------- */

function onShowClock(v: boolean) {
  settings.value.showClock = v;
  saveNow();
}
function onFaviconEnabled(v: boolean) {
  settings.value.faviconEnabled = v;
  saveNow();
}
function onEngineFaviconEnabled(v: boolean) {
  settings.value.engineFaviconEnabled = v;
  saveNow();
}

/* ---------------- 网站 Logo ---------------- */

const logoHint = ref("建议正方形 PNG / WebP，200KB 以内；上传时自动压缩到最长边 256px");
const logoPreview = computed(() => settings.value.logo.trim() || DEFAULT_LOGO_URL);

function onLogoInput(event: Event) {
  settings.value.logo = (event.target as HTMLInputElement).value.trim();
  logoHint.value = "建议正方形 PNG / WebP，200KB 以内";
  markDirty();
}

async function onLogoFile(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = "";
  if (!file) return;
  const err = checkImageFile(file);
  if (err) {
    Toast.error(err);
    return;
  }
  try {
    // 上传时压缩到最长边 256px（WebP/PNG），避免几 MB 原图撑大配置与导航页体积
    const data = await compressImage(file, { maxSize: 256 });
    settings.value.logo = data;
    logoHint.value = `已上传 ${file.name}（原始 ${fileSizeKb(file.size)}KB → 压缩后 ${fileSizeKb(dataUriBytes(data))}KB），保存后生效`;
    markDirty();
    Toast.success("已设置 Logo，保存后生效");
  } catch (e) {
    Toast.error(e instanceof Error ? e.message : "图片读取失败");
  }
}

function resetLogo() {
  settings.value.logo = "";
  logoHint.value = "已恢复默认 Logo，保存后生效";
  markDirty();
}

/* ---------------- 搜索引擎 ---------------- */

const engineEditing = ref(false);
const engineListEl = ref<HTMLElement | null>(null);
/** 当前展开「更多设置」的搜索引擎 id（同时只展开一个）。 */
const engineOpenId = ref<string | null>(null);
/** 搜索引擎拖拽排序状态。 */
const engineDragId = ref<string | null>(null);
const engineDrop = ref<{ id: string; after: boolean } | null>(null);

const firstEnabledId = computed(() => engines.value.find((e) => isEngineOn(e))?.id ?? "");

function hasOtherEnabled(engine: NavEngine): boolean {
  return engines.value.some((e) => e !== engine && isEngineOn(e));
}

function toggleEngine(engine: NavEngine, on: boolean) {
  if (!on && !hasOtherEnabled(engine)) {
    Toast.error("至少开启一个搜索引擎");
    return;
  }
  engine.enabled = on;
  markDirty();
}

function toggleEngineEditing() {
  engineEditing.value = !engineEditing.value;
  if (!engineEditing.value) {
    engineOpenId.value = null;
    endEngineDrag();
  }
}

function toggleEngineAdvanced(id: string) {
  engineOpenId.value = engineOpenId.value === id ? null : id;
}

function onEngineNameInput(engine: NavEngine, event: Event) {
  engine.name = (event.target as HTMLInputElement).value;
  markDirty();
}
function onEngineSearchInput(engine: NavEngine, event: Event) {
  engine.search = (event.target as HTMLInputElement).value;
  markDirty();
}
function onEngineHomeInput(engine: NavEngine, event: Event) {
  engine.home = (event.target as HTMLInputElement).value;
  markDirty();
}
function onEngineIconInput(engine: NavEngine, event: Event) {
  engine.icon = (event.target as HTMLInputElement).value;
  markDirty();
}

/* 搜索引擎拖拽排序（按住左侧手柄拖动；只改变顺序，不提供上移 / 下移按钮） */
function onEngineDragStart(event: DragEvent, id: string) {
  engineDragId.value = id;
  engineDrop.value = null;
  const handle = event.currentTarget as HTMLElement | null;
  const row = handle?.closest(".nav-engine-row");
  if (row && event.dataTransfer) {
    try {
      event.dataTransfer.setDragImage(row, 24, 18);
    } catch {
      /* 某些浏览器不支持自定义拖影 */
    }
    event.dataTransfer.effectAllowed = "move";
    event.dataTransfer.setData("text/plain", "engine");
  }
}

function onEngineDragOver(event: DragEvent, target: NavEngine) {
  const dragging = engineDragId.value;
  if (!dragging || dragging === target.id) return;
  event.preventDefault();
  if (event.dataTransfer) event.dataTransfer.dropEffect = "move";
  const wrap = event.currentTarget as HTMLElement;
  const row = wrap.querySelector<HTMLElement>(".nav-engine-row") ?? wrap;
  const rect = row.getBoundingClientRect();
  engineDrop.value = { id: target.id, after: event.clientY > rect.top + rect.height / 2 };
}

function onEngineDrop(event: DragEvent, target: NavEngine) {
  event.preventDefault();
  const dragId = engineDragId.value;
  if (!dragId) return endEngineDrag();
  const pos = engineDrop.value?.id === target.id ? engineDrop.value : null;
  const list = engines.value;
  const from = list.findIndex((e) => e.id === dragId);
  if (from < 0) return endEngineDrag();
  const [moved] = list.splice(from, 1);
  let to = list.findIndex((e) => e.id === target.id);
  if (to < 0) to = list.length;
  else if (pos?.after) to += 1;
  list.splice(to, 0, moved);
  endEngineDrag();
  markDirty();
}

function endEngineDrag() {
  engineDragId.value = null;
  engineDrop.value = null;
}

function engineRowClass(id: string): Record<string, boolean> {
  const pos = engineDrop.value;
  return {
    "nav-drop-before": !!pos && pos.id === id && !pos.after,
    "nav-drop-after": !!pos && pos.id === id && pos.after,
    "nav-dragging": engineDragId.value === id,
  };
}

function removeEngine(engine: NavEngine) {
  const list = engines.value;
  if (list.length <= 1) {
    Toast.error("至少保留一个搜索引擎");
    return;
  }
  Dialog.warning({
    title: "删除搜索引擎",
    description: `确定删除搜索引擎「${engine.name || "未命名"}」？`,
    confirmType: "danger",
    confirmText: "删除",
    cancelText: "取消",
    onConfirm: () => {
      const idx = list.indexOf(engine);
      if (idx < 0) return;
      list.splice(idx, 1);
      // 删掉的是唯一开启的引擎时，自动开启剩下的第一个
      if (!list.some(isEngineOn)) list[0].enabled = true;
      if (engineOpenId.value === engine.id) engineOpenId.value = null;
      markDirty();
    },
  });
}

function addEngine() {
  const list = engines.value;
  if (list.length >= MAX_ENGINES) {
    Toast.error(`搜索引擎最多 ${MAX_ENGINES} 个`);
    return;
  }
  const eng: NavEngine = {
    id: newId(),
    name: "新引擎",
    search: "",
    home: "",
    icon: "",
    enabled: true,
  };
  list.push(eng);
  engineEditing.value = true;
  engineOpenId.value = eng.id;
  markDirty();
  nextTick(() => {
    const row = engineListEl.value?.querySelector<HTMLElement>(`[data-eid="${eng.id}"]`);
    row?.scrollIntoView({ block: "nearest", behavior: "smooth" });
    const input = row?.querySelector<HTMLInputElement>(".nav-engine-name-input");
    input?.focus();
    input?.select();
  });
}

/* ---------------- 站内内容导航 ---------------- */

const siteEditing = ref(false);
const siteListEl = ref<HTMLElement | null>(null);
/** 站内内容链接基址（博客站点地址）输入值：与 settings.siteContent.siteBaseUrl 双向同步。 */
const siteBaseInput = computed({
  get: () => String(sc.value.siteBaseUrl ?? ""),
  set: (v: string) => {
    sc.value.siteBaseUrl = v;
    markDirty();
  },
});
const siteBaseError = computed(() => siteBaseUrlError(sc.value.siteBaseUrl));
/** 留空时的默认基址（由当前导航站地址推导，只保留主域名，如 nav.liix.cn → liix.cn）。 */
const siteBaseDefault = computed(() => defaultSiteBaseFromLocation());
const siteBasePlaceholder = computed(() => siteBaseDefault.value || "https://liix.cn");
/** 条目面板里自动条目实际跳转地址的预览基址：显式填写优先，留空取默认主域名。 */
const sitePreviewBase = computed(() => {
  const parsed = parseSiteBaseUrl(sc.value.siteBaseUrl);
  return parsed.ok && parsed.base ? parsed.base : siteBaseDefault.value;
});
/** 自动条目「默认链接」的占位符：显示拼接后的实际跳转地址，便于核对基址是否正确。 */
function autoLinkHint(item: NavSiteAdminItem): string {
  const link = resolveSiteLink(sitePreviewBase.value, item.url);
  return link === item.url ? item.url : `${link}（原始路径 ${item.url}）`;
}
/** 正在拖拽排序的分组 key 与落点提示。 */
const siteDragKey = ref<string | null>(null);
const siteDrop = ref<{ key: string; after: boolean } | null>(null);
/** 当前展开条目编辑（覆盖/手动条目）的分组 key。 */
const siteItemsOpenKey = ref<string | null>(null);
/** 后台读取到的站内条目视图（GET /site-groups），按分组 key 索引。 */
const siteAdminMap = ref<Record<string, NavSiteAdminGroup>>({});
const siteAdminLoading = ref(false);
const siteAdminError = ref("");
/** 分组批量选择：按勾选点击的先后顺序记录分组 key。 */
const selectedSiteGroupKeys = ref<string[]>([]);
/** 条目批量选择：按勾选点击的先后顺序记录条目 token（手动条目为 m:<id>，自动条目为 url）。 */
const siteItemSelTokens = ref<string[]>([]);
/** 条目复制 / 移动的目标分组选择弹窗状态。 */
const sitePickState = ref<{
  mode: "copy" | "move";
  chipKey: string;
  title: string;
  message: string;
  defaultId: string;
  okText: string;
} | null>(null);

const scEnabled = computed({
  get: () => sc.value.enabled,
  set: (v: boolean) => {
    sc.value.enabled = v;
    saveNow();
  },
});

const siteChips = computed<SiteGroupChip[]>(() => siteGroupChips(sc.value));

function onSiteBaseInput(event: Event) {
  siteBaseInput.value = (event.target as HTMLInputElement).value;
}

function siteAdminOf(key: string): NavSiteAdminGroup | null {
  return siteAdminMap.value[key] ?? null;
}

/** 读取后台条目视图（含被隐藏）；进入编辑或切到编辑后刷新。 */
async function loadSiteGroups(force = false) {
  if (siteAdminLoading.value) return;
  if (Object.keys(siteAdminMap.value).length > 0 && !force) return;
  siteAdminLoading.value = true;
  siteAdminError.value = "";
  try {
    siteAdminMap.value = indexSiteAdminGroups(await fetchSiteGroups());
  } catch (e) {
    siteAdminError.value = errorMessage(e);
  } finally {
    siteAdminLoading.value = false;
  }
}

function toggleSiteEditing() {
  siteEditing.value = !siteEditing.value;
  if (siteEditing.value) {
    void loadSiteGroups();
  } else {
    endSiteDrag();
    siteItemsOpenKey.value = null;
    selectedSiteGroupKeys.value = [];
    siteItemSelTokens.value = [];
    sitePickState.value = null;
  }
}

function closeSiteEditing() {
  if (!siteEditing.value) return;
  siteEditing.value = false;
  endSiteDrag();
  siteItemsOpenKey.value = null;
  selectedSiteGroupKeys.value = [];
  siteItemSelTokens.value = [];
  sitePickState.value = null;
}

function toggleSiteItems(key: string) {
  if (siteItemsOpenKey.value === key) {
    siteItemsOpenKey.value = null;
    siteItemSelTokens.value = [];
    sitePickState.value = null;
    return;
  }
  siteItemsOpenKey.value = key;
  siteItemSelTokens.value = [];
  sitePickState.value = null;
  if (!siteAdminOf(key)) void loadSiteGroups(true);
}

function refreshSiteGroups() {
  siteAdminMap.value = {};
  siteItemSelTokens.value = [];
  void loadSiteGroups(true);
}

/* ---------------- 分组批量操作（按点击顺序排序 / 禁用 / 启用 / 删除） ---------------- */

const allSiteGroupsChecked = computed(
  () => siteChips.value.length > 0 && selectedSiteGroupKeys.value.length === siteChips.value.length
);
const someSiteGroupsChecked = computed(
  () =>
    selectedSiteGroupKeys.value.length > 0 && selectedSiteGroupKeys.value.length < siteChips.value.length
);

function toggleSiteGroupChecked(key: string, checked: boolean) {
  if (checked) {
    if (!selectedSiteGroupKeys.value.includes(key)) {
      selectedSiteGroupKeys.value = [...selectedSiteGroupKeys.value, key];
    }
  } else {
    selectedSiteGroupKeys.value = selectedSiteGroupKeys.value.filter((k) => k !== key);
  }
}

function toggleAllSiteGroups(checked: boolean) {
  selectedSiteGroupKeys.value = checked ? siteChips.value.map((c) => c.key) : [];
}

/** 按点击顺序保存分组排序：选中的分组按点击先后排到最前，其余保持原顺序。 */
function applySiteGroupSortClick() {
  const picked = selectedSiteGroupKeys.value.slice();
  if (picked.length < 2) {
    Toast.error("请至少选择两个分类，再按想要的顺序点击选择");
    return;
  }
  const n = applySiteGroupSort(sc.value, picked);
  if (!n) return;
  selectedSiteGroupKeys.value = [];
  markDirty();
  Toast.success(`已按点击顺序排列 ${n} 个分类，保存后生效`);
}

/** 批量启用 / 禁用选中的分组（默认分组写对应字段，自定义分组写 enabled）。 */
function setSelectedSiteGroupsDisabled(on: boolean) {
  const keys = selectedSiteGroupKeys.value.slice();
  if (!keys.length) {
    Toast.error("请先选择分类");
    return;
  }
  let n = 0;
  for (const chip of siteChips.value) {
    if (!keys.includes(chip.key)) continue;
    if (chip.custom) chip.custom.enabled = on;
    else setSiteDefaultEnabled(sc.value, chip.key as SiteDefaultKey, on);
    n += 1;
  }
  if (!n) return;
  selectedSiteGroupKeys.value = [];
  markDirty();
  Toast.success(`${on ? "已启用" : "已禁用"} ${n} 个分类，保存后生效`);
}

/** 批量删除选中的分组：默认分组不可删除，仅删除其中的自定义分组。 */
function deleteSelectedSiteGroups() {
  const keys = selectedSiteGroupKeys.value.filter((k) => siteChips.value.some((c) => c.key === k));
  if (!keys.length) {
    Toast.error("请先选择分类");
    return;
  }
  const customKeys = keys.filter((k) => !isDefaultSiteKey(k));
  if (!customKeys.length) {
    Toast.error("默认分组不能删除，可通过左侧开关关闭显示");
    return;
  }
  const skipped = keys.length - customKeys.length;
  Dialog.warning({
    title: "删除分组",
    description: `确定删除选中的 ${customKeys.length} 个自定义分组？其手动条目也会一并删除。${skipped > 0 ? "默认分组不可删除，将保留。" : ""}`,
    confirmType: "danger",
    confirmText: "删除",
    cancelText: "取消",
    onConfirm: () => {
      let deleted = 0;
      for (const k of customKeys) {
        if (removeSiteGroup(sc.value, k)) deleted += 1;
        if (siteItemsOpenKey.value === k) {
          siteItemsOpenKey.value = null;
          siteItemSelTokens.value = [];
        }
      }
      selectedSiteGroupKeys.value = [];
      if (!deleted) return;
      markDirty();
      Toast.success(`已删除 ${deleted} 个分类，保存后生效`);
    },
  });
}

/* ---------------- 条目批量操作（按点击顺序排序 / 复制 / 移动 / 禁用 / 启用 / 删除） ---------------- */

interface SiteItemRow {
  /** 排序 token：手动条目为 m:<id>，自动条目为 url。 */
  token: string;
  kind: "auto" | "manual";
  auto?: NavSiteAdminItem;
  manual?: NavSiteCustomItem;
}

/**
 * 某分组当前展示的条目（手动 + 自动合并为一个列表）：
 * 先按已保存的 itemOrders 顺序排列，未记录的条目保持默认顺序（手动条目在前、自动条目在后）。
 */
function panelRowsOf(chip: SiteGroupChip): SiteItemRow[] {
  const rows: SiteItemRow[] = [];
  if (chip.custom) {
    for (const it of siteManualItems(chip.custom)) {
      rows.push({ token: `m:${it.id}`, kind: "manual", manual: it });
    }
  }
  const admin = siteAdminOf(chip.key);
  for (const it of admin?.auto ?? []) {
    rows.push({ token: it.url, kind: "auto", auto: it });
  }
  const order = siteItemOrder(sc.value, chip.key);
  if (!order.length) return rows;
  const rank = new Map(order.map((t, i) => [t, i]));
  return rows
    .map((r, i) => ({ r, i }))
    .sort((a, b) => (rank.get(a.r.token) ?? Number.MAX_SAFE_INTEGER) - (rank.get(b.r.token) ?? Number.MAX_SAFE_INTEGER) || a.i - b.i)
    .map((x) => x.r);
}

/** 当前展开条目面板的分组。 */
const siteItemsChip = computed<SiteGroupChip | null>(
  () => siteChips.value.find((c) => c.key === siteItemsOpenKey.value) ?? null
);

/** 当前展开面板的条目列表（按 itemOrders 排序）。 */
const siteItemRows = computed<SiteItemRow[]>(() => {
  const chip = siteItemsChip.value;
  return chip ? panelRowsOf(chip) : [];
});

const allSiteItemsChecked = computed(
  () => siteItemRows.value.length > 0 && siteItemSelTokens.value.length === siteItemRows.value.length
);
const someSiteItemsChecked = computed(
  () =>
    siteItemSelTokens.value.length > 0 && siteItemSelTokens.value.length < siteItemRows.value.length
);

function toggleSiteItemChecked(token: string, checked: boolean) {
  if (checked) {
    if (!siteItemSelTokens.value.includes(token)) {
      siteItemSelTokens.value = [...siteItemSelTokens.value, token];
    }
  } else {
    siteItemSelTokens.value = siteItemSelTokens.value.filter((t) => t !== token);
  }
}

function toggleAllSiteItems(checked: boolean) {
  siteItemSelTokens.value = checked ? siteItemRows.value.map((r) => r.token) : [];
}

/** 条目面板内点击行空白处也能按点击顺序勾选 / 取消。 */
function onSiteItemRowClick(event: MouseEvent, token: string) {
  if (!sc.value.enabled) return;
  const target = event.target as HTMLElement | null;
  if (target?.closest("input, button, a, label, textarea, select, .nav-checkbox-wrap")) return;
  toggleSiteItemChecked(token, !siteItemSelTokens.value.includes(token));
}

/** 按点击顺序保存条目排序：选中条目按点击先后排到最前，其余保持当前顺序。 */
function applySiteItemSort(chip: SiteGroupChip) {
  const picked = siteItemSelTokens.value.slice();
  if (picked.length < 2) {
    Toast.error("请至少选择两个条目，再按想要的顺序点击选择");
    return;
  }
  const current = panelRowsOf(chip).map((r) => r.token);
  const rest = current.filter((t) => !picked.includes(t));
  setSiteItemOrder(sc.value, chip.key, [...picked, ...rest]);
  siteItemSelTokens.value = [];
  markDirty();
  Toast.success(`已按点击顺序排列 ${picked.length} 个条目，保存后生效`);
}

/** 批量启用 / 禁用选中的条目：自动条目写覆盖 hidden，手动条目写 hidden 字段。 */
function setSelectedSiteItemsDisabled(chip: SiteGroupChip, on: boolean) {
  const tokens = siteItemSelTokens.value.slice();
  if (!tokens.length) {
    Toast.error("请先选择条目");
    return;
  }
  const rows = panelRowsOf(chip);
  let n = 0;
  for (const t of tokens) {
    const row = rows.find((r) => r.token === t);
    if (!row) continue;
    if (row.kind === "auto" && row.auto) {
      upsertSiteOverride(sc.value, row.auto.url, { hidden: !on });
      n += 1;
    } else if (row.kind === "manual" && row.manual) {
      if (on) delete row.manual.hidden;
      else row.manual.hidden = true;
      n += 1;
    }
  }
  if (!n) return;
  siteItemSelTokens.value = [];
  markDirty();
  Toast.success(`${on ? "已启用" : "已禁用"} ${n} 个条目，保存后生效`);
}

/** 批量删除选中的手动条目（自动聚合条目来自站内内容，不能删除，可禁用隐藏）。 */
function deleteSelectedSiteItems(chip: SiteGroupChip) {
  const tokens = siteItemSelTokens.value.slice();
  if (!tokens.length) {
    Toast.error("请先选择条目");
    return;
  }
  if (!chip.custom) return;
  const rows = panelRowsOf(chip).filter((r) => tokens.includes(r.token));
  if (rows.some((r) => r.kind === "auto")) {
    Toast.error("自动聚合条目来自站点内容，不能删除；可点击「禁用」隐藏，或只勾选手动条目");
    return;
  }
  const manual = rows.filter((r) => r.kind === "manual" && r.manual).map((r) => r.manual as NavSiteCustomItem);
  if (!manual.length) return;
  Dialog.warning({
    title: "删除条目",
    description: `确定删除选中的 ${manual.length} 个手动条目？`,
    confirmType: "danger",
    confirmText: "删除",
    cancelText: "取消",
    onConfirm: () => {
      let n = 0;
      for (const it of manual) {
        if (removeSiteManualItem(chip.custom as NavSiteCustomGroup, it.id)) n += 1;
      }
      pruneItemOrderTokens(chip.key, manual.map((it) => `m:${it.id}`));
      siteItemSelTokens.value = [];
      if (!n) return;
      markDirty();
      Toast.success(`已删除 ${n} 个条目，保存后生效`);
    },
  });
}

/** 复制 / 移动：仅支持自定义分组的手动条目（自动条目是站内内容的聚合结果，不能搬运）。 */
function openSiteItemPick(chip: SiteGroupChip, mode: "copy" | "move") {
  const tokens = siteItemSelTokens.value.slice();
  if (!tokens.length) {
    Toast.error("请先选择条目");
    return;
  }
  if (!chip.custom) return;
  const rows = panelRowsOf(chip).filter((r) => tokens.includes(r.token));
  if (rows.some((r) => r.kind === "auto")) {
    Toast.error("自动聚合条目来自站点内容，不能复制或移动；请只勾选手动条目");
    return;
  }
  const targets = siteChips.value.filter((c) => c.custom && c.key !== chip.key);
  if (!targets.length) {
    Toast.error("没有其它自定义分类可作为目标，请先「添加分组」");
    return;
  }
  sitePickState.value = {
    mode,
    chipKey: chip.key,
    title: mode === "copy" ? "复制条目" : "移动条目",
    message: mode === "copy" ? `将选中的 ${rows.length} 个手动条目复制到：` : `将选中的 ${rows.length} 个手动条目移动到：`,
    defaultId: targets[0].key,
    okText: mode === "copy" ? "复制" : "移动",
  };
}

/** 选择弹窗用的分组列表与条目计数（排除当前分组自身，避免把条目复制 / 移动到原分类）。 */
const sitePickGroups = computed<NavGroup[]>(() => {
  const cur = sitePickState.value?.chipKey;
  return siteChips.value
    .filter((c) => c.custom && c.key !== cur)
    .map((c) => ({ id: c.key, name: c.title, items: [], disabled: c.enabled !== true }));
});
const sitePickCounts = computed<Record<string, number>>(() => {
  const out: Record<string, number> = {};
  for (const c of siteChips.value) {
    if (!c.custom) continue;
    out[c.key] = panelRowsOf(c).length;
  }
  return out;
});

function onSitePick(targetKey: string) {
  const state = sitePickState.value;
  sitePickState.value = null;
  if (!state) return;
  const src = siteChips.value.find((c) => c.key === state.chipKey);
  const dst = siteChips.value.find((c) => c.key === targetKey);
  if (!src?.custom || !dst?.custom || src.key === dst.key) return;
  const tokens = siteItemSelTokens.value.slice();
  const rows = panelRowsOf(src).filter((r) => tokens.includes(r.token) && r.kind === "manual" && r.manual);
  const items = rows.map((r) => r.manual as NavSiteCustomItem);
  if (!items.length) return;
  const dstCount = siteManualItems(dst.custom).length;
  if (dstCount + items.length > MAX_SITE_MANUAL_ITEMS) {
    Toast.error(`目标分类「${dst.title}」的手动条目不能超过 ${MAX_SITE_MANUAL_ITEMS} 个`);
    return;
  }
  if (state.mode === "copy") {
    copyManualItemsTo(dst.custom, items);
    Toast.success(`已复制 ${items.length} 个条目到「${dst.title}」`);
  } else {
    moveManualItemsTo(src.custom, dst.custom, items.map((it) => it.id));
    // 被移动条目从源分组自定义顺序中移除
    const movedTokens = new Set(items.map((it) => `m:${it.id}`));
    const remain = siteItemOrder(sc.value, src.key).filter((t) => !movedTokens.has(t));
    setSiteItemOrder(sc.value, src.key, remain);
    Toast.success(`已移动 ${items.length} 个条目到「${dst.title}」`);
  }
  siteItemSelTokens.value = [];
  markDirty();
}

/* 分组开关 / 标题 / 二级地址 / 条数 */

/** 胶囊（及编辑行显示开关）直接切换分组是否显示。 */
function onSiteChipToggle(chip: SiteGroupChip, v: boolean) {
  if (chip.custom) {
    chip.custom.enabled = v;
  } else {
    setSiteDefaultEnabled(sc.value, chip.key as SiteDefaultKey, v);
  }
  markDirty();
}

function onSiteChipTitleInput(chip: SiteGroupChip, event: Event) {
  const raw = (event.target as HTMLInputElement).value;
  const val = clampSiteTitle(raw);
  if (chip.custom) chip.custom.title = val;
  else setSiteDefaultTitle(sc.value, chip.key as SiteDefaultKey, val);
  markDirty();
}

function onSiteChipPathInput(chip: SiteGroupChip, event: Event) {
  const raw = (event.target as HTMLInputElement).value.slice(0, MAX_SITE_PATH + 8);
  if (chip.custom) chip.custom.path = raw;
  else setSiteDefaultPath(sc.value, chip.key as SiteDefaultKey, raw);
  markDirty();
}

function onSiteChipMaxInput(chip: SiteGroupChip, event: Event) {
  const input = event.target as HTMLInputElement;
  const parsed = parseSiteItemsInput(input.value);
  const clamped = clampSiteMax(parsed);
  if (chip.custom) chip.custom.maxItems = clamped;
  else setSiteDefaultMax(sc.value, chip.key as SiteDefaultKey, clamped);
  // 夹到 1~50 后回写，避免输入 0 / 999 时界面与实际值不一致；留空保持空串
  if (input.value.trim() !== "") {
    const text = String(Math.max(1, Math.min(MAX_SITE_COUNT, parsed || 1)));
    if (input.value !== text) input.value = text;
  }
  markDirty();
}

/** 分组标题输入框的显示值：空标题回退默认标题（便于直接编辑）。 */
function chipTitleValue(chip: SiteGroupChip): string {
  if (chip.custom) return String(chip.custom.title ?? "");
  return String(siteDefaultTitle(sc.value, chip.key as SiteDefaultKey) ?? "");
}

function chipTitlePlaceholder(chip: SiteGroupChip): string {
  if (chip.custom) return "例如：专题";
  return SITE_DEFAULT_DEFS.find((d) => d.key === chip.key)?.defaultTitle ?? "分组标题";
}

function chipEnabled(chip: SiteGroupChip): boolean {
  return chip.custom ? chip.custom.enabled !== false : siteDefaultEnabled(sc.value, chip.key as SiteDefaultKey);
}

function chipMaxValue(chip: SiteGroupChip): string {
  return siteMaxDisplay(chip.custom ? chip.custom.maxItems : siteDefaultMax(sc.value, chip.key as SiteDefaultKey));
}

function chipPathValue(chip: SiteGroupChip): string {
  return chip.custom ? String(chip.custom.path ?? "") : String(siteDefaultPath(sc.value, chip.key as SiteDefaultKey) ?? "");
}

/** 分组二级地址的行内错误（格式不合法或重复）。 */
function chipPathError(chip: SiteGroupChip): string {
  const raw = chipPathValue(chip).trim();
  if (!raw) return chip.custom ? "请填写二级地址（URL 路径前缀）" : "";
  const err = sitePathError(raw);
  if (err) return err;
  const norm = normalizeSitePath(raw, "/");
  const used = new Set<string>();
  for (const c of siteChips.value) {
    if (c.key === chip.key) continue;
    const v = chipPathValue(c).trim();
    if (!v) continue;
    if (sitePathError(v)) continue;
    used.add(normalizeSitePath(v, "/"));
  }
  if (used.has(norm)) return `站内内容分组二级地址「${norm}」重复，请为每个分组设置不同的二级地址`;
  return "";
}

/** 分组级提示：二级地址错误优先，其次自定义分组标题为空。 */
function chipError(chip: SiteGroupChip): string {
  return chipPathError(chip);
}

/* 分组增删与排序 */

function addSiteGroup() {
  const list = sc.value.customGroups ?? [];
  if (list.length >= MAX_SITE_CUSTOM_GROUPS) {
    Toast.error(`站内内容自定义分组不能超过 ${MAX_SITE_CUSTOM_GROUPS} 个`);
    return;
  }
  const g = addSiteCustomGroup(sc.value, "新分组");
  siteEditing.value = true;
  markDirty();
  nextTick(() => {
    const row = siteListEl.value?.querySelector<HTMLElement>(`[data-rkey="${g.id}"]`);
    row?.scrollIntoView({ block: "nearest", behavior: "smooth" });
    const input = row?.querySelector<HTMLInputElement>(".nav-sc-title-input");
    input?.focus();
    input?.select();
  });
}

function removeSiteGroupChip(chip: SiteGroupChip) {
  if (!chip.custom) {
    Toast.error("默认分组不能删除，可通过左侧开关关闭显示");
    return;
  }
  const key = chip.key;
  Dialog.warning({
    title: "删除分组",
    description: `确定删除站内导航分组「${chip.title || "自定义分组"}」？该分组的手动条目也会一并删除。`,
    confirmType: "danger",
    confirmText: "删除",
    cancelText: "取消",
    onConfirm: () => {
      if (!removeSiteGroup(sc.value, key)) return;
      if (siteItemsOpenKey.value === key) siteItemsOpenKey.value = null;
      selectedSiteGroupKeys.value = selectedSiteGroupKeys.value.filter((k) => k !== key);
      markDirty();
    },
  });
}

function onSiteDragStart(event: DragEvent, key: string) {
  siteDragKey.value = key;
  siteDrop.value = null;
  const handle = event.currentTarget as HTMLElement | null;
  const row = handle?.closest(".nav-sc-editrow");
  if (row && event.dataTransfer) {
    try {
      event.dataTransfer.setDragImage(row, 24, 18);
    } catch {
      /* 某些浏览器不支持自定义拖影 */
    }
    event.dataTransfer.effectAllowed = "move";
    event.dataTransfer.setData("text/plain", "sitegroup");
  }
}

function onSiteDragOver(event: DragEvent, target: string) {
  const dragging = siteDragKey.value;
  if (!dragging || dragging === target) return;
  event.preventDefault();
  if (event.dataTransfer) event.dataTransfer.dropEffect = "move";
  const wrap = event.currentTarget as HTMLElement;
  const row = wrap.querySelector<HTMLElement>(".nav-sc-editrow") ?? wrap;
  const rect = row.getBoundingClientRect();
  siteDrop.value = { key: target, after: event.clientY > rect.top + rect.height / 2 };
}

function onSiteDrop(event: DragEvent, target: string) {
  event.preventDefault();
  const dragKey = siteDragKey.value;
  if (!dragKey) return endSiteDrag();
  const pos = siteDrop.value?.key === target ? siteDrop.value : null;
  reorderSiteGroup(sc.value, dragKey, target, !!pos?.after);
  endSiteDrag();
  markDirty();
}

function endSiteDrag() {
  siteDragKey.value = null;
  siteDrop.value = null;
}

function siteRowClass(key: string): Record<string, boolean> {
  const pos = siteDrop.value;
  return {
    "nav-drop-before": !!pos && pos.key === key && !pos.after,
    "nav-drop-after": !!pos && pos.key === key && pos.after,
    "nav-dragging": siteDragKey.value === key,
  };
}

/* 条目覆盖与手动条目 */

/** 某自动条目的覆盖设置与行内校验错误。 */
function itemOverrideValue(item: NavSiteAdminItem, field: "title" | "link"): string {
  const ov = findSiteOverride(sc.value, item.url);
  if (field === "title") return ov?.title ?? item.title ?? "";
  return ov?.link ?? item.link ?? "";
}

function itemOverrideError(item: NavSiteAdminItem): string {
  const ov = findSiteOverride(sc.value, item.url);
  if (!ov) return "";
  return siteOverrideError(ov.title ?? "", ov.link ?? "", item.url);
}

function itemHidden(item: NavSiteAdminItem): boolean {
  return findSiteOverride(sc.value, item.url)?.hidden === true;
}

/** 条目内容本身是否自带置顶（不含覆盖）。 */
function itemContentPinned(item: NavSiteAdminItem): boolean {
  if (typeof item.contentPinned === "boolean") return item.contentPinned;
  // 兼容未返回 contentPinned 的旧版后端：pinned 为 true 且没有本地覆盖时视为内容自带置顶
  return item.pinned === true && !findSiteOverride(sc.value, item.url);
}

function itemPinned(item: NavSiteAdminItem): boolean {
  // 置顶三态：覆盖里显式写了 boolean 则以覆盖为准；否则跟随内容自带置顶
  const ov = findSiteOverride(sc.value, item.url);
  if (ov && typeof ov.pinned === "boolean") return ov.pinned;
  return itemContentPinned(item);
}

function toggleItemPinned(item: NavSiteAdminItem) {
  const next = !itemPinned(item);
  if (itemContentPinned(item)) {
    // 内容自带置顶：取消置顶写 pinned:false 显式覆盖；重新置顶则清除覆盖（跟随内容默认）
    upsertSiteOverride(sc.value, item.url, { pinned: next ? null : false });
  } else {
    upsertSiteOverride(sc.value, item.url, { pinned: next ? true : null });
  }
  markDirty();
}

function onItemOverrideInput(item: NavSiteAdminItem, field: "title" | "link", event: Event) {
  const val = (event.target as HTMLInputElement).value;
  upsertSiteOverride(sc.value, item.url, field === "title" ? { title: val } : { link: val });
  markDirty();
}

function resetItemOverride(item: NavSiteAdminItem) {
  clearSiteOverride(sc.value, item.url);
  markDirty();
}

/** 自定义分组的手动条目（直接写 customGroups[].items）。 */
function manualItemsOf(chip: SiteGroupChip): NavSiteCustomItem[] {
  return chip.custom ? siteManualItems(chip.custom) : [];
}

function addManualItem(chip: SiteGroupChip) {
  if (!chip.custom) return;
  const list = siteManualItems(chip.custom);
  if (list.length >= MAX_SITE_MANUAL_ITEMS) {
    Toast.error(`手动条目不能超过 ${MAX_SITE_MANUAL_ITEMS} 个`);
    return;
  }
  addSiteManualItem(chip.custom);
  markDirty();
}

function removeManualItem(chip: SiteGroupChip, id: string) {
  if (!chip.custom) return;
  if (removeSiteManualItem(chip.custom, id)) {
    pruneItemOrderTokens(chip.key, [`m:${id}`]);
    siteItemSelTokens.value = siteItemSelTokens.value.filter((t) => t !== `m:${id}`);
    markDirty();
  }
}

/** 删除条目后同步清理 itemOrders 中已不存在的排序 token，避免配置里残留无效记录。 */
function pruneItemOrderTokens(key: string, removed: string[]) {
  const order = siteItemOrder(sc.value, key);
  if (!order.length) return;
  const remain = order.filter((t) => !removed.includes(t));
  if (remain.length !== order.length) setSiteItemOrder(sc.value, key, remain);
}

function onManualInput(chip: SiteGroupChip, item: NavSiteCustomItem, field: "name" | "url", event: Event) {
  const raw = (event.target as HTMLInputElement).value;
  if (field === "name") item.name = raw.slice(0, MAX_SITE_ITEM_NAME);
  else item.url = raw.trim().slice(0, 2048);
  markDirty();
}

function manualError(item: NavSiteCustomItem): string {
  const name = String(item.name ?? "").trim();
  if (!name) return "请填写条目名称";
  const url = String(item.url ?? "").trim();
  if (!url) return "请填写条目链接";
  if (!validUrl(url)) return "链接需以 http:// 或 https:// 开头";
  return "";
}

/** 自定义分组的聚合结果说明。 */
function customAutoHint(chip: SiteGroupChip): string {
  const admin = siteAdminOf(chip.key);
  if (siteAdminError.value) return `读取站点内容失败：${siteAdminError.value}`;
  if (siteAdminLoading.value && !admin) return "正在读取站点内容…";
  const p = chipPathValue(chip) || admin?.path || "";
  if (!admin) return p ? `暂无路径以 ${p} 开头的内容` : "保存后按二级地址聚合站点内容";
  const n = admin.auto.length;
  return n > 0 ? `按二级地址 ${p} 聚合到 ${n} 条内容` : `暂无路径以 ${p} 开头的内容`;
}

function siteItemsOf(chip: SiteGroupChip): number | null {
  const admin = siteAdminOf(chip.key);
  if (admin) return admin.auto.length + admin.manual.length;
  return null;
}

/* ---------------- 数据导出（静态 HTML） ---------------- */

const exportingHtml = ref(false);

async function onExportHtml() {
  if (exportingHtml.value) return;
  exportingHtml.value = true;
  try {
    await exportHtml();
    Toast.success("已按当前已保存的数据生成并下载 index.html");
  } catch (error) {
    Toast.error(errorMessage(error));
  } finally {
    exportingHtml.value = false;
  }
}

// 引擎列表变化（删除/排序）时，若正在编辑的引擎不存在了自动收起编辑区的定位依赖
watch(
  () => engines.value.length,
  (n) => {
    if (n === 0) engineEditing.value = false;
  }
);
watch(
  () => sc.value.enabled,
  (on) => {
    if (!on) closeSiteEditing();
  }
);
</script>

<template>
  <div class="nav-cards">
    <!-- 基本信息 -->
    <VCard title="基本信息">
      <div class="nav-grid">
        <label class="nav-field">
          <span class="nav-label">页面标题</span>
          <input
            v-model="settings.title"
            class="nav-input"
            type="text"
            :maxlength="60"
            placeholder="我的网址导航"
            aria-label="页面标题"
            @input="markDirty"
          />
        </label>
        <label class="nav-field">
          <span class="nav-label">页脚文字</span>
          <input
            v-model="settings.footer"
            class="nav-input"
            type="text"
            :maxlength="500"
            placeholder="Copyright © 2025–现在 你的域名"
            aria-label="页脚文字"
            @input="markDirty"
          />
        </label>
      </div>
      <p class="nav-hint nav-field-tip">
        页脚文字可输入品牌信息、备案号或网址（网址与域名会自动变成可点击链接），留空则不在前台显示页脚。
      </p>
      <div class="nav-divider"></div>
      <div class="nav-switch-row">
        <div class="nav-switch-text">
          <span class="nav-switch-title">显示时间与日期</span>
          <span class="nav-hint">在导航页顶部显示当前时间与日期。切换后自动保存。</span>
        </div>
        <VSwitch
          :model-value="settings.showClock"
          aria-label="显示时间与日期"
          @update:model-value="onShowClock"
        />
      </div>
      <div class="nav-switch-row">
        <div class="nav-switch-text">
          <span class="nav-switch-title">获取站点图标（第三方服务 favicon.im）</span>
          <span class="nav-hint">
            开启后，未单独设置图标的站点会按域名向第三方服务 favicon.im 请求图标，访客打开导航页时其 IP
            与所访问的域名会发送给该服务；默认关闭，仅显示首字或你自行设置的图标。只影响站点图标，搜索引擎图标请在下方「搜索引擎」中单独开启。切换后自动保存。
          </span>
        </div>
        <VSwitch
          :model-value="settings.faviconEnabled"
          aria-label="获取站点图标"
          @update:model-value="onFaviconEnabled"
        />
      </div>
    </VCard>

    <!-- 网站 Logo -->
    <VCard title="网站 Logo">
      <div class="nav-logo-row">
        <div class="nav-logo-thumb">
          <img :src="logoPreview" alt="Logo 预览" />
        </div>
        <div class="nav-logo-fields">
          <input
            class="nav-input"
            type="text"
            :value="settings.logo"
            placeholder="图片地址（https://…）或上传本地图片，留空使用默认 Logo"
            aria-label="网站 Logo 地址"
            spellcheck="false"
            @input="onLogoInput"
          />
          <div class="nav-logo-actions">
            <label class="nav-file-btn">
              <VButton size="sm" tabindex="-1">
                <template #icon><NavIcon name="upload" /></template>
                上传图片
              </VButton>
              <input
                type="file"
                accept="image/png,image/jpeg,image/webp,image/gif"
                aria-label="上传 Logo 图片"
                @change="onLogoFile"
              />
            </label>
            <VButton size="sm" @click="resetLogo">恢复默认</VButton>
            <span class="nav-hint">{{ logoHint }}</span>
          </div>
        </div>
      </div>
    </VCard>

    <!-- 搜索引擎 -->
    <VCard title="搜索引擎">
      <template #actions>
        <VButton
          size="sm"
          :type="engineEditing ? 'primary' : 'default'"
          @click="toggleEngineEditing"
        >
          {{ engineEditing ? "完成" : "编辑" }}
        </VButton>
      </template>
      <p class="nav-card-desc">
        前台搜索框可切换的搜索引擎；点击下方标签可快速开关，第一个开启的会作为默认引擎。
      </p>
      <div class="nav-switch-row nav-engine-favrow">
        <div class="nav-switch-text">
          <span class="nav-switch-title">获取搜索引擎图标（第三方服务 favicon.im）</span>
          <span class="nav-hint">
            开启后，未单独设置图标的搜索引擎会按域名向第三方服务 favicon.im 请求图标；与「获取站点图标」相互独立，关闭时只显示默认图标符号。切换后自动保存。
          </span>
        </div>
        <VSwitch
          :model-value="settings.engineFaviconEnabled"
          aria-label="获取搜索引擎图标"
          @update:model-value="onEngineFaviconEnabled"
        />
      </div>
      <div v-if="engines.length" class="nav-chips" role="group" aria-label="搜索引擎开关">
        <button
          v-for="e in engines"
          :key="e.id"
          type="button"
          class="nav-chip"
          :class="{ 'is-on': isEngineOn(e) }"
          :title="isEngineOn(e) ? '已开启，点击关闭' : '未开启，点击开启'"
          :aria-pressed="isEngineOn(e)"
          @click="toggleEngine(e, !isEngineOn(e))"
        >
          <span class="nav-chip-ic">
            <EngineIcon :engine="e" :favicon-enabled="settings.engineFaviconEnabled" />
          </span>
          <span>{{ e.name || "未命名" }}</span>
        </button>
      </div>
      <div v-else class="nav-adv-empty">还没有搜索引擎，点右上角「编辑」添加</div>

      <div v-if="engineEditing" ref="engineListEl" class="nav-engine-list">
        <p class="nav-hint">
          按住左侧手柄可拖动排序；每行只显示图标、名称与状态，点右侧「更多设置」编辑名称、搜索地址、主页地址与图标地址。
        </p>
        <div
          v-for="e in engines"
          :key="e.id"
          class="nav-engine-wrap"
          :class="engineRowClass(e.id)"
          :data-eid="e.id"
          @dragover="onEngineDragOver($event, e)"
          @drop="onEngineDrop($event, e)"
          @dragend="endEngineDrag"
        >
          <div
            class="nav-engine-row"
            :class="{
              'is-invalid': !!firstEngineError(engineErrors(e)),
              'is-open': engineOpenId === e.id,
            }"
            :title="firstEngineError(engineErrors(e)) || undefined"
          >
            <button
              type="button"
              class="nav-drag-handle"
              draggable="true"
              title="按住拖动排序"
              aria-label="按住拖动排序"
              @dragstart="onEngineDragStart($event, e.id)"
            >
              <NavIcon name="grip" />
            </button>
            <span class="nav-engine-ic">
              <EngineIcon :engine="e" :favicon-enabled="settings.engineFaviconEnabled" />
            </span>
            <span class="nav-engine-name">{{ e.name || "未命名" }}</span>
            <span v-if="e.id === firstEnabledId" class="nav-tag nav-tag--def">默认</span>
            <span v-if="!isEngineOn(e)" class="nav-tag nav-tag--off">未开启</span>
            <span v-if="firstEngineError(engineErrors(e))" class="nav-tag nav-tag--err">配置有误</span>
            <span class="nav-spacer"></span>
            <div class="nav-row-actions">
              <button
                type="button"
                class="nav-iconbtn"
                :class="{ 'is-on': engineOpenId === e.id }"
                title="更多设置"
                aria-label="更多设置"
                :aria-expanded="engineOpenId === e.id"
                @click="toggleEngineAdvanced(e.id)"
              >
                <NavIcon name="tune" />
              </button>
              <button
                type="button"
                class="nav-iconbtn is-danger"
                title="删除"
                aria-label="删除搜索引擎"
                @click="removeEngine(e)"
              >
                <NavIcon name="trash" />
              </button>
            </div>
          </div>
          <div v-if="engineOpenId === e.id" class="nav-engine-fields">
            <label class="nav-engine-field">
              <span>名称</span>
              <input
                class="nav-input nav-engine-name-input"
                :class="{ 'is-invalid': !!engineErrors(e).name }"
                type="text"
                :value="e.name"
                :maxlength="MAX_ENGINE_NAME"
                placeholder="例如：必应"
                aria-label="搜索引擎名称"
                @input="onEngineNameInput(e, $event)"
              />
            </label>
            <label class="nav-engine-field">
              <span>搜索地址</span>
              <input
                class="nav-input"
                :class="{ 'is-invalid': !!engineErrors(e).search }"
                type="text"
                :value="e.search"
                placeholder="https://www.example.com/search?q="
                spellcheck="false"
                title="查询前缀，也可用 %s 作为关键词占位"
                aria-label="搜索地址"
                @input="onEngineSearchInput(e, $event)"
              />
            </label>
            <label class="nav-engine-field">
              <span>主页地址<em>可选</em></span>
              <input
                class="nav-input"
                :class="{ 'is-invalid': !!engineErrors(e).home }"
                type="text"
                :value="e.home"
                placeholder="留空取搜索地址域名"
                spellcheck="false"
                aria-label="主页地址"
                @input="onEngineHomeInput(e, $event)"
              />
            </label>
            <label class="nav-engine-field">
              <span>图标地址<em>可选</em></span>
              <input
                class="nav-input"
                :class="{ 'is-invalid': !!engineErrors(e).icon }"
                type="text"
                :value="e.icon"
                placeholder="留空按「获取搜索引擎图标」开关决定是否自动获取"
                spellcheck="false"
                aria-label="图标地址"
                @input="onEngineIconInput(e, $event)"
              />
            </label>
            <p v-if="firstEngineError(engineErrors(e))" class="nav-engine-msg">
              {{ firstEngineError(engineErrors(e)) }}
            </p>
          </div>
        </div>
        <div class="nav-add-line">
          <VButton size="sm" type="primary" @click="addEngine">
            <template #icon><NavIcon name="plus" /></template>
            添加搜索引擎
          </VButton>
          <span class="nav-hint">最多 {{ MAX_ENGINES }} 个；搜索地址可用 %s 作为关键词占位，留空时自动拼接关键词。</span>
        </div>
      </div>
    </VCard>

    <!-- 站内内容导航 -->
    <VCard title="站内内容导航">
      <template #actions>
        <VButton size="sm" :type="siteEditing ? 'primary' : 'default'" @click="toggleSiteEditing">
          {{ siteEditing ? "完成" : "编辑" }}
        </VButton>
      </template>
      <div class="nav-switch-row nav-sc-switchrow">
        <div class="nav-switch-text">
          <span class="nav-switch-title">把本站已发布的文章、页面、分类与标签聚合为导航分组</span>
          <span class="nav-hint">
            只读取本站已发布且公开的内容，显示在前台导航页的「站内导航」模式中：访客可在页面顶部切换「常规导航 / 站内导航」，无需手动维护链接，新增文章或新建分类后刷新导航页即可看到。切换后自动保存。
          </span>
        </div>
        <VSwitch v-model="scEnabled" aria-label="启用站内内容导航" />
      </div>

      <!-- 博客站点地址：站内内容链接的基址（导航站与博客站域名分开时使用） -->
      <div class="nav-sc-baseurl">
        <label class="nav-label" for="nav-sc-baseurl-input">博客站点地址</label>
        <div class="nav-sc-baseurl-row">
          <input
            id="nav-sc-baseurl-input"
            class="nav-input nav-sc-baseurl-input"
            :class="{ 'is-invalid': !!siteBaseError }"
            type="text"
            :value="siteBaseInput"
            :maxlength="MAX_SITE_BASE_URL"
            :disabled="!sc.enabled"
            :placeholder="siteBasePlaceholder"
            spellcheck="false"
            autocomplete="off"
            aria-label="博客站点地址"
            @input="onSiteBaseInput"
          />
          <button
            v-if="siteBaseDefault && siteBaseInput"
            type="button"
            class="nav-ai-linkbtn"
            title="清空后恢复默认：使用当前导航站主域名"
            @click="siteBaseInput = ''"
          >
            恢复默认
          </button>
        </div>
        <p v-if="siteBaseError" class="nav-sc-rowmsg">{{ siteBaseError }}</p>
        <p v-else class="nav-hint">
          站内导航条目的跳转基址：留空时默认使用导航站主域名（{{ siteBaseDefault || "当前访问域名只保留主域名" }}），再将文章、页面、分类与标签的路径拼接其后；导航站与博客站域名不同时请填写博客地址（如 https://liix.cn）。
        </p>
      </div>

      <!-- 分组胶囊：与搜索引擎一样点击即开关（选中 = 开启，未选 = 关闭）；关闭时胶囊呈灰色 -->
      <div class="nav-sc-chips" :class="{ 'is-off': !sc.enabled }" role="group" aria-label="站内导航分组开关">
        <button
          v-for="chip in siteChips"
          :key="chip.key"
          type="button"
          class="nav-chip nav-sc-chip"
          :class="{ 'is-on': chipEnabled(chip), 'is-dim': !chipEnabled(chip) }"
          :disabled="!sc.enabled"
          :title="`${chip.title} · ${chip.path}（${chipEnabled(chip) ? '已显示，点击关闭' : '已关闭，点击开启'}）`"
          :aria-pressed="chipEnabled(chip)"
          @click="onSiteChipToggle(chip, !chipEnabled(chip))"
        >
          <span>{{ chip.title }}</span>
          <span v-if="chip.kind === 'custom'" class="nav-tag nav-tag--muted">自定义</span>
          <span v-if="siteEditing && chipEnabled(chip) && siteItemsOf(chip)" class="nav-sc-chip-count">{{
            siteItemsOf(chip)
          }}</span>
        </button>
      </div>

      <!-- 未编辑：只读说明，点击「编辑」后才显示各分组的编辑栏 -->
      <p v-if="!siteEditing" class="nav-hint nav-sc-tip">
        点击上方分类标签可快捷开启或关闭对应分组；点击右上角「编辑」可修改分组标题、二级地址、最多显示条数与站点条目。
      </p>

      <!-- 编辑：分组列表（拖动排序、开关、删、行内改标题/二级地址/条数） -->
      <div v-if="siteEditing" ref="siteListEl" class="nav-sc-editlist" :class="{ 'is-off': !sc.enabled }">
        <!-- 分组批量操作条：按点击顺序排序 / 禁用 / 启用 / 删除 -->
        <div class="nav-batchbar nav-batchbar--top nav-sc-batchbar">
          <label class="nav-check">
            <NavTriCheckbox
              :model-value="allSiteGroupsChecked"
              :indeterminate="someSiteGroupsChecked"
              :disabled="!sc.enabled"
              aria-label="全选分类"
              @update:model-value="toggleAllSiteGroups"
            />
            全选分类
          </label>
          <span class="nav-batch-count" title="按勾选点击的先后顺序记录"
            >已选 {{ selectedSiteGroupKeys.length }} 项（按点击顺序）</span
          >
          <div class="nav-batchbar-acts">
            <VButton
              size="sm"
              :disabled="selectedSiteGroupKeys.length < 2"
              title="按点击选择的先后顺序排列选中的分类（排在最前，其余保持原顺序）"
              @click="applySiteGroupSortClick"
            >
              保存排序
            </VButton>
            <VButton
              size="sm"
              :disabled="!selectedSiteGroupKeys.length"
              title="禁用选中的分类（前台不显示）"
              @click="setSelectedSiteGroupsDisabled(false)"
            >
              禁用
            </VButton>
            <VButton
              size="sm"
              :disabled="!selectedSiteGroupKeys.length"
              title="启用选中的分类"
              @click="setSelectedSiteGroupsDisabled(true)"
            >
              启用
            </VButton>
            <VButton
              size="sm"
              type="danger"
              :disabled="!selectedSiteGroupKeys.length"
              title="删除选中的分类（默认分组不可删除）"
              @click="deleteSelectedSiteGroups"
            >
              删除
            </VButton>
          </div>
        </div>
        <p class="nav-hint">
          勾选分类可按点击顺序点「保存排序」，也能批量禁用、启用或删除；拖动左侧手柄可调整分组顺序；每行可编辑分组标题、二级地址与最多显示条数，点右侧「更多设置」编辑站点条目；修改分组标题后前台对应分组标题同步变化，保存后生效。
        </p>
        <div
          v-for="chip in siteChips"
          :key="chip.key"
          class="nav-sc-editwrap"
          :class="siteRowClass(chip.key)"
          :data-rkey="chip.key"
          @dragover="onSiteDragOver($event, chip.key)"
          @drop="onSiteDrop($event, chip.key)"
          @dragend="endSiteDrag"
        >
          <div
            class="nav-sc-editrow"
            :class="{ 'is-invalid': !!chipError(chip), 'is-open': siteItemsOpenKey === chip.key }"
            :title="chipError(chip) || undefined"
          >
            <button
              type="button"
              class="nav-drag-handle"
              draggable="true"
              title="按住拖动排序"
              aria-label="按住拖动排序"
              @dragstart="onSiteDragStart($event, chip.key)"
            >
              <NavIcon name="grip" />
            </button>
            <NavTriCheckbox
              :model-value="selectedSiteGroupKeys.includes(chip.key)"
              :order="selectedSiteGroupKeys.includes(chip.key) ? selectedSiteGroupKeys.indexOf(chip.key) + 1 : null"
              :disabled="!sc.enabled"
              :aria-label="`选择分类「${chip.title}」`"
              @update:model-value="(v) => toggleSiteGroupChecked(chip.key, v)"
            />
            <input
              class="nav-input nav-sc-title-input"
              type="text"
              :value="chipTitleValue(chip)"
              :maxlength="MAX_SITE_TITLE"
              :disabled="!sc.enabled"
              :placeholder="chipTitlePlaceholder(chip)"
              :aria-label="`${chip.title}分组标题`"
              @input="onSiteChipTitleInput(chip, $event)"
            />
            <input
              class="nav-input nav-sc-path-input"
              :class="{ 'is-invalid': !!chipPathError(chip) }"
              type="text"
              :value="chipPathValue(chip)"
              :maxlength="MAX_SITE_PATH + 8"
              :disabled="!sc.enabled"
              placeholder="/path/"
              spellcheck="false"
              title="二级地址（URL 路径前缀），如 /archives/、/notes/"
              :aria-label="`${chip.title}二级地址`"
              @input="onSiteChipPathInput(chip, $event)"
            />
            <input
              class="nav-input nav-sc-max-input nav-input--num"
              type="number"
              min="1"
              :max="MAX_SITE_COUNT"
              :value="chipMaxValue(chip)"
              :disabled="!sc.enabled"
              aria-label="最多显示条数"
              title="最多显示条数（1~50）"
              @input="onSiteChipMaxInput(chip, $event)"
            />
            <div class="nav-row-actions">
              <button
                type="button"
                class="nav-iconbtn"
                :class="{ 'is-on': siteItemsOpenKey === chip.key }"
                title="更多设置（编辑站点条目：隐藏、置顶、改名、改链接）"
                aria-label="更多设置"
                :aria-expanded="siteItemsOpenKey === chip.key"
                @click="toggleSiteItems(chip.key)"
              >
                <NavIcon name="tune" />
              </button>
              <button
                type="button"
                class="nav-iconbtn is-danger"
                title="删除分组"
                :aria-label="`删除分组 ${chip.title}`"
                @click="removeSiteGroupChip(chip)"
              >
                <NavIcon name="trash" />
              </button>
            </div>
          </div>
          <p v-if="chipError(chip)" class="nav-sc-rowmsg">{{ chipError(chip) }}</p>

          <!-- 站点条目编辑面板 -->
          <div v-if="siteItemsOpenKey === chip.key" class="nav-sc-items">
            <div class="nav-sc-itemshead">
              <span class="nav-sc-itemstitle">「{{ chip.title }}」的站点条目</span>
              <span class="nav-hint"
                >隐藏（禁用）的条目不显示在前台；改名与改链接只影响前台显示，不改原内容；勾选条目按点击顺序点「保存排序」即可调整分组内顺序。</span
              >
              <button
                type="button"
                class="nav-ai-linkbtn nav-sc-itemsrefresh"
                :disabled="siteAdminLoading"
                @click="refreshSiteGroups"
              >
                <NavIcon name="refresh" />
                <span>刷新条目</span>
              </button>
            </div>
            <p v-if="siteAdminError" class="nav-sc-rowmsg">{{ siteAdminError }}</p>
            <template v-else>
              <template v-if="siteAdminOf(chip.key) || siteItemRows.length || chip.custom">
                <!-- 条目批量操作条（与站点页一致）：全选 / 已选（按点击顺序）/ 保存排序 / 复制 / 移动 / 禁用 / 启用 / 删除 -->
                <div v-if="siteItemRows.length" class="nav-batchbar nav-sc-item-batchbar">
                  <label class="nav-check">
                    <NavTriCheckbox
                      :model-value="allSiteItemsChecked"
                      :indeterminate="someSiteItemsChecked"
                      aria-label="全选条目"
                      @update:model-value="toggleAllSiteItems"
                    />
                    全选
                  </label>
                  <span class="nav-batch-count" title="按勾选点击的先后顺序记录"
                    >已选 {{ siteItemSelTokens.length }} 项（按点击顺序）</span
                  >
                  <div class="nav-batchbar-acts">
                    <VButton
                      size="sm"
                      :disabled="siteItemSelTokens.length < 2"
                      title="按点击选择的先后顺序排列选中的条目（排在最前，其余保持原顺序）"
                      @click="applySiteItemSort(chip)"
                    >
                      保存排序
                    </VButton>
                    <VButton
                      size="sm"
                      :disabled="!siteItemSelTokens.length || !chip.custom"
                      class="nav-sc-item-hide-add"
                      :title="chip.custom ? '复制选中的手动条目到指定分类' : '自动聚合条目来自站点内容，不能复制'"
                      @click="openSiteItemPick(chip, 'copy')"
                    >
                      复制
                    </VButton>
                    <VButton
                      size="sm"
                      :disabled="!siteItemSelTokens.length || !chip.custom"
                      class="nav-sc-item-hide-move"
                      :title="chip.custom ? '移动选中的手动条目到指定分类' : '自动聚合条目来自站点内容，不能移动'"
                      @click="openSiteItemPick(chip, 'move')"
                    >
                      移动
                    </VButton>
                    <VButton
                      size="sm"
                      :disabled="!siteItemSelTokens.length"
                      title="禁用选中的条目（前台不显示）"
                      @click="setSelectedSiteItemsDisabled(chip, false)"
                    >
                      禁用
                    </VButton>
                    <VButton
                      size="sm"
                      :disabled="!siteItemSelTokens.length"
                      title="启用选中的条目"
                      @click="setSelectedSiteItemsDisabled(chip, true)"
                    >
                      启用
                    </VButton>
                    <VButton
                      size="sm"
                      type="danger"
                      :disabled="!siteItemSelTokens.length || !chip.custom"
                      :title="chip.custom ? '删除选中的手动条目' : '自动聚合条目不能删除'"
                      @click="deleteSelectedSiteItems(chip)"
                    >
                      删除
                    </VButton>
                  </div>
                </div>
                <div v-if="siteItemRows.length" class="nav-sc-itemlist">
                  <div
                    v-for="row in siteItemRows"
                    :key="row.token"
                    class="nav-sc-itemrow"
                    :class="{
                      'is-selected': siteItemSelTokens.includes(row.token),
                      'is-off': row.kind === 'auto' ? itemHidden(row.auto!) : row.manual?.hidden === true,
                    }"
                    @click="onSiteItemRowClick($event, row.token)"
                  >
                    <NavTriCheckbox
                      :model-value="siteItemSelTokens.includes(row.token)"
                      :order="siteItemSelTokens.includes(row.token) ? siteItemSelTokens.indexOf(row.token) + 1 : null"
                      :aria-label="
                        row.kind === 'auto'
                          ? `选择条目 ${row.auto!.name}`
                          : `选择手动条目 ${row.manual!.name || '未命名'}`
                      "
                      @update:model-value="(v) => toggleSiteItemChecked(row.token, v)"
                    />
                    <template v-if="row.kind === 'auto'">
                      <input
                        class="nav-input nav-sc-itemtitle"
                        type="text"
                        :value="itemOverrideValue(row.auto!, 'title')"
                        :maxlength="MAX_SITE_ITEM_NAME"
                        :placeholder="row.auto!.name || '名称'"
                        :aria-label="`${row.auto!.name}显示名称`"
                        @input="onItemOverrideInput(row.auto!, 'title', $event)"
                      />
                      <input
                        class="nav-input nav-sc-itemlink"
                        type="text"
                        :value="itemOverrideValue(row.auto!, 'link')"
                        :placeholder="autoLinkHint(row.auto!)"
                        :title="autoLinkHint(row.auto!)"
                        spellcheck="false"
                        :aria-label="`${row.auto!.name}显示链接`"
                        @input="onItemOverrideInput(row.auto!, 'link', $event)"
                      />
                      <span v-if="itemHidden(row.auto!)" class="nav-tag nav-tag--off" title="禁用后前台不显示">已禁用</span>
                      <button
                        type="button"
                        class="nav-iconbtn"
                        :class="{ 'is-on': itemPinned(row.auto!) }"
                        title="置顶"
                        :aria-label="`置顶 ${row.auto!.name}`"
                        :aria-pressed="itemPinned(row.auto!)"
                        @click="toggleItemPinned(row.auto!)"
                      >
                        <NavIcon name="up" />
                      </button>
                      <button
                        type="button"
                        class="nav-iconbtn"
                        :disabled="!findSiteOverride(sc, row.auto!.url)"
                        title="恢复默认"
                        :aria-label="`恢复 ${row.auto!.name} 默认`"
                        @click="resetItemOverride(row.auto!)"
                      >
                        <NavIcon name="refresh" />
                      </button>
                      <p v-if="itemOverrideError(row.auto!)" class="nav-sc-rowmsg nav-sc-itemmsg">
                        {{ itemOverrideError(row.auto!) }}
                      </p>
                    </template>
                    <template v-else>
                      <input
                        class="nav-input nav-sc-itemtitle"
                        type="text"
                        :value="row.manual!.name"
                        :maxlength="MAX_SITE_ITEM_NAME"
                        placeholder="条目名称"
                        aria-label="手动条目名称"
                        @input="onManualInput(chip, row.manual!, 'name', $event)"
                      />
                      <input
                        class="nav-input nav-sc-itemlink"
                        type="text"
                        :value="row.manual!.url"
                        placeholder="https://…"
                        spellcheck="false"
                        aria-label="手动条目链接"
                        @input="onManualInput(chip, row.manual!, 'url', $event)"
                      />
                      <span
                        v-if="row.manual!.hidden === true"
                        class="nav-tag nav-tag--off"
                        title="禁用后前台不显示"
                        >已禁用</span
                      >
                      <button
                        type="button"
                        class="nav-iconbtn is-danger"
                        title="删除条目"
                        aria-label="删除手动条目"
                        @click="removeManualItem(chip, row.manual!.id)"
                      >
                        <NavIcon name="trash" />
                      </button>
                      <p v-if="manualError(row.manual!)" class="nav-sc-rowmsg nav-sc-itemmsg">
                        {{ manualError(row.manual!) }}
                      </p>
                    </template>
                  </div>
                </div>
                <p v-else-if="chip.custom" class="nav-hint nav-sc-itemsempty">{{ customAutoHint(chip) }}</p>
                <p v-else class="nav-hint nav-sc-itemsempty">该分组暂无汇聚到的站点内容。</p>
              </template>
              <p v-else-if="siteAdminLoading" class="nav-hint nav-sc-itemsempty">正在读取站点内容…</p>
            </template>

            <!-- 自定义分组：手动条目操作 -->
            <template v-if="chip.custom">
              <div class="nav-sc-manualhead">
                <span class="nav-sc-itemstitle">手动条目</span>
                <span class="nav-hint">{{ customAutoHint(chip) }}</span>
              </div>
              <div class="nav-add-line nav-sc-manualadd">
                <VButton size="sm" :disabled="!sc.enabled" @click="addManualItem(chip)">
                  <template #icon><NavIcon name="plus" /></template>
                  添加手动条目
                </VButton>
              </div>
            </template>
          </div>
        </div>

        <div class="nav-add-line">
          <VButton size="sm" type="primary" :disabled="!sc.enabled" @click="addSiteGroup">
            <template #icon><NavIcon name="folderPlus" /></template>
            添加分组
          </VButton>
          <span class="nav-hint">
            最多 {{ MAX_SITE_CUSTOM_GROUPS }} 个自定义分组；二级地址（URL 路径前缀）需以 / 开头和结尾，只含小写字母、数字、- 与 _，例如 /notes/。
          </span>
        </div>
      </div>
    </VCard>

    <!-- 数据 -->
    <VCard title="数据">
      <div class="nav-data-row">
        <VButton size="sm" :loading="exportingHtml" @click="onExportHtml">
          <template #icon><NavIcon name="download" /></template>
          导出 HTML
        </VButton>
      </div>
      <p class="nav-card-desc nav-data-tip">
        数据保存在 Halo 自定义模型 NavConfig 中，保存后自动持久化；导出 HTML 会按当前已保存的数据生成静态页。
      </p>
    </VCard>
  </div>

  <!-- 手动条目复制 / 移动目标分组选择 -->
  <NavPickGroupModal
    v-if="sitePickState"
    :title="sitePickState.title"
    :message="sitePickState.message"
    :groups="sitePickGroups"
    :counts="sitePickCounts"
    count-unit="个条目"
    :active-group-id="sitePickState.chipKey"
    :default-id="sitePickState.defaultId"
    :ok-text="sitePickState.okText"
    @close="sitePickState = null"
    @pick="onSitePick"
  />
</template>
