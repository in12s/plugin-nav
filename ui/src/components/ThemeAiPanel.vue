<script setup lang="ts">
/**
 * 「AI 生成样式」面板（AI 设计工作台，非对话式布局）：
 * 欢迎态：陈述式标题 + 一句精简说明 + 「灵感库」标签（位于示例上方）+ 2 列灵感卡；
 * 生成中为进度条 → 结果卡（需求回执 + 改动清单）；底部为带标题与文字动作按钮的指令输入面板。
 * 刻意不采用聊天气泡 / AI 助手头像 / 圆形发送按钮，保持指令 → 方案 → 应用的交互形态。
 * 提示词 → AI 返回需要改动的样式字段 → 服务端白名单合并清洗 → 应用到当前草稿并刷新预览。
 */
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from "vue";
import { Toast, VAlert, VButton, VLoading } from "@halo-dev/components";
import type { NavTheme } from "@/types/nav";
import { normalizeTheme } from "@/utils/theme";
import {
  AI_FOUNDATION_STORE_URL,
  AI_THEME_EXAMPLES,
  AI_THEME_PROMPT_MAX,
  AI_THEME_PROMPT_MIN,
  cancelThemeAi,
  clearThemeAiNotice,
  loadThemeAiModels,
  loadThemeAiStatus,
  markThemeAiApplied,
  runThemeAi,
  selectThemeAiModel,
  themeAiState,
  undoThemeAi,
} from "@/stores/themeAi";
import { CONTEXT_PATH } from "@/api/nav";
import { runeLength } from "@/utils/nav";
import AiModelSelect from "./AiModelSelect.vue";
import NavIcon from "./NavIcon.vue";

const props = defineProps<{ theme: NavTheme; saveTip?: string }>();
const saveTipText = computed(() => props.saveTip || "底部「保存」");
const emit = defineEmits<{
  (e: "update:theme", theme: NavTheme): void;
}>();

onMounted(() => {
  void loadThemeAiStatus();
  void loadThemeAiModels();
  syncPendingResult();
});

const aiStatus = computed(() => themeAiState.status);
const aiFoundationOff = computed(
  () => !themeAiState.statusLoading && !!aiStatus.value && !aiStatus.value.foundationEnabled
);
const aiModelMissing = computed(
  () =>
    !themeAiState.statusLoading &&
    !!aiStatus.value &&
    aiStatus.value.foundationEnabled &&
    !aiStatus.value.modelReady
);
const aiStatusBroken = computed(
  () => !themeAiState.statusLoading && !aiStatus.value && !!themeAiState.statusError
);
/** 未安装/未启用 AI Foundation 时禁用输入与生成；模型未配置时仅警告但仍允许尝试。 */
const aiInputDisabled = computed(
  () => themeAiState.generating || aiFoundationOff.value || aiStatusBroken.value
);
const aiPromptLength = computed(() => runeLength(themeAiState.prompt.trim()));
const aiPromptOver = computed(() => aiPromptLength.value > AI_THEME_PROMPT_MAX);
const aiCanGenerate = computed(
  () =>
    !themeAiState.generating &&
    !aiFoundationOff.value &&
    !aiStatusBroken.value &&
    !aiPromptOver.value &&
    aiPromptLength.value >= AI_THEME_PROMPT_MIN
);
/** 最新结果是否尚未应用到当前主题。 */
const aiPending = computed(() => themeAiState.revision > themeAiState.appliedRevision);
const aiUsageText = computed(() => {
  const u = themeAiState.result?.usage;
  if (!u || (u.inputTokens === 0 && u.outputTokens === 0)) return "";
  return `本次用量：输入 ${u.inputTokens} / 输出 ${u.outputTokens} tokens`;
});
const aiProviderText = computed(() => {
  if (themeAiState.statusLoading && !aiStatus.value) return "检测 AI 服务中…";
  if (aiModelMissing.value) return "未配置默认模型";
  if (aiFoundationOff.value || aiStatusBroken.value) return "AI Foundation 未就绪";
  if (aiStatus.value?.available) return "由 AI Foundation 提供";
  return "";
});
/** 无生成结果且不在生成中时显示欢迎态（灵感示例）；错误/取消提示仍显示在下方。 */
const aiShowWelcome = computed(() => !themeAiState.result && !themeAiState.generating);
/** 对话中展示的用户描述：生成中取当前输入，完成后取上一轮成功的描述。 */
const aiUserPrompt = computed(() =>
  themeAiState.generating ? themeAiState.prompt.trim() : themeAiState.lastPrompt
);

/* 生成计时（秒）：进度卡右侧显示已用时。 */
const aiElapsed = ref(0);
let elapsedTimer: ReturnType<typeof setInterval> | undefined;
function stopElapsed() {
  if (elapsedTimer) {
    clearInterval(elapsedTimer);
    elapsedTimer = undefined;
  }
}
watch(
  () => themeAiState.generating,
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

/* 对话区滚动：生成中滚到底部看进度；拿到结果后回到顶部，先展示本次描述与「AI 说明」。 */
const logEl = ref<HTMLElement | null>(null);
watch(
  () => themeAiState.generating,
  async (on) => {
    if (!on) return;
    await nextTick();
    const el = logEl.value;
    if (el) el.scrollTop = el.scrollHeight;
  }
);
watch(
  () => themeAiState.result,
  async (res) => {
    await nextTick();
    const el = logEl.value;
    if (!el) return;
    el.scrollTop = res ? 0 : el.scrollHeight;
  }
);
watch([() => themeAiState.error, () => themeAiState.cancelledNotice], async () => {
  await nextTick();
  const el = logEl.value;
  if (el) el.scrollTop = el.scrollHeight;
});

/** 把 AI 新结果应用到当前主题（通过 update:theme 通知父级替换引用并标脏）。 */
function syncPendingResult() {
  if (!aiPending.value) return;
  const result = themeAiState.result;
  if (!result) return;
  const next = normalizeTheme(JSON.parse(JSON.stringify(result.theme)) as Partial<NavTheme>);
  // 访客覆盖开关属于站点策略，AI 结果不包含该字段，这里保留当前值
  next.allowVisitorOverride = props.theme.allowVisitorOverride;
  emit("update:theme", next);
  markThemeAiApplied();
}

function openFoundationStore() {
  window.open(AI_FOUNDATION_STORE_URL, "_blank", "noopener");
}

function openFoundationSettings() {
  window.open(`${CONTEXT_PATH}/console/settings?tab=plugin:ai-foundation`, "_blank", "noopener");
}

function refreshAiStatus() {
  themeAiState.status = null;
  void loadThemeAiStatus(true);
  void loadThemeAiModels(true);
}

function onModelChange(name: string) {
  selectThemeAiModel(name);
}

function onAiPromptInput(event: Event) {
  themeAiState.prompt = (event.target as HTMLTextAreaElement).value;
  clearThemeAiNotice();
}

function useAiExample(prompt: string) {
  if (aiInputDisabled.value) return;
  themeAiState.prompt = prompt;
  clearThemeAiNotice();
}

function onAiPromptKeydown(event: KeyboardEvent) {
  if (event.key !== "Enter" || event.shiftKey || event.isComposing) return;
  event.preventDefault();
  void generateTheme();
}

async function generateTheme() {
  if (!aiCanGenerate.value) return;
  const ok = await runThemeAi(props.theme);
  if (ok) {
    syncPendingResult();
    Toast.success(`已应用 AI 调整的样式（${themeAiState.result?.changes.length ?? 0} 项），右侧预览已更新`);
  } else if (!themeAiState.error && !themeAiState.cancelledNotice) {
    Toast.error("未得到可用的主题样式，请调整描述后重试");
  }
}

function cancelThemeGeneration() {
  cancelThemeAi();
}

function applyAiResult() {
  if (!themeAiState.result || themeAiState.generating) return;
  syncPendingResult();
  Toast.success(`已应用到当前草稿，请点击${saveTipText.value}生效`);
}

function undoAiApply() {
  if (!themeAiState.undo || themeAiState.generating) return;
  const before = undoThemeAi();
  if (!before) return;
  emit("update:theme", before);
  Toast.success("已撤销 AI 调整，恢复为调整前的主题（仍需保存才会生效）");
}
</script>

<template>
  <div class="nav-theme-ai">
    <header class="nav-theme-ai-head">
      <div class="nav-theme-ai-title">
        <span class="nav-ai-brandicon" aria-hidden="true"><NavIcon name="sparkles" /></span>
        <span class="nav-theme-ai-titletext">AI 生成样式</span>
      </div>
      <div class="nav-ai-headright">
        <span v-if="aiProviderText" class="nav-ai-provider">{{ aiProviderText }}</span>
        <button type="button" class="nav-ai-refresh" title="重新检测 AI 可用性" @click="refreshAiStatus">
          <NavIcon name="refresh" />
          <span>检测</span>
        </button>
      </div>
    </header>

    <div class="nav-theme-ai-body">
      <div class="nav-theme-ai-stage">
        <div v-if="themeAiState.statusLoading && !aiStatus" class="nav-theme-ai-center">
          <VLoading />
        </div>

        <div v-else-if="aiFoundationOff || aiStatusBroken" class="nav-theme-ai-center nav-ai-setup">
          <span class="nav-ai-brandicon nav-ai-brandicon--lg" aria-hidden="true"><NavIcon name="sparkles" /></span>
          <h3 class="nav-ai-setup-title">{{ aiFoundationOff ? "AI 生成样式暂不可用" : "无法检测 AI 状态" }}</h3>
          <p class="nav-ai-setup-desc">
            {{
              aiFoundationOff
                ? aiStatus?.reason || "未安装或未启用 AI Foundation，请先在应用市场安装并启用「AI Foundation」"
                : themeAiState.statusError || "请求失败，请稍后重试"
            }}
          </p>
          <div class="nav-ai-empty-acts">
            <VButton v-if="aiFoundationOff" size="sm" type="primary" @click="openFoundationStore">
              <template #icon><NavIcon name="external" /></template>
              去应用市场安装 AI Foundation
            </VButton>
            <VButton size="sm" @click="refreshAiStatus">
              <template #icon><NavIcon name="refresh" /></template>
              重新检测
            </VButton>
          </div>
        </div>

        <template v-else>
          <div ref="logEl" class="nav-theme-ai-log">
            <VAlert
              v-if="aiModelMissing"
              type="warning"
              title="AI Foundation 尚未配置默认语言模型"
              :description="aiStatus?.reason || '前往 AI Foundation 设置配置默认语言模型后再生成，否则会提示未配置。'"
              :closable="false"
              class="nav-ai-alert"
            >
              <template #actions>
                <VButton size="sm" @click="openFoundationSettings">去 AI Foundation 配置</VButton>
              </template>
            </VAlert>

            <template v-if="themeAiState.result || themeAiState.generating">
              <div v-if="themeAiState.generating" class="nav-ai-working" role="status">
                <div class="nav-ai-workingtop">
                  <span class="nav-ai-workingtitle">
                    <i class="nav-ai-pulse" aria-hidden="true"></i>
                    AI 正在设计样式
                  </span>
                  <span class="nav-ai-elapsed">{{ aiElapsed }}s</span>
                </div>
                <div class="nav-ai-progress" role="progressbar" aria-label="生成进度"><i></i></div>
                <p class="nav-ai-workingsub">正在理解描述并匹配配色、背景特效与交互样式，请稍候…</p>
              </div>

              <section v-else-if="themeAiState.result" class="nav-theme-ai-result" aria-label="AI 生成结果">
                <div v-if="aiUserPrompt" class="nav-ai-recap">
                  <span class="nav-ai-recaplabel">你的需求</span>
                  <p class="nav-ai-recaptext">{{ aiUserPrompt }}</p>
                </div>
                <div class="nav-ai-resulthead">
                  <span class="nav-ai-resulticon" aria-hidden="true"><NavIcon name="check" /></span>
                  <span class="nav-ai-resulttitle">已生成 {{ themeAiState.result.changes.length }} 项样式改动</span>
                  <span v-if="!aiPending" class="nav-ai-meta">已应用到草稿</span>
                  <span
                    v-if="themeAiState.result.finishReason && themeAiState.result.finishReason !== 'STOP'"
                    class="nav-ai-meta"
                  >
                    结束原因：{{ themeAiState.result.finishReason }}
                  </span>
                </div>
                <p v-if="themeAiState.result.summary" class="nav-theme-ai-summary">
                  <span class="nav-theme-ai-summary-tag">AI 说明</span>
                  <span>{{ themeAiState.result.summary }}</span>
                </p>
                <ul class="nav-theme-ai-changes">
                  <li v-for="c in themeAiState.result.changes" :key="c.field">
                    <span class="nav-theme-ai-field">{{ c.label }}</span>
                    <span class="nav-theme-ai-from">{{ c.from }}</span>
                    <span class="nav-theme-ai-arrow" aria-hidden="true">→</span>
                    <span class="nav-theme-ai-to">{{ c.to }}</span>
                  </li>
                </ul>
                <VAlert
                  v-if="themeAiState.result.warnings.length"
                  type="warning"
                  title="提示"
                  :closable="false"
                  class="nav-ai-alert"
                >
                  <ul class="nav-ai-warn-list">
                    <li v-for="(w, i) in themeAiState.result.warnings" :key="i">{{ w }}</li>
                  </ul>
                </VAlert>
                <p v-if="aiUsageText" class="nav-hint nav-theme-ai-usage">{{ aiUsageText }}</p>
                <div class="nav-ai-result-actions">
                  <VButton
                    v-if="aiPending"
                    size="sm"
                    type="primary"
                    :disabled="themeAiState.generating"
                    @click="applyAiResult"
                  >
                    <template #icon><NavIcon name="check" /></template>
                    应用到草稿
                  </VButton>
                  <button
                    v-if="themeAiState.undo"
                    type="button"
                    class="nav-ai-linkbtn"
                    :disabled="themeAiState.generating"
                    @click="undoAiApply"
                  >
                    <NavIcon name="refresh" />
                    <span>撤销上次 AI 调整</span>
                  </button>
                </div>
              </section>
            </template>

            <div v-else-if="aiShowWelcome" class="nav-ai-welcome">
              <div class="nav-ai-welcometop">
                <h2 class="nav-ai-welcome-title">随心成景</h2>
                <p class="nav-ai-welcome-desc">
                  描述你的创意，色彩与光影自会应声而来。
                </p>
              </div>
              <div class="nav-ai-examplehead">
                <span class="nav-ai-eyebrow">灵感库</span>
              </div>
              <div class="nav-ai-examples" role="group" aria-label="设计灵感">
                <button
                  v-for="ex in AI_THEME_EXAMPLES"
                  :key="ex.label"
                  type="button"
                  class="nav-chip nav-ai-idea"
                  :class="{ 'is-on': themeAiState.prompt === ex.prompt }"
                  :disabled="aiInputDisabled"
                  :title="ex.prompt"
                  @click="useAiExample(ex.prompt)"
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
              v-if="themeAiState.error"
              type="error"
              title="生成失败"
              :description="themeAiState.error"
              :closable="false"
              class="nav-ai-alert nav-theme-ai-feedback"
            />
            <VAlert
              v-else-if="themeAiState.cancelledNotice"
              type="info"
              title="已取消生成"
              description="已中止本次请求，当前主题与之前的对话（如有）保持不变。"
              :closable="false"
              class="nav-ai-alert nav-theme-ai-feedback"
            />
          </div>

          <div class="nav-theme-ai-compose">
            <div class="nav-ai-opts">
              <div class="nav-ai-opts-model">
                <AiModelSelect
                  :models="themeAiState.models"
                  :default-model="themeAiState.defaultModel"
                  :model-value="themeAiState.selectedModel"
                  :disabled="themeAiState.generating"
                  :choosable="aiStatus?.canChooseModel !== false"
                  @update:model-value="onModelChange"
                />
              </div>
            </div>
            <div class="nav-ai-composer" :class="{ 'is-invalid': aiPromptOver }">
              <div class="nav-ai-composerhead">
                <span class="nav-ai-composerlabel">描述你想要的样式</span>
                <span class="nav-ai-count" :class="{ 'is-over': aiPromptOver }">
                  {{ aiPromptLength }} / {{ AI_THEME_PROMPT_MAX }}
                </span>
              </div>
              <textarea
                class="nav-ai-composerinput"
                :value="themeAiState.prompt"
                :disabled="aiInputDisabled"
                :maxlength="AI_THEME_PROMPT_MAX"
                rows="3"
                placeholder="例如：做成深色科技炫酷风，深蓝黑背景、亮青主色，加激光扫过和霓虹描边…"
                aria-label="样式描述"
                @input="onAiPromptInput"
                @keydown="onAiPromptKeydown"
              ></textarea>
              <div class="nav-ai-composerbar">
                <span class="nav-ai-composerhint">AI 仅调整样式参数</span>
                <div class="nav-ai-actions">
                  <button
                    v-if="themeAiState.generating"
                    type="button"
                    class="nav-ai-send is-stop"
                    title="停止生成"
                    aria-label="停止生成"
                    @click="cancelThemeGeneration"
                  >
                    <span class="nav-ai-stopicon" aria-hidden="true"></span>
                    <span>停止</span>
                  </button>
                  <button
                    v-else
                    type="button"
                    class="nav-ai-send"
                    :disabled="!aiCanGenerate"
                    :title="themeAiState.history.length ? '继续调整（Enter）' : '生成样式（Enter）'"
                    :aria-label="themeAiState.history.length ? '继续调整' : '生成样式'"
                    @click="generateTheme"
                  >
                    <NavIcon name="sparkles" />
                    <span>{{ themeAiState.history.length ? "继续调整" : "生成样式" }}</span>
                  </button>
                </div>
              </div>
            </div>
            <p class="nav-ai-hint">
              <template v-if="themeAiState.generating">
                正在通过 AI Foundation 生成，约需 5~60 秒；切到其它分区不会中断。
              </template>
              <template v-else>
                Enter 发送 · Shift + Enter 换行 · 改动只作用于当前草稿，点{{ saveTipText }}生效。
              </template>
            </p>
          </div>
        </template>
      </div>
    </div>
  </div>
</template>
