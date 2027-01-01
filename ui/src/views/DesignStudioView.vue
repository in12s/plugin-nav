<script setup lang="ts">
/**
 * 页面设计工作室（独立路由页）：
 * 左侧竖向菜单「AI / 布局 / 效果 / 样式 / 配置」，中间为当前分区的编辑面板，右侧为实时预览（可切换电脑端 / 平板端 / 手机端）。
 * AI 分区默认「页面设计」（AI 调整页面样式），可切换到「站点设计」（AI 生成分类与站点草稿，应用到本地站点）。
 * 改动只进入本地草稿并立即刷新预览；点顶部「保存」写入页面设计与站点草稿，「保存并启用」同时应用到站点前台主题；
 * AI 站点设计「应用到站点」与「撤销上次应用到站点」会立即自动保存并刷新预览，无需再点顶部「保存」。
 */
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from "vue";
import { onBeforeRouteLeave, useRoute, useRouter } from "vue-router";
import { Dialog, Toast, VAlert, VButton, VLoading } from "@halo-dev/components";
import type { NavDesign, NavGroup, NavSpec, NavTheme, NavThemePreviewMode } from "@/types/nav";
import type { NavIconName } from "@/types/icons";
import {
  MAX_DESIGNS,
  blankTemplate,
  newDesignId,
  starterById,
  validateDesignMeta,
} from "@/utils/designs";
import { normalizeTheme } from "@/utils/theme";
import { validateSpec } from "@/utils/nav";
import { CONTEXT_PATH, conflictStateOf, errorMessage, fetchState, saveState } from "@/api/nav";
import { resetAiSession } from "@/stores/ai";
import { resetThemeAiSession } from "@/stores/themeAi";
import NavIcon from "@/components/NavIcon.vue";
import SiteAiPanel from "@/components/SiteAiPanel.vue";
import ThemeAiPanel from "@/components/ThemeAiPanel.vue";
import ThemeColorControls from "@/components/ThemeColorControls.vue";
import ThemeLayoutControls from "@/components/ThemeLayoutControls.vue";
import ThemeEffectControls from "@/components/ThemeEffectControls.vue";
import ThemeAppearanceControls from "@/components/ThemeAppearanceControls.vue";
import ThemeConfigControls from "@/components/ThemeConfigControls.vue";
import ThemeSwitchControls from "@/components/ThemeSwitchControls.vue";

const route = useRoute();
const router = useRouter();

type StudioSection = "ai" | "layout" | "effect" | "style" | "config";
const SECTIONS: Array<{ id: StudioSection; label: string; icon: NavIconName }> = [
  { id: "ai", label: "AI", icon: "sparkles" },
  { id: "layout", label: "布局", icon: "layout" },
  { id: "effect", label: "效果", icon: "effects" },
  { id: "style", label: "样式", icon: "palette" },
  { id: "config", label: "配置", icon: "tune" },
];

/** AI 分区的两种设计对象：页面设计（页面样式，默认）/ 站点设计（分类 + 站点内容）。 */
type AiTarget = "page" | "site";
const AI_TARGETS: Array<{ id: AiTarget; label: string; hint: string }> = [
  { id: "page", label: "页面设计", hint: "AI 调整配色、背景特效、交互样式与卡片样式" },
  { id: "site", label: "站点设计", hint: "AI 生成分类与站点草稿，应用到站点内容" },
];

type DeviceId = "desktop" | "tablet" | "mobile";
const DEVICES: Array<{ id: DeviceId; label: string; icon: NavIconName; width: number; height: number }> = [
  { id: "desktop", label: "电脑端", icon: "desktop", width: 1440, height: 900 },
  { id: "tablet", label: "平板端", icon: "tablet", width: 820, height: 1180 },
  { id: "mobile", label: "手机端", icon: "mobile", width: 390, height: 844 },
];
const PREVIEW_MODES = [
  { id: "system", label: "跟随设计" },
  { id: "light", label: "浅色" },
  { id: "dark", label: "深色" },
];

const spec = ref<NavSpec | null>(null);
const loading = ref(true);
const loadError = ref("");
const saving = ref(false);
const notFound = ref(false);
const section = ref<StudioSection>("ai");
const aiTarget = ref<AiTarget>("page");
const designId = ref("");

const draft = reactive<{ name: string; description: string; theme: NavTheme }>({
  name: "",
  description: "",
  theme: blankTemplate().theme,
});
/** 初始化或保存后的草稿快照，用于判断是否有未保存修改。 */
const snapshot = ref("");
/** 初始化或保存后的站点分组快照（AI 站点设计应用的站点改动也会进入未保存状态）。 */
const snapshotGroups = ref("");
/** AI 站点设计最近一次应用到站点前的分组快照，用于撤销。 */
const siteUndo = ref<NavGroup[] | null>(null);

let loadToken = 0;

const isNew = computed(() => !spec.value || !designId.value);
const draftFingerprint = computed(() =>
  JSON.stringify({
    name: draft.name.trim(),
    description: draft.description.trim(),
    theme: normalizeTheme(draft.theme),
  })
);
const groupsKey = computed(() => JSON.stringify(spec.value?.groups ?? []));
const dirty = computed(
  () =>
    !!spec.value &&
    (draftFingerprint.value !== snapshot.value || groupsKey.value !== snapshotGroups.value)
);
const isActive = computed(
  () => !!designId.value && spec.value?.settings.activeDesignId === designId.value
);
const canSave = computed(
  () => !!spec.value && !saving.value && !notFound.value && (isNew.value || dirty.value)
);
/** 保存并启用：未在使用中且配置已加载即可（即使没有新改动，也允许把已保存的设计启用）。 */
const canEnable = computed(
  () => !!spec.value && !saving.value && !notFound.value && !isActive.value
);
const themeKey = computed(() => JSON.stringify(normalizeTheme(draft.theme)));
/** 预览实际使用的深浅：跟随设计时按当前设计的默认深浅（system 再按系统偏好），保证深色模板/设计能看到深色预览。 */
const effectivePreviewMode = computed<"light" | "dark">(() => {
  if (previewMode.value === "light" || previewMode.value === "dark") return previewMode.value;
  const dm = normalizeTheme(draft.theme).defaultMode;
  if (dm === "light" || dm === "dark") return dm;
  return typeof window !== "undefined" && window.matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light";
});

/* ---------------- 初始化 ---------------- */

function applyDraftTheme(theme: NavTheme | null | undefined) {
  draft.theme = normalizeTheme(JSON.parse(JSON.stringify(theme ?? null)) as Partial<NavTheme>);
}

function initFromStarter() {
  const param = typeof route.query.template === "string" ? route.query.template : "";
  const starter = starterById(param) ?? blankTemplate();
  designId.value = "";
  draft.name = starter.name;
  draft.description = starter.description;
  applyDraftTheme(starter.theme);
  snapshot.value = draftFingerprint.value;
  snapshotGroups.value = groupsKey.value;
  section.value = "ai";
}

function initFromDesign(d: NavDesign) {
  designId.value = d.id;
  draft.name = d.name;
  draft.description = d.description;
  applyDraftTheme(d.theme);
  snapshot.value = draftFingerprint.value;
  snapshotGroups.value = groupsKey.value;
}

async function load() {
  const token = ++loadToken;
  loading.value = true;
  loadError.value = "";
  notFound.value = false;
  // 每个设计单独开始 AI 对话；避免上一个设计未应用的 AI 结果带到当前设计
  resetThemeAiSession();
  resetAiSession();
  siteUndo.value = null;
  aiTarget.value = "page";
  try {
    const state = await fetchState();
    if (token !== loadToken) return;
    spec.value = state;
    const id = typeof route.params.id === "string" ? route.params.id : "";
    if (id) {
      const target = state.settings.designs.find((d) => d.id === id);
      if (!target) {
        notFound.value = true;
      } else {
        initFromDesign(target);
      }
    } else {
      initFromStarter();
    }
  } catch (error) {
    if (token !== loadToken) return;
    loadError.value = errorMessage(error);
    Toast.error(loadError.value);
  } finally {
    if (token === loadToken) {
      loading.value = false;
      void nextTick(setupStage);
    }
  }
}

onMounted(() => {
  window.addEventListener("keydown", onKeydown);
  window.addEventListener("beforeunload", onBeforeUnload);
  window.addEventListener("resize", onResize);
  void load();
});

// 同一组件内切换设计（例如从新建保存后替换为编辑路由时保持当前状态；其它路由变化重新加载）
watch(
  () => route.fullPath,
  () => {
    if (loading.value) return;
    const id = typeof route.params.id === "string" ? route.params.id : "";
    if (id && id === designId.value && !notFound.value) return;
    void load();
  }
);

/* ---------------- 表单 ---------------- */

function onNameInput(event: Event) {
  draft.name = (event.target as HTMLInputElement).value;
}

function applyThemeFromAi(next: NavTheme) {
  draft.theme = normalizeTheme(JSON.parse(JSON.stringify(next)) as Partial<NavTheme>);
}

/**
 * AI 站点设计：记录应用前的站点分组（供撤销），再把结果写入站点草稿并立即自动保存，
 * 保存成功后刷新右侧预览（无需再点顶部「保存」）。
 */
function onSiteAiApply(groups: NavGroup[]) {
  if (!spec.value) return;
  siteUndo.value = JSON.parse(JSON.stringify(spec.value.groups)) as NavGroup[];
  spec.value.groups = groups;
  void autoSave("已应用到站点并保存");
}

function undoAiApply() {
  if (!spec.value || !siteUndo.value) return;
  spec.value.groups = siteUndo.value;
  siteUndo.value = null;
  void autoSave("已撤销应用到站点的改动并保存");
}

/** 开关类控件与 AI 站点应用后直接保存（无需再点顶部「保存」）；保存中再次触发会在完成后补存。 */
let autoSaveQueued = false;
let autoSaveText: string | undefined;
async function autoSave(okText?: string) {
  if (!spec.value || notFound.value) return;
  if (saving.value) {
    autoSaveQueued = true;
    if (okText) autoSaveText = okText;
    return;
  }
  await persist(false, okText);
  if (autoSaveQueued) {
    autoSaveQueued = false;
    const pendingText = autoSaveText;
    autoSaveText = undefined;
    if (dirty.value) void autoSave(pendingText);
  }
}

/* ---------------- 保存 ---------------- */

function handleSaveError(error: unknown) {
  const conflict = conflictStateOf(error);
  if (conflict) {
    Dialog.warning({
      title: "配置已更新",
      description: `${errorMessage(error)}，是否重新加载最新配置？`,
      confirmText: "重新加载",
      cancelText: "取消",
      onConfirm: () => {
        resetThemeAiSession();
        resetAiSession();
        siteUndo.value = null;
        spec.value = conflict;
        const id = designId.value;
        if (id) {
          const target = conflict.settings.designs.find((d) => d.id === id);
          if (target) {
            initFromDesign(target);
            Toast.success("已加载最新配置");
            return;
          }
        }
        initFromStarter();
        Toast.success("已加载最新配置");
      },
    });
  } else {
    Toast.error(errorMessage(error));
  }
}

async function save(enable: boolean) {
  await persist(enable);
}

/** 保存当前设计草稿；okText 可覆盖成功提示（AI 站点应用 / 撤销时使用），失败时由 handleSaveError 提示。 */
async function persist(enable: boolean, okText?: string): Promise<boolean> {
  if (!spec.value || saving.value) return false;
  const metaError = validateDesignMeta(draft.name, draft.description);
  if (metaError) {
    Toast.error(metaError);
    return false;
  }
  saving.value = true;
  try {
    const next = JSON.parse(JSON.stringify(spec.value)) as NavSpec;
    let id = designId.value;
    if (!id) {
      let tries = 0;
      do {
        id = newDesignId();
        tries += 1;
      } while (next.settings.designs.some((d) => d.id === id) && tries < 20);
    }
    const theme = normalizeTheme(JSON.parse(JSON.stringify(draft.theme)) as Partial<NavTheme>);
    const entry: NavDesign = {
      id,
      name: draft.name.trim(),
      description: draft.description.trim(),
      theme,
      updatedAt: new Date().toISOString(),
    };
    const index = next.settings.designs.findIndex((d) => d.id === id);
    if (index >= 0) {
      next.settings.designs[index] = entry;
    } else {
      if (next.settings.designs.length >= MAX_DESIGNS) {
        Toast.error(`页面设计最多 ${MAX_DESIGNS} 个`);
        return false;
      }
      next.settings.designs.push(entry);
    }
    // 当前设计正在使用中时，保存要同步更新站点主题；点「保存并启用」也会写入主题与关联
    const wasActive = next.settings.activeDesignId === id;
    if (enable || wasActive) {
      next.settings.theme = normalizeTheme(JSON.parse(JSON.stringify(theme)) as Partial<NavTheme>);
      next.settings.activeDesignId = id;
    }
    const invalid = validateSpec(next);
    if (invalid) {
      Toast.error(invalid);
      return false;
    }
    const groupsBefore = JSON.stringify(spec.value.groups);
    const res = await saveState(next);
    spec.value = res.state;
    const saved = res.state.settings.designs.find((d) => d.id === id);
    if (saved) {
      initFromDesign(saved);
    } else {
      designId.value = id;
      snapshot.value = draftFingerprint.value;
      snapshotGroups.value = groupsKey.value;
    }
    Toast.success(okText ?? (enable ? "已保存并启用" : "已保存"));
    if (JSON.stringify(res.state.groups) !== groupsBefore) refreshPreview();
    if (typeof route.params.id !== "string" || route.params.id !== id) {
      await router.replace({ name: "NavDesignEdit", params: { id } });
    }
    return true;
  } catch (error) {
    handleSaveError(error);
    return false;
  } finally {
    saving.value = false;
  }
}

function backToList() {
  void router.push({ name: "NavAdmin", query: { tab: "designs" } });
}

/* ---------------- 快捷键与离开守卫 ---------------- */

function onKeydown(event: KeyboardEvent) {
  if (event.key === "Escape" && zoomOpen.value) {
    event.preventDefault();
    closeZoom();
    return;
  }
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === "s") {
    event.preventDefault();
    void save(false);
  }
}

function onBeforeUnload(event: BeforeUnloadEvent) {
  if (!dirty.value) return;
  event.preventDefault();
  event.returnValue = "";
}

let leaveConfirmed = false;
onBeforeRouteLeave((_to, _from, next) => {
  if (leaveConfirmed || !dirty.value) {
    next();
    return;
  }
  Dialog.warning({
    title: "放弃未保存的修改？",
    description: "离开后，本次对页面设计与站点内容的修改不会保存。",
    confirmType: "danger",
    confirmText: "放弃修改",
    cancelText: "继续编辑",
    onConfirm: () => {
      leaveConfirmed = true;
      next();
    },
    onCancel: () => {
      next(false);
    },
  });
});

/* ---------------- 实时预览（含设备尺寸缩放） ---------------- */

const frame = ref<HTMLIFrameElement | null>(null);
const stage = ref<HTMLElement | null>(null);
/** 预览 iframe 已加载完成（首屏与 /state 并行加载，state 到达后立即补推一次主题）。 */
const frameReady = ref(false);
const previewMode = ref<NavThemePreviewMode>("system");
const deviceId = ref<DeviceId>("desktop");
/** 切换设备时先淡出旧画面，再在透明状态换尺寸并淡入，避免尺寸/缩放不同步造成的留白。 */
const switchingDevice = ref(false);
/** 放大预览弹窗：右上角叉号或点击空白处关闭。 */
const zoomOpen = ref(false);
const zoomStage = ref<HTMLElement | null>(null);
const zoomFrame = ref<HTMLIFrameElement | null>(null);
const zoomW = ref(900);
const zoomH = ref(640);
const stageW = ref(900);
const stageH = ref(640);
let resizeObserver: ResizeObserver | null = null;
let debounce: number | undefined;
let deviceTimer: number | undefined;

const device = computed(() => DEVICES.find((d) => d.id === deviceId.value) ?? DEVICES[0]);
const stageScale = computed(() => {
  const pad = 24;
  const availW = Math.max(160, stageW.value - pad * 2);
  const availH = Math.max(160, stageH.value - pad * 2);
  return Math.min(1, availW / device.value.width, availH / device.value.height);
});
const frameWrapStyle = computed(() => ({
  width: `${Math.round(device.value.width * stageScale.value)}px`,
  height: `${Math.round(device.value.height * stageScale.value)}px`,
}));
const frameStyle = computed(() => ({
  width: `${device.value.width}px`,
  height: `${device.value.height}px`,
  transform: `scale(${stageScale.value})`,
}));

function measureStage() {
  if (!stage.value) return;
  stageW.value = stage.value.clientWidth;
  stageH.value = stage.value.clientHeight;
}

const zoomScale = computed(() => {
  const d = device.value;
  const availW = Math.max(160, zoomW.value);
  const availH = Math.max(160, zoomH.value);
  return Math.min(1.5, availW / d.width, availH / d.height);
});
const zoomWrapStyle = computed(() => ({
  width: Math.round(device.value.width * zoomScale.value) + "px",
  height: Math.round(device.value.height * zoomScale.value) + "px",
}));
const zoomFrameStyle = computed(() => ({
  width: device.value.width + "px",
  height: device.value.height + "px",
  transform: "scale(" + zoomScale.value + ")",
}));

function measureZoom() {
  if (!zoomStage.value) return;
  zoomW.value = zoomStage.value.clientWidth;
  zoomH.value = zoomStage.value.clientHeight;
}

function openZoom() {
  zoomOpen.value = true;
  void nextTick(() => {
    measureZoom();
    pushTheme();
  });
}

function closeZoom() {
  zoomOpen.value = false;
}

function setupStage() {
  resizeObserver?.disconnect();
  resizeObserver = null;
  measureStage();
  if (stage.value && typeof ResizeObserver !== "undefined") {
    resizeObserver = new ResizeObserver(measureStage);
    resizeObserver.observe(stage.value);
  }
}

function previewSettings() {
  const s = spec.value?.settings;
  if (!s) return null;
  return {
    title: s.title,
    footer: s.footer,
    logo: s.logo,
    showClock: s.showClock,
    showModes: s.siteContent?.enabled !== false,
    theme: JSON.parse(JSON.stringify(normalizeTheme(draft.theme))),
  };
}

function pushTheme() {
  const settings = previewSettings();
  if (!settings) return;
  for (const el of [frame.value, zoomFrame.value]) {
    const target = el?.contentWindow;
    if (!target) continue;
    target.postMessage(
      { type: "nav-theme", settings, previewMode: effectivePreviewMode.value },
      window.location.origin
    );
  }
}

function schedulePush() {
  window.clearTimeout(debounce);
  debounce = window.setTimeout(pushTheme, 120);
}

watch(themeKey, () => {
  schedulePush();
});

function onFrameLoad() {
  frameReady.value = true;
  // iframe load 事件在子页面脚本执行完之后触发，此时消息监听已注册，推送一次即可
  pushTheme();
}

// 首屏 /nav 与 /state 并行加载：state 晚于 iframe 到达时补推一次主题，避免覆盖掉先到的草稿
watch(
  () => !!spec.value,
  (ready) => {
    if (ready && frameReady.value) pushTheme();
  }
);

function refreshPreview() {
  // 用原地 reload 重新验证缓存（命中 ETag 时 304 不重下整页），而不是换 URL 强制整页重传
  for (const el of [frame.value, zoomFrame.value]) {
    const target = el?.contentWindow;
    if (!target) continue;
    try {
      target.location.reload();
    } catch {
      if (el) el.src = el.src;
    }
  }
}

function setPreviewMode(mode: NavThemePreviewMode) {
  previewMode.value = mode;
  pushTheme();
}

function selectDevice(id: DeviceId) {
  if (id === deviceId.value && !switchingDevice.value) return;
  window.clearTimeout(deviceTimer);
  switchingDevice.value = true;
  deviceTimer = window.setTimeout(() => {
    deviceId.value = id;
    void nextTick(() => {
      measureStage();
      switchingDevice.value = false;
    });
  }, 120);
}

function onResize() {
  measureStage();
  measureZoom();
}

onBeforeUnmount(() => {
  resizeObserver?.disconnect();
  window.clearTimeout(debounce);
  window.clearTimeout(deviceTimer);
  window.removeEventListener("keydown", onKeydown);
  window.removeEventListener("beforeunload", onBeforeUnload);
  window.removeEventListener("resize", onResize);
});
</script>

<template>
  <div class="nav-page nav-studio nav-studio-workbench" :data-section="section" :data-zoom="zoomOpen ? 'true' : 'false'">
    <!-- 顶部工具条：返回页面设计 / 设计名称 / 状态 / 保存 -->
    <header class="nav-studio-topbar">
      <button type="button" class="nav-studio-back" aria-label="返回页面设计" @click="backToList">
        <NavIcon name="arrowLeft" />
        <span>页面设计</span>
      </button>

      <div v-if="spec && !notFound" class="nav-studio-title">
        <input
          class="nav-input nav-studio-name"
          type="text"
          :value="draft.name"
          maxlength="40"
          placeholder="设计名称"
          aria-label="设计名称"
          @input="onNameInput"
        />
      </div>

      <div v-if="spec && !notFound" class="nav-studio-actions">
        <div class="nav-studio-tags">
          <span v-if="isActive" class="nav-tag nav-tag--def">使用中</span>
          <span v-if="isNew || dirty" class="nav-tag nav-tag--off">
            {{ isNew && !dirty ? "未保存" : "有未保存的修改" }}
          </span>
          <span v-else-if="!isActive" class="nav-tag nav-tag--muted">已保存</span>
        </div>
        <VButton size="sm" :loading="saving" :disabled="!canSave" @click="save(false)">
          <template #icon><NavIcon name="save" /></template>
          保存
        </VButton>
        <VButton size="sm" type="primary" :loading="saving" :disabled="!canEnable" @click="save(true)">
          <template #icon><NavIcon name="check" /></template>
          {{ isActive ? "使用中" : "保存并启用" }}
        </VButton>
      </div>
    </header>

    <div class="nav-studio-main">
      <VAlert
        v-if="loadError && !spec"
        type="error"
        title="读取导航配置失败"
        :description="loadError"
        :closable="false"
      >
        <template #actions>
          <VButton size="sm" @click="load">重试</VButton>
        </template>
      </VAlert>

      <VAlert
        v-else-if="notFound"
        type="warning"
        title="页面设计不存在"
        description="该设计可能已被删除，请返回页面设计查看最新页面设计。"
        :closable="false"
      >
        <template #actions>
          <VButton size="sm" @click="backToList">返回页面设计</VButton>
        </template>
      </VAlert>

      <!-- 预览区始终先挂载：打开工作室即并行请求 /nav，不等 /state 返回 -->
      <div v-else class="nav-studio-body" :class="{ 'is-pending': !spec }">
        <!-- 左侧：窄图标栏 + 当前分区编辑面板（配置到达前显示加载占位） -->
        <div v-if="!spec" class="nav-studio-loading">
          <VLoading />
          <span>正在加载配置…</span>
        </div>
        <aside v-else class="nav-studio-sidebar" aria-label="设计编辑">
          <nav class="nav-studio-menu" role="tablist" aria-label="编辑分区">
            <button
              v-for="s in SECTIONS"
              :key="s.id"
              type="button"
              role="tab"
              class="nav-studio-menuitem"
              :class="{ 'is-on': section === s.id }"
              :aria-selected="section === s.id"
              :title="s.label"
              @click="section = s.id"
            >
              <NavIcon :name="s.icon" />
              <span>{{ s.label }}</span>
            </button>
          </nav>

          <div class="nav-studio-panel">
            <div class="nav-studio-panelscroll" :class="{ 'nav-studio-panelscroll--ai': section === 'ai' }">
              <div v-if="section === 'ai'" class="nav-ai-studio">
                <div class="nav-ai-kindtabs" role="tablist" aria-label="AI 设计类型">
                  <div class="nav-ai-kindseg">
                    <button
                      v-for="t in AI_TARGETS"
                      :key="t.id"
                      type="button"
                      role="tab"
                      class="nav-ai-kindtab"
                      :class="{ 'is-on': aiTarget === t.id }"
                      :aria-selected="aiTarget === t.id"
                      :title="t.hint"
                      @click="aiTarget = t.id"
                    >
                      {{ t.label }}
                    </button>
                  </div>
                </div>
                <SiteAiPanel
                  v-if="aiTarget === 'site'"
                  :spec="spec"
                  save-tip="自动保存"
                  :saving="saving"
                  :can-undo="!!siteUndo"
                  @apply="onSiteAiApply"
                  @undo="undoAiApply"
                />
                <ThemeAiPanel
                  v-else
                  :theme="draft.theme"
                  save-tip="顶部「保存」"
                  @update:theme="applyThemeFromAi"
                />
              </div>

              <div v-else-if="section === 'layout'" class="nav-studio-card nav-studio-layout">
                <h3 class="nav-studio-h">布局</h3>
                <p class="nav-card-desc">控制圆角、卡片样式、密度、宽屏列数与页面最大宽度；修改立即反映到右侧预览，保存后写入页面设计。</p>
                <ThemeLayoutControls :theme="draft.theme" />
              </div>

              <div v-else-if="section === 'effect'" class="nav-studio-card nav-studio-effect">
                <h3 class="nav-studio-h">效果</h3>
                <p class="nav-card-desc">背景特效与交互样式；改动立即反映到右侧预览，保存后应用到前台导航页。</p>
                <ThemeEffectControls :theme="draft.theme" />
              </div>

              <div v-else-if="section === 'style'" class="nav-studio-card nav-studio-style">
                <h3 class="nav-studio-h">样式</h3>
                <p class="nav-card-desc">配色、背景与字体；所有修改立即反映到右侧预览。</p>
                <div class="nav-studio-group">
                  <h4 class="nav-studio-grouptitle">配色</h4>
                  <p class="nav-card-desc">浅色与深色模式各配一组颜色；主色用于按钮、链接、图标与选中态，背景为页面渐变的起始与结束色。</p>
                  <ThemeColorControls :theme="draft.theme" />
                </div>
                <div class="nav-studio-group">
                  <h4 class="nav-studio-grouptitle">背景与字体</h4>
                  <ThemeAppearanceControls :theme="draft.theme" />
                </div>
              </div>

              <div v-else-if="section === 'config'" class="nav-studio-card nav-studio-config">
                <h3 class="nav-studio-h">配置</h3>
                <p class="nav-card-desc">动画速度、效果强度、入场动效与模式开关；改动立即反映到右侧预览，开关切换后自动保存，其余改动保存后应用到前台导航页。</p>
                <div class="nav-studio-group">
                  <ThemeConfigControls :theme="draft.theme" />
                </div>
                <div class="nav-studio-group">
                  <h4 class="nav-studio-grouptitle">模式与开关</h4>
                  <ThemeSwitchControls :theme="draft.theme" @dirty="autoSave" />
                </div>
              </div>

            </div>
          </div>
        </aside>

        <!-- 右侧：实时预览（首屏即挂载，与 /state 并行加载） -->
        <section class="nav-studio-preview" aria-label="实时预览">
          <div class="nav-studio-previewbar">
            <div class="nav-theme-seg nav-theme-seg--sm" role="group" aria-label="预览设备">
              <button
                v-for="d in DEVICES"
                :key="d.id"
                type="button"
                class="nav-theme-segbtn nav-device-segbtn"
                :class="{ 'is-on': deviceId === d.id }"
                :aria-pressed="deviceId === d.id"
                @click="selectDevice(d.id)"
              >
                <NavIcon :name="d.icon" />
                <span>{{ d.label }}</span>
              </button>
            </div>
            <div class="nav-theme-seg nav-theme-seg--sm" role="group" aria-label="预览深浅模式">
              <button
                v-for="m in PREVIEW_MODES"
                :key="m.id"
                type="button"
                class="nav-theme-segbtn"
                :class="{ 'is-on': previewMode === m.id }"
                :aria-pressed="previewMode === m.id"
                @click="setPreviewMode(m.id as NavThemePreviewMode)"
              >
                {{ m.label }}
              </button>
            </div>
            <div class="nav-studio-previewtools">
              <span class="nav-studio-previewstatus"><i aria-hidden="true"></i>实时预览</span>
              <button type="button" class="nav-studio-iconbtn" title="刷新预览" aria-label="刷新预览" @click="refreshPreview">
                <NavIcon name="refresh" />
              </button>
              <button
                type="button"
                class="nav-studio-iconbtn nav-studio-iconbtn--wide"
                :class="{ 'is-on': zoomOpen }"
                title="弹窗放大预览（右上角 ×、Esc 或点击空白处关闭）"
                :aria-pressed="zoomOpen"
                @click="openZoom"
              >
                <NavIcon name="external" />
                <span>放大预览</span>
              </button>
            </div>
          </div>
          <div ref="stage" class="nav-device-stage" :class="`is-${deviceId}`">
            <div
              class="nav-device-frame"
              :class="[`is-${deviceId}`, { 'is-switching': switchingDevice }]"
              :style="frameWrapStyle"
            >
              <iframe
                ref="frame"
                class="nav-device-iframe"
                :style="frameStyle"
                :src="`${CONTEXT_PATH}/nav`"
                title="页面设计实时预览"
                @load="onFrameLoad"
              ></iframe>
            </div>
          </div>
        </section>
      </div>
    </div>

    <!-- 放大预览弹窗：右上角 × 或点击空白处关闭 -->
    <div v-if="zoomOpen" class="nav-zoom-mask" role="dialog" aria-modal="true" aria-label="放大预览" @click.self="closeZoom">
      <div class="nav-zoom-dialog">
        <div class="nav-zoom-head">
          <div class="nav-theme-seg nav-theme-seg--sm" role="group" aria-label="放大预览设备">
            <button
              v-for="d in DEVICES"
              :key="d.id"
              type="button"
              class="nav-theme-segbtn nav-device-segbtn"
              :class="{ 'is-on': deviceId === d.id }"
              :aria-pressed="deviceId === d.id"
              @click="selectDevice(d.id)"
            >
              <NavIcon :name="d.icon" />
              <span>{{ d.label }}</span>
            </button>
          </div>
          <div class="nav-theme-seg nav-theme-seg--sm" role="group" aria-label="放大预览深浅模式">
            <button
              v-for="m in PREVIEW_MODES"
              :key="m.id"
              type="button"
              class="nav-theme-segbtn"
              :class="{ 'is-on': previewMode === m.id }"
              :aria-pressed="previewMode === m.id"
              @click="setPreviewMode(m.id as NavThemePreviewMode)"
            >
              {{ m.label }}
            </button>
          </div>
          <button type="button" class="nav-zoom-close" title="关闭预览" aria-label="关闭预览" @click="closeZoom">
            <NavIcon name="close" />
          </button>
        </div>
        <div ref="zoomStage" class="nav-zoom-stage" @click.self="closeZoom">
          <div class="nav-zoom-frame" :class="`is-${deviceId}`" :style="zoomWrapStyle">
            <iframe
              ref="zoomFrame"
              class="nav-device-iframe"
              :style="zoomFrameStyle"
              :src="`${CONTEXT_PATH}/nav`"
              title="放大预览"
              @load="onFrameLoad"
            ></iframe>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
