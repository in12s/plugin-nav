/**
 * AI 生成样式（页面设计工作室 AI 分区）的页面级状态：
 * Halo Console 的 VTabs 会卸载非激活标签页的子组件，因此把提示词、对话历史、生成状态与撤销快照放在
 * 模块级 reactive 对象里；生成中切走不会中止请求，回到主题页时由组件把最新结果应用到本地草稿。
 */
import { reactive } from "vue";
import type {
  NavAiModelOption,
  NavAiStatus,
  NavAiThemeChange,
  NavAiThemeResult,
  NavAiThemeTurn,
  NavTheme,
} from "@/types/nav";
import { errorMessage, fetchAiModels, fetchAiStatus, generateAiTheme, isAiCancelled } from "@/api/nav";
import {
  aiModelSelection,
  setAiModelSelection,
  syncAiModelSelection,
} from "./aiModel";
import { normalizeTheme } from "@/utils/theme";
import {
  AI_THEME_HISTORY_MAX,
  AI_THEME_PROMPT_MAX,
  AI_THEME_PROMPT_MIN,
  appendThemeAiHistory,
  changeSummary,
  checkThemePrompt,
  dropLastThemeAiTurn,
  historyForRequest,
} from "@/utils/themeAi.ts";

export { AI_THEME_HISTORY_MAX, AI_THEME_PROMPT_MAX, AI_THEME_PROMPT_MIN, changeSummary };

/** AI FOUNDATION 在应用市场的页面（可选依赖的推荐应用 id）。 */
export const AI_FOUNDATION_STORE_URL = "https://www.halo.run/store/apps/app-acslk9nu";

/** 主题页的示例提示词：点一下即可填入输入框（覆盖有风格必带效果、极简不要动效、阅读与微调等场景）。 */
export const AI_THEME_EXAMPLES: Array<{ label: string; prompt: string; desc: string }> = [
  {
    label: "科技炫酷",
    desc: "深蓝黑底 · 亮青主色 · 激光霓虹",
    prompt: "做成深色科技炫酷风：深蓝黑背景，亮青色主色，网格纹理，加入激光条扫过和霓虹描边的卡片效果，等宽字体，小圆角，动画轻快",
  },
  {
    label: "液态玻璃",
    desc: "雾蓝樱粉渐变 · 毛玻璃卡片",
    prompt: "做成液态玻璃风格：浅雾蓝到樱粉的渐变背景，蓝色主色，漂浮光斑背景，大圆角毛玻璃卡片，悬停有扫光，跟随系统深浅色",
  },
  {
    label: "极简留白",
    desc: "纯白留白 · 细描边 · 无动效",
    prompt: "做成极简风格：纯白背景，近黑主色，细描边卡片、无阴影、直角，不要任何动态特效和交互动画，字体用默认",
  },
  {
    label: "赛博霓虹",
    desc: "深紫黑底 · 品红霓虹 · 扫描线",
    prompt: "做成赛博朋克霓虹风：深紫黑背景，品红主色，点阵纹理，扫描线扫过，卡片有流光描边，等宽字体",
  },
  {
    label: "星空梦幻",
    desc: "深靛蓝底 · 流星划过 · 圆体字",
    prompt: "做成星空梦幻风：深靛蓝背景，紫蓝主色，圆角大一些，流星划过，卡片悬停发光，圆体字，动画舒缓",
  },
  {
    label: "暖色阅读",
    desc: "米黄纸张 · 深棕主色 · 衬线字体",
    prompt: "做成暖色阅读风格：米黄纸张背景，深棕主色，衬线字体，宽松密度，纯色背景，只保留轻微的图标起伏",
  },
];

export interface ThemeAiUndo {
  before: NavTheme;
  changes: NavAiThemeChange[];
}

export interface ThemeAiState {
  status: NavAiStatus | null;
  statusLoading: boolean;
  statusError: string;
  prompt: string;
  generating: boolean;
  error: string;
  cancelledNotice: boolean;
  result: NavAiThemeResult | null;
  /** 每次成功生成递增；组件据此判断是否有尚未应用的新结果。 */
  revision: number;
  /** 最近一次已被应用到本地草稿的 revision。 */
  appliedRevision: number;
  /** 最近一次成功生成对应的用户描述（用于展示）。 */
  lastPrompt: string;
  /** 对话历史：每轮用户描述与助手改动摘要，用于多轮微调。 */
  history: NavAiThemeTurn[];
  /** 最近一次已应用改动之前的主题快照，用于一键撤销。 */
  undo: ThemeAiUndo | null;
  /** 可选语言模型列表（GET /ai-models）；未加载或不可用时为空数组。 */
  models: NavAiModelOption[];
  /** 默认语言模型名（由 AI Foundation 默认槽位指定，可为空串）。 */
  defaultModel: string;
  /** 用户选中的语言模型名（与站点设计共用 stores/aiModel.ts）；空串表示使用默认模型。 */
  readonly selectedModel: string;
  /** 模型列表是否正在加载。 */
  modelsLoading: boolean;
}

export const themeAiState = reactive<ThemeAiState>({
  status: null,
  statusLoading: false,
  statusError: "",
  prompt: "",
  generating: false,
  error: "",
  cancelledNotice: false,
  result: null,
  revision: 0,
  appliedRevision: 0,
  lastPrompt: "",
  history: [],
  undo: null,
  models: [],
  defaultModel: "",
  get selectedModel(): string {
    return aiModelSelection.value;
  },
  modelsLoading: false,
});

let controller: AbortController | null = null;
/** 每次生成递增，忽略已取消/过期的响应。 */
let runToken = 0;
/** 本次请求发起前的主题快照（成功时写入 undo）。 */
let pendingBefore: NavTheme | null = null;

export function cloneTheme(t: NavTheme | null | undefined): NavTheme {
  return normalizeTheme(JSON.parse(JSON.stringify(t ?? null)) as Partial<NavTheme>);
}

/** 查询 AI 可用性；已加载过且非强制刷新时直接返回缓存结果。 */
export async function loadThemeAiStatus(force = false): Promise<void> {
  if (themeAiState.statusLoading) return;
  if (themeAiState.status && !force) return;
  themeAiState.statusLoading = true;
  themeAiState.statusError = "";
  try {
    themeAiState.status = await fetchAiStatus();
  } catch (error) {
    themeAiState.statusError = errorMessage(error);
    themeAiState.status = null;
  } finally {
    themeAiState.statusLoading = false;
  }
}

/** 加载可选语言模型列表；选择项失效（模型被禁用/删除）时回退默认模型。 */
export async function loadThemeAiModels(force = false): Promise<void> {
  if (themeAiState.modelsLoading) return;
  if (themeAiState.models.length > 0 && !force) return;
  themeAiState.modelsLoading = true;
  try {
    const result = await fetchAiModels();
    themeAiState.models = result.models;
    themeAiState.defaultModel = result.defaultModel;
    syncAiModelSelection(result.models);
  } catch {
    // 模型列表读取失败不影响 AI 生成（回退默认模型）
    themeAiState.models = [];
    themeAiState.defaultModel = "";
  } finally {
    themeAiState.modelsLoading = false;
  }
}

/** 选择语言模型（空串 = 默认模型），并写入 localStorage 供下次使用。 */
export function selectThemeAiModel(name: string): void {
  setAiModelSelection(name, themeAiState.models);
}

/** 取消正在进行的生成（保留上一次结果与历史）。 */
export function cancelThemeAi() {
  runToken += 1;
  if (controller) {
    controller.abort();
    controller = null;
  }
  themeAiState.generating = false;
  themeAiState.cancelledNotice = true;
}

/**
 * 发起主题生成：以 current 为合并基准，最多请求最近 8 条历史。
 * 成功后递增 revision 并把改动摘要写进历史；应用与撤销由主题页组件完成。
 */
export async function runThemeAi(current: NavTheme): Promise<boolean> {
  if (themeAiState.generating) return false;
  const checked = checkThemePrompt(themeAiState.prompt);
  if (!checked.ok) {
    themeAiState.error = checked.error;
    return false;
  }
  const prompt = checked.prompt;
  const token = ++runToken;
  controller = new AbortController();
  pendingBefore = cloneTheme(current);
  themeAiState.generating = true;
  themeAiState.error = "";
  themeAiState.cancelledNotice = false;
  try {
    const result = await generateAiTheme(
      {
        prompt,
        current: cloneTheme(current),
        history: historyForRequest(themeAiState.history),
        ...(themeAiState.selectedModel ? { modelName: themeAiState.selectedModel } : {}),
      },
      controller.signal
    );
    if (token !== runToken) return false;
    themeAiState.result = result;
    themeAiState.lastPrompt = prompt;
    themeAiState.undo = { before: pendingBefore ?? cloneTheme(current), changes: result.changes };
    themeAiState.history = appendThemeAiHistory(themeAiState.history, prompt, result.changes);
    themeAiState.revision += 1;
    return true;
  } catch (error) {
    if (token !== runToken) return false;
    if (controller?.signal.aborted || isAiCancelled(error)) {
      themeAiState.cancelledNotice = true;
      return false;
    }
    themeAiState.error = errorMessage(error);
    return false;
  } finally {
    if (token === runToken) {
      themeAiState.generating = false;
      controller = null;
      pendingBefore = null;
    }
  }
}

/** 标记最新结果已应用到本地草稿。 */
export function markThemeAiApplied() {
  themeAiState.appliedRevision = themeAiState.revision;
}

/**
 * 撤销最近一次 AI 应用：返回改动前的主题快照（深拷贝），并把这轮对话从历史中移除。
 * 没有可撤销的应用时返回 null。
 */
export function undoThemeAi(): NavTheme | null {
  const undo = themeAiState.undo;
  if (!undo) return null;
  const before = cloneTheme(undo.before);
  // 移除历史末尾本轮 user + assistant 两条
  themeAiState.history = dropLastThemeAiTurn(themeAiState.history);
  themeAiState.undo = null;
  themeAiState.result = null;
  themeAiState.error = "";
  themeAiState.cancelledNotice = false;
  markThemeAiApplied();
  return before;
}

/** 清空错误/取消提示（重新输入时调用）。 */
export function clearThemeAiNotice() {
  themeAiState.error = "";
  themeAiState.cancelledNotice = false;
}

/** 页面重新加载配置（放弃修改/409 刷新）后清空 AI 主题对话、结果与撤销快照。 */
export function resetThemeAiSession() {
  cancelThemeAi();
  themeAiState.cancelledNotice = false;
  themeAiState.error = "";
  themeAiState.result = null;
  themeAiState.undo = null;
  themeAiState.history = [];
  themeAiState.lastPrompt = "";
  themeAiState.appliedRevision = themeAiState.revision;
  themeAiState.status = null;
  themeAiState.statusError = "";
  // 模型列表跟随状态一起失效，下次进入时重新读取
  themeAiState.models = [];
  themeAiState.defaultModel = "";
}
