<script setup lang="ts">
/**
 * 「AI 站点设计」面板（页面设计工作室 AI 分区 →「站点设计」）：
 * 与「AI 生成样式」共用 AI 设计工作台布局（非对话式）：2 列灵感卡 → 进度条 → 结果卡（需求回执 + 草稿板）；底部为生成选项与指令输入面板。
 * 提示词 → AI 返回「分类 + 站点」草稿 → 可勾选、编辑分类名称、调整应用方式后「应用到站点」，由父级写入站点草稿并立即自动保存与刷新预览
 * （无需再点顶部「保存」）；保存失败时改动保留在本地草稿，可再点顶部「保存」重试。生成中切到其它分区不会中断（状态在 stores/ai.ts）。
 */
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from "vue";
import { Dialog, Toast, VAlert, VButton, VLoading } from "@halo-dev/components";
import type { NavAiMode, NavGroup, NavSpec } from "@/types/nav";
import {
  AI_EXAMPLES,
  AI_FOUNDATION_STORE_URL,
  AI_GROUP_DEFAULT,
  AI_GROUP_MAX,
  AI_GROUP_MIN,
  AI_ITEMS_MAX,
  AI_ITEMS_MIN,
  AI_PROMPT_MAX,
  AI_PROMPT_MIN,
  aiState,
  cancelAiGeneration,
  clampAiCounts,
  clearAiDraft,
  clearAiNotice,
  loadAiModels,
  loadAiStatus,
  runAiGenerate,
  selectAiModel,
} from "@/stores/ai";
import { MAX_GROUP_NAME, applyDraft, runeLength } from "@/utils/nav";
import { CONTEXT_PATH } from "@/api/nav";
import AiModelSelect from "./AiModelSelect.vue";
import NavIcon from "./NavIcon.vue";
import NavTriCheckbox from "./NavTriCheckbox.vue";

const props = defineProps<{ spec: NavSpec; saveTip?: string; canUndo?: boolean; saving?: boolean }>();
const saveTipText = computed(() => props.saveTip || "自动保存");
const emit = defineEmits<{
  (e: "apply", groups: NavGroup[]): void;
  (e: "undo"): void;
}>();

onMounted(() => {
  void loadAiStatus();
  void loadAiModels();
});

/* ---------------- 可用性 ---------------- */

const status = computed(() => aiState.status);
const foundationOff = computed(
  () => !aiState.statusLoading && !!status.value && !status.value.foundationEnabled
);
const modelMissing = computed(
  () =>
    !aiState.statusLoading &&
    !!status.value &&
    status.value.foundationEnabled &&
    !status.value.modelReady
);
const statusBroken = computed(() => !aiState.statusLoading && !status.value && !!aiState.statusError);
/** 未安装/未启用 AI Foundation 时禁用输入与生成；模型未配置时仅警告但仍允许尝试。 */
const inputDisabled = computed(() => aiState.generating || foundationOff.value || statusBroken.value);
const providerText = computed(() => {
  if (aiState.statusLoading && !status.value) return "检测 AI 服务中…";
  if (modelMissing.value) return "未配置默认模型";
  if (foundationOff.value || statusBroken.value) return "AI Foundation 未就绪";
  if (status.value?.available) return "由 AI Foundation 提供";
  return "";
});

function openFoundationStore() {
  window.open(AI_FOUNDATION_STORE_URL, "_blank", "noopener");
}

function openFoundationSettings() {
  window.open(`${CONTEXT_PATH}/console/settings?tab=plugin:ai-foundation`, "_blank", "noopener");
}

function refreshStatus() {
  aiState.status = null;
  void loadAiStatus(true);
  void loadAiModels(true);
}

function onModelChange(name: string) {
  selectAiModel(name);
}

/* ---------------- 提示词与生成选项 ---------------- */

const promptLength = computed(() => runeLength(aiState.prompt.trim()));
const promptOver = computed(() => promptLength.value > AI_PROMPT_MAX);
const canGenerate = computed(
  () =>
    !aiState.generating &&
    !foundationOff.value &&
    !statusBroken.value &&
    !promptOver.value &&
    promptLength.value >= AI_PROMPT_MIN
);
/** 无草稿且不在生成中时显示欢迎态（灵感示例）；错误/取消提示仍显示在下方。 */
const showWelcome = computed(() => !aiState.draft.length && !aiState.generating);
/** 对话中展示的用户描述：生成中取当前输入，完成后取上一轮成功的描述。 */
const aiUserPrompt = computed(() =>
  aiState.generating ? aiState.prompt.trim() : aiState.lastPrompt
);

function onPromptInput(event: Event) {
  aiState.prompt = (event.target as HTMLTextAreaElement).value;
  clearAiNotice();
}

function useExample(prompt: string) {
  if (inputDisabled.value) return;
  aiState.prompt = prompt;
  clearAiNotice();
}

function onPromptKeydown(event: KeyboardEvent) {
  if (event.key !== "Enter" || event.shiftKey || event.isComposing) return;
  event.preventDefault();
  void generate();
}

function onGroupCountInput(event: Event) {
  const input = event.target as HTMLInputElement;
  const raw = Number.parseInt(input.value, 10);
  aiState.groupCount = Number.isFinite(raw) ? raw : AI_GROUP_DEFAULT;
  clampAiCounts();
  input.value = String(aiState.groupCount);
}

function onItemsInput(event: Event) {
  const input = event.target as HTMLInputElement;
  const raw = Number.parseInt(input.value, 10);
  aiState.itemsPerGroup = Number.isFinite(raw) ? raw : 8;
  clampAiCounts();
  input.value = String(aiState.itemsPerGroup);
}

/* ---------------- 生成 ---------------- */

const aiElapsed = ref(0);
let elapsedTimer: ReturnType<typeof setInterval> | undefined;
function stopElapsed() {
  if (elapsedTimer) {
    clearInterval(elapsedTimer);
    elapsedTimer = undefined;
  }
}
watch(
  () => aiState.generating,
  (on) => {
    stopElapsed();
    if (on) {
      aiElapsed.value = 0;
      elapsedTimer = setInterval(() => {
        aiElapsed.value += 1;
      }, 1000);
    }
  }
);
onBeforeUnmount(stopElapsed);

async function generate() {
  if (!canGenerate.value) return;
  const ok = await runAiGenerate();
  if (ok) {
    Toast.success(`已生成 ${aiState.draft.length} 个分类，请勾选后应用到站点`);
  } else if (!aiState.error && !aiState.cancelledNotice) {
    Toast.error("未生成可用的导航数据，请调整描述后重试");
  }
}

function cancel() {
  cancelAiGeneration();
}

/* 滚动区：生成中滚到底部看进度；拿到新草稿后回到顶部，先展示需求回执与草稿摘要。 */
const logEl = ref<HTMLElement | null>(null);
watch(
  () => aiState.generating,
  async (on) => {
    if (!on) return;
    await nextTick();
    const el = logEl.value;
    if (el) el.scrollTop = el.scrollHeight;
  }
);
watch(
  () => aiState.draft,
  async (draft) => {
    await nextTick();
    const el = logEl.value;
    if (!el) return;
    el.scrollTop = draft.length && !aiState.generating ? 0 : el.scrollHeight;
  }
);
watch([() => aiState.error, () => aiState.cancelledNotice], async () => {
  await nextTick();
  const el = logEl.value;
  if (el) el.scrollTop = el.scrollHeight;
});

/* ---------------- 分类名称编辑 ---------------- */

/** 每轮草稿生成时的分类名快照：清空输入时失焦回退到原名，避免空名被 applyDraft 丢弃。 */
const nameBackup = new Map<string, string>();

watch(
  () => aiState.draft,
  (draft) => {
    for (const g of draft) {
      const n = String(g.name ?? "").trim().slice(0, MAX_GROUP_NAME);
      if (n) nameBackup.set(g.id, n);
      else if (nameBackup.has(g.id)) g.name = nameBackup.get(g.id)!;
    }
  },
  { immediate: true }
);

function onGroupNameInput(group: (typeof aiState.draft)[number], event: Event) {
  const value = (event.target as HTMLInputElement).value;
  group.name = value;
  const trimmed = value.trim();
  if (trimmed) nameBackup.set(group.id, trimmed.slice(0, MAX_GROUP_NAME));
}

function onGroupNameBlur(group: (typeof aiState.draft)[number]) {
  const trimmed = group.name.trim();
  if (trimmed) {
    group.name = trimmed.slice(0, MAX_GROUP_NAME);
    nameBackup.set(group.id, group.name);
  } else {
    group.name = nameBackup.get(group.id) || "未命名分类";
  }
}

function onGroupNameKeydown(event: KeyboardEvent) {
  if (event.key !== "Enter" || event.isComposing) return;
  event.preventDefault();
  (event.target as HTMLInputElement).blur();
}

/* ---------------- 草稿勾选、删除与清空 ---------------- */

const totalItems = computed(() => aiState.draft.reduce((sum, g) => sum + g.items.length, 0));
const selectedItems = computed(() =>
  aiState.draft.reduce((sum, g) => sum + g.items.filter((it) => it.selected).length, 0)
);
const allSelected = computed(() => totalItems.value > 0 && selectedItems.value === totalItems.value);
const someSelected = computed(() => selectedItems.value > 0 && selectedItems.value < totalItems.value);

function groupChecked(group: (typeof aiState.draft)[number]): boolean {
  return group.items.length > 0 && group.items.every((it) => it.selected);
}

function groupIndeterminate(group: (typeof aiState.draft)[number]): boolean {
  const n = group.items.filter((it) => it.selected).length;
  return n > 0 && n < group.items.length;
}

function toggleGroup(group: (typeof aiState.draft)[number], checked: boolean) {
  group.items.forEach((it) => {
    it.selected = checked;
  });
}

function toggleAll(checked: boolean) {
  aiState.draft.forEach((g) => g.items.forEach((it) => (it.selected = checked)));
}

function removeDraftItem(group: (typeof aiState.draft)[number], index: number) {
  group.items.splice(index, 1);
  if (group.items.length === 0) {
    const gi = aiState.draft.indexOf(group);
    if (gi >= 0) aiState.draft.splice(gi, 1);
  }
}

function removeDraftGroup(group: (typeof aiState.draft)[number]) {
  const gi = aiState.draft.indexOf(group);
  if (gi >= 0) aiState.draft.splice(gi, 1);
}

function clearDraft() {
  Dialog.warning({
    title: "清空草稿",
    description: "确定清空当前 AI 草稿？提示词与选项会保留。",
    confirmText: "清空",
    cancelText: "取消",
    onConfirm: () => {
      clearAiDraft();
      Toast.success("已清空草稿");
    },
  });
}

/* ---------------- 应用到站点 ---------------- */

const MODES: Array<{ value: NavAiMode; label: string; hint: string }> = [
  { value: "append", label: "追加", hint: "草稿分类作为新分类追加到现有导航；同名分类自动改名为「原名 2」" },
  { value: "merge", label: "合并", hint: "与现有同名分类合并，URL 相同的站点会跳过" },
  { value: "replace", label: "替换", hint: "用草稿分类整体替换现有全部分类，应用前会二次确认" },
];
const currentModeHint = computed(() => MODES.find((m) => m.value === aiState.mode)?.hint ?? "");

function apply() {
  if (aiState.generating || aiState.draft.length === 0) return;
  if (selectedItems.value === 0) {
    Toast.error("请先勾选要应用的站点");
    return;
  }
  // 草稿中存在非法 URL 或未勾选的项由 applyDraft 自动跳过，避免把坏数据写入站点草稿
  const runApply = () => {
    const result = applyDraft(props.spec.groups, aiState.draft, aiState.mode);
    if (!result.groups.length && aiState.mode === "replace") {
      Toast.error("没有可应用的站点，请先勾选站点");
      return;
    }
    emit("apply", result.groups);
    const parts: string[] = [];
    if (result.summary.addedGroups) parts.push(`新增 ${result.summary.addedGroups} 个分类`);
    if (result.summary.mergedGroups) parts.push(`合并 ${result.summary.mergedGroups} 个同名分类`);
    if (result.summary.addedItems) parts.push(`写入 ${result.summary.addedItems} 个站点`);
    if (result.summary.skippedDuplicates) parts.push(`跳过重复站点 ${result.summary.skippedDuplicates} 个`);
    if (result.summary.renamedGroups.length) {
      parts.push(`同名分类已改名为「${result.summary.renamedGroups.join("、")}」`);
    }
    Toast.success(`已应用到站点（${parts.join("，") || "无变化"}），正在${saveTipText.value}并刷新预览`);
  };

  if (aiState.mode === "replace") {
    const oldGroups = props.spec.groups.length;
    const oldItems = props.spec.groups.reduce((sum, g) => sum + g.items.length, 0);
    const newGroups = aiState.draft.filter((g) => g.items.some((it) => it.selected)).length;
    const newItems = selectedItems.value;
    Dialog.warning({
      title: "替换全部分类",
      description: `将用草稿中已勾选的 ${newGroups} 个分类 / ${newItems} 个站点替换现有的 ${oldGroups} 个分类 / ${oldItems} 个站点。应用后会立即${saveTipText.value}并刷新预览，可撤销。`,
      confirmType: "danger",
      confirmText: "替换",
      cancelText: "取消",
      onConfirm: runApply,
    });
    return;
  }
  runApply();
}

function undoApply() {
  if (aiState.generating || !props.canUndo) return;
  emit("undo");
}

/* ---------------- 展示辅助 ---------------- */

const WARNING_TEXT: Record<string, string> = {
  "structured-output-prompt-guidance": "当前模型对结构化输出的原生支持有限，结果已通过本地结构校验与清洗",
  "structured-output-strict-fallback": "当前模型不支持严格模式，已降级为普通结构化输出并通过本地校验",
};

function warningText(code: string): string {
  return WARNING_TEXT[code] ?? code;
}

const droppedOpen = computed(
  () => (aiState.result?.dropped?.length ?? 0) > 0 && aiState.result!.dropped.length <= 20
);
const usageText = computed(() => {
  const u = aiState.result?.usage;
  if (!u || (u.inputTokens === 0 && u.outputTokens === 0)) return "";
  return `本次用量：输入 ${u.inputTokens} / 输出 ${u.outputTokens} tokens`;
});
</script>

<template>
  <div class="nav-theme-ai nav-site-ai">
    <header class="nav-theme-ai-head">
      <div class="nav-theme-ai-title">
        <span class="nav-ai-brandicon" aria-hidden="true"><NavIcon name="sparkles" /></span>
        <span class="nav-theme-ai-titletext">AI 站点设计</span>
      </div>
      <div class="nav-ai-headright">
        <span v-if="providerText" class="nav-ai-provider">{{ providerText }}</span>
        <button type="button" class="nav-ai-refresh" title="重新检测 AI 可用性" @click="refreshStatus">
          <NavIcon name="refresh" />
          <span>检测</span>
        </button>
      </div>
    </header>

    <div class="nav-theme-ai-body">
      <div class="nav-theme-ai-stage">
        <div v-if="aiState.statusLoading && !status" class="nav-theme-ai-center">
          <VLoading />
        </div>

        <div v-else-if="foundationOff || statusBroken" class="nav-theme-ai-center nav-ai-setup">
          <span class="nav-ai-brandicon nav-ai-brandicon--lg" aria-hidden="true"><NavIcon name="sparkles" /></span>
          <h3 class="nav-ai-setup-title">
            {{ foundationOff ? "AI 站点设计暂不可用" : "无法检测 AI 状态" }}
          </h3>
          <p class="nav-ai-setup-desc">
            {{
              foundationOff
                ? status?.reason || "未安装或未启用 AI Foundation，请先在应用市场安装并启用「AI Foundation」"
                : aiState.statusError || "请求失败，请稍后重试"
            }}
          </p>
          <div class="nav-ai-empty-acts">
            <VButton v-if="foundationOff" size="sm" type="primary" @click="openFoundationStore">
              <template #icon><NavIcon name="external" /></template>
              去应用市场安装 AI Foundation
            </VButton>
            <VButton size="sm" @click="refreshStatus">
              <template #icon><NavIcon name="refresh" /></template>
              重新检测
            </VButton>
          </div>
        </div>

        <template v-else>
          <div ref="logEl" class="nav-theme-ai-log">
            <VAlert
              v-if="modelMissing"
              type="warning"
              title="AI Foundation 尚未配置默认语言模型"
              :description="status?.reason || '前往 AI Foundation 设置配置默认语言模型后再生成，否则会提示未配置。'"
              :closable="false"
              class="nav-ai-alert"
            >
              <template #actions>
                <VButton size="sm" @click="openFoundationSettings">去 AI Foundation 配置</VButton>
              </template>
            </VAlert>

            <template v-if="aiState.draft.length || aiState.generating">
              <div v-if="aiState.generating" class="nav-ai-working" role="status">
                <div class="nav-ai-workingtop">
                  <span class="nav-ai-workingtitle">
                    <i class="nav-ai-pulse" aria-hidden="true"></i>
                    AI 正在整理分类与站点
                  </span>
                  <span class="nav-ai-elapsed">{{ aiElapsed }}s</span>
                </div>
                <div class="nav-ai-progress" role="progressbar" aria-label="生成进度"><i></i></div>
                <p class="nav-ai-workingsub">正在按描述生成「分类 + 站点」草稿，请稍候…</p>
              </div>

              <section v-else class="nav-theme-ai-result nav-site-ai-result" aria-label="AI 生成结果">
                <div v-if="aiUserPrompt" class="nav-ai-recap">
                  <span class="nav-ai-recaplabel">你的需求</span>
                  <p class="nav-ai-recaptext">{{ aiUserPrompt }}</p>
                </div>
                <div class="nav-ai-resulthead">
                  <span class="nav-ai-resulticon" aria-hidden="true"><NavIcon name="check" /></span>
                  <span class="nav-ai-resulttitle">{{ aiState.draft.length }} 个分类 · {{ totalItems }} 个站点</span>
                  <span v-if="aiState.result" class="nav-ai-meta">
                    丢弃 {{ aiState.result.stats.dropped }} · 去重 {{ aiState.result.stats.duplicates }}
                  </span>
                  <span
                    v-if="aiState.result?.finishReason && aiState.result.finishReason !== 'STOP'"
                    class="nav-ai-meta"
                  >
                    结束原因：{{ aiState.result.finishReason }}
                  </span>
                </div>

                <VAlert
                  v-if="aiState.result?.warnings?.length"
                  type="warning"
                  title="生成提示"
                  :closable="false"
                  class="nav-ai-alert"
                >
                  <ul class="nav-ai-warn-list">
                    <li v-for="(w, i) in aiState.result.warnings" :key="i">{{ warningText(w) }}</li>
                  </ul>
                </VAlert>

                <div class="nav-site-ai-board">
                  <div class="nav-site-ai-boardhead">
                    <label class="nav-check nav-site-ai-all">
                      <NavTriCheckbox
                        :model-value="allSelected"
                        :indeterminate="someSelected"
                        :disabled="aiState.generating"
                        aria-label="全选草稿站点"
                        @update:model-value="toggleAll"
                      />
                      <span>全选</span>
                      <span class="nav-ai-meta">{{ selectedItems }} / {{ totalItems }}</span>
                    </label>
                    <VButton
                      size="sm"
                      type="primary"
                      :loading="!!props.saving"
                      :disabled="aiState.generating || selectedItems === 0 || !!props.saving"
                      @click="apply"
                    >
                      <template #icon><NavIcon name="check" /></template>
                      {{ props.saving ? "保存中…" : "应用到站点" }}
                    </VButton>
                  </div>

                  <div class="nav-site-ai-modes" role="radiogroup" aria-label="应用方式">
                    <button
                      v-for="m in MODES"
                      :key="m.value"
                      type="button"
                      role="radio"
                      class="nav-site-ai-mode"
                      :class="{ 'is-on': aiState.mode === m.value }"
                      :aria-checked="aiState.mode === m.value"
                      :title="m.hint"
                      :disabled="aiState.generating"
                      @click="aiState.mode = m.value"
                    >
                      {{ m.label }}
                    </button>
                  </div>
                  <p class="nav-site-ai-modehint">{{ currentModeHint }}</p>

                  <div class="nav-site-ai-groups">
                    <section v-for="g in aiState.draft" :key="g.id" class="nav-site-ai-group">
                      <div class="nav-site-ai-grouphead">
                        <NavTriCheckbox
                          :model-value="groupChecked(g)"
                          :indeterminate="groupIndeterminate(g)"
                          :disabled="aiState.generating"
                          :aria-label="`选择分类「${g.name}」`"
                          @update:model-value="(v) => toggleGroup(g, v)"
                        />
                        <input
                          class="nav-site-ai-groupname"
                          type="text"
                          :value="g.name"
                          :maxlength="MAX_GROUP_NAME"
                          :disabled="aiState.generating"
                          placeholder="分类名称"
                          aria-label="分类名称"
                          :title="`点击修改分类名称（最多 ${MAX_GROUP_NAME} 字）`"
                          @input="onGroupNameInput(g, $event)"
                          @blur="onGroupNameBlur(g)"
                          @keydown="onGroupNameKeydown"
                        />
                        <span class="nav-ai-meta">
                          {{ g.items.filter((it) => it.selected).length }}/{{ g.items.length }}
                        </span>
                        <button
                          type="button"
                          class="nav-iconbtn is-danger"
                          title="删除整个分类"
                          aria-label="删除整个分类"
                          :disabled="aiState.generating"
                          @click="removeDraftGroup(g)"
                        >
                          <NavIcon name="trash" />
                        </button>
                      </div>
                      <ul class="nav-site-ai-items">
                        <li v-for="(it, i) in g.items" :key="it.id" class="nav-site-ai-item">
                          <NavTriCheckbox
                            :model-value="it.selected"
                            :disabled="aiState.generating"
                            :aria-label="`选择站点「${it.name}」`"
                            @update:model-value="(v) => (it.selected = v)"
                          />
                          <span class="nav-site-ai-itemtext">
                            <span class="nav-site-ai-itemname" :class="{ 'is-off': !it.selected }">
                              {{ it.name }}
                            </span>
                            <span class="nav-site-ai-itemurl" :title="it.url">{{ it.url }}</span>
                          </span>
                          <button
                            type="button"
                            class="nav-iconbtn is-danger"
                            title="从草稿中删除该站点"
                            aria-label="从草稿中删除该站点"
                            :disabled="aiState.generating"
                            @click="removeDraftItem(g, i)"
                          >
                            <NavIcon name="close" />
                          </button>
                        </li>
                      </ul>
                    </section>
                  </div>
                </div>

                <details v-if="aiState.result?.dropped?.length" class="nav-site-ai-dropped" :open="droppedOpen">
                  <summary class="nav-site-ai-droppedsum">
                    已被丢弃的站点（{{ aiState.result.dropped.length }}）—— 链接不合法或缺少名称，不会写入导航
                  </summary>
                  <ul class="nav-site-ai-droppedlist">
                    <li v-for="(d, i) in aiState.result.dropped" :key="i">
                      <span class="nav-site-ai-droppedname">{{ d.name || "（无名称）" }}</span>
                      <span class="nav-site-ai-droppedurl">{{ d.url }}</span>
                      <span class="nav-tag nav-tag--off">{{ d.reason }}</span>
                    </li>
                  </ul>
                </details>

                <p v-if="usageText" class="nav-hint nav-theme-ai-usage">{{ usageText }}</p>

                <div class="nav-site-ai-actions">
                  <button
                    type="button"
                    class="nav-ai-linkbtn"
                    :disabled="aiState.generating"
                    @click="clearDraft"
                  >
                    <NavIcon name="trash" />
                    <span>清空草稿</span>
                  </button>
                  <button
                    v-if="canUndo"
                    type="button"
                    class="nav-ai-linkbtn"
                    :disabled="aiState.generating || !!props.saving"
                    @click="undoApply"
                  >
                    <NavIcon name="refresh" />
                    <span>撤销上次应用到站点</span>
                  </button>
                </div>
              </section>
            </template>

            <div v-else-if="showWelcome" class="nav-ai-welcome">
              <div class="nav-ai-welcometop">
                <h2 class="nav-ai-welcome-title">点题成集</h2>
                <p class="nav-ai-welcome-desc">
                  主题落笔，分类有章、站点有序。
                </p>
              </div>
              <div class="nav-ai-examplehead">
                <span class="nav-ai-eyebrow">灵感库</span>
              </div>
              <div class="nav-ai-examples" role="group" aria-label="站点灵感">
                <button
                  v-for="ex in AI_EXAMPLES"
                  :key="ex.label"
                  type="button"
                  class="nav-chip nav-ai-idea"
                  :class="{ 'is-on': aiState.prompt === ex.prompt }"
                  :disabled="inputDisabled"
                  :title="ex.prompt"
                  @click="useExample(ex.prompt)"
                >
                  <span class="nav-chip-ic" aria-hidden="true"><NavIcon name="sparkles" /></span>
                  <span class="nav-ai-ideatext">
                    <span class="nav-ai-ideatitle">{{ ex.label }}</span>
                    <span class="nav-ai-ideadesc">{{ ex.desc }}</span>
                  </span>
                </button>
              </div>
            </div>

            <VAlert
              v-if="aiState.error"
              type="error"
              title="生成失败"
              :description="aiState.error"
              :closable="false"
              class="nav-ai-alert nav-theme-ai-feedback"
            />
            <VAlert
              v-else-if="aiState.cancelledNotice"
              type="info"
              title="已取消生成"
              description="已中止本次请求，之前的草稿（如有）保持不变。"
              :closable="false"
              class="nav-ai-alert nav-theme-ai-feedback"
            />
          </div>

          <div class="nav-theme-ai-compose">
            <div class="nav-site-ai-opts">
              <label class="nav-site-ai-opt">
                <span>分类数量</span>
                <input
                  type="number"
                  :min="AI_GROUP_MIN"
                  :max="AI_GROUP_MAX"
                  :value="aiState.groupCount"
                  :disabled="inputDisabled"
                  aria-label="分类数量"
                  @change="onGroupCountInput"
                />
              </label>
              <label class="nav-site-ai-opt">
                <span>每分类站点</span>
                <input
                  type="number"
                  :min="AI_ITEMS_MIN"
                  :max="AI_ITEMS_MAX"
                  :value="aiState.itemsPerGroup"
                  :disabled="inputDisabled"
                  aria-label="每分类站点数"
                  @change="onItemsInput"
                />
              </label>
              <div class="nav-site-ai-model">
                <AiModelSelect
                  :models="aiState.models"
                  :default-model="aiState.defaultModel"
                  :model-value="aiState.selectedModel"
                  :disabled="aiState.generating"
                  :choosable="status?.canChooseModel !== false"
                  @update:model-value="onModelChange"
                />
              </div>
            </div>
            <div class="nav-ai-composer" :class="{ 'is-invalid': promptOver }">
              <div class="nav-ai-composerhead">
                <span class="nav-ai-composerlabel">描述你想要的站点</span>
                <span class="nav-ai-count" :class="{ 'is-over': promptOver }">
                  {{ promptLength }} / {{ AI_PROMPT_MAX }}
                </span>
              </div>
              <textarea
                class="nav-ai-composerinput"
                :value="aiState.prompt"
                :disabled="inputDisabled"
                :maxlength="AI_PROMPT_MAX"
                rows="3"
                placeholder="例如：整理一批常用的 AI 工具网站，覆盖对话助手、AI 绘画、AI 编程与办公提效，每个分类 8 个左右…"
                aria-label="站点需求描述"
                @input="onPromptInput"
                @keydown="onPromptKeydown"
              ></textarea>
              <div class="nav-ai-composerbar">
                <span class="nav-ai-composerhint">AI 只生成草稿；点「应用到站点」后自动保存并刷新预览</span>
                <div class="nav-ai-actions">
                  <button
                    v-if="aiState.generating"
                    type="button"
                    class="nav-ai-send is-stop"
                    title="停止生成"
                    aria-label="停止生成"
                    @click="cancel"
                  >
                    <span class="nav-ai-stopicon" aria-hidden="true"></span>
                    <span>停止</span>
                  </button>
                  <button
                    v-else
                    type="button"
                    class="nav-ai-send"
                    :disabled="!canGenerate"
                    :title="aiState.draft.length ? '重新生成（Enter）' : '生成草稿（Enter）'"
                    :aria-label="aiState.draft.length ? '重新生成' : '生成草稿'"
                    @click="generate"
                  >
                    <NavIcon name="sparkles" />
                    <span>{{ aiState.draft.length ? "重新生成" : "生成草稿" }}</span>
                  </button>
                </div>
              </div>
            </div>
            <p class="nav-ai-hint">
              <template v-if="aiState.generating">
                正在通过 AI Foundation 生成，约需 5~60 秒；切到其它分区不会中断。
              </template>
              <template v-else>
                Enter 发送 · Shift + Enter 换行 · 分类数与站点数为参考值，以模型输出为准。
              </template>
            </p>
          </div>
        </template>
      </div>
    </div>
  </div>
</template>
