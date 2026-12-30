/**
 * AI 语言模型选择的纯逻辑：localStorage 持久化、模型列表归一与选项过滤。
 * 页面设计与站点设计共用同一个存储键，切换分区后保持同一选择。
 */
import type { NavAiModelOption, NavAiModelsResult } from "@/types/nav";

export const AI_MODEL_STORAGE_KEY = "nav-ai-model";

/** 读取上次选择的模型名（AiModel.metadata.name）；没有或不可用时返回空串（表示默认模型）。 */
export function readStoredAiModel(storage?: Pick<Storage, "getItem"> | null): string {
  try {
    const s = storage ?? (typeof localStorage !== "undefined" ? localStorage : null);
    if (!s) return "";
    const raw = String(s.getItem(AI_MODEL_STORAGE_KEY) ?? "").trim();
    return raw.length > 128 ? raw.slice(0, 128) : raw;
  } catch {
    return "";
  }
}

/** 保存选择的模型名；空串表示回到默认模型（移除存储项）。 */
export function writeStoredAiModel(name: string, storage?: Pick<Storage, "setItem" | "removeItem"> | null): void {
  try {
    const s = storage ?? (typeof localStorage !== "undefined" ? localStorage : null);
    if (!s) return;
    const v = String(name ?? "").trim();
    if (v) s.setItem(AI_MODEL_STORAGE_KEY, v.slice(0, 128));
    else s.removeItem(AI_MODEL_STORAGE_KEY);
  } catch {
    /* 隐私模式等存储不可用时忽略，仅本次会话有效 */
  }
}

/** 整理 GET /ai-models 的返回：过滤无效项、补默认模型并去重。 */
export function normalizeAiModels(raw: Partial<NavAiModelsResult> | null | undefined): NavAiModelsResult {
  const src = raw ?? {};
  const seen = new Set<string>();
  const models: NavAiModelOption[] = [];
  for (const m of Array.isArray(src.models) ? src.models : []) {
    if (!m || typeof m !== "object") continue;
    const name = String(m.name ?? "").trim();
    if (!name || seen.has(name)) continue;
    seen.add(name);
    models.push({
      name,
      label: String(m.label ?? "").trim() || name,
      provider: String(m.provider ?? "").trim(),
      isDefault: m.isDefault === true,
    });
  }
  const defaultModel =
    typeof src.defaultModel === "string" && src.defaultModel.trim()
      ? src.defaultModel.trim()
      : models.find((m) => m.isDefault)?.name ?? "";
  return { models, defaultModel };
}

/** 选中值是否仍可用：为空（默认模型）或存在于列表中时返回该值，否则回退空串。 */
export function resolveSelectedAiModel(selected: string, models: NavAiModelOption[]): string {
  const v = String(selected ?? "").trim();
  if (!v) return "";
  return models.some((m) => m.name === v) ? v : "";
}

/** 下拉框选项标签：模型名（供应商）+ 默认标记。 */
export function aiModelOptionLabel(m: NavAiModelOption): string {
  const base = m.provider ? `${m.label}（${m.provider}）` : m.label;
  return m.isDefault ? `${base} · 默认` : base;
}

/** 当前选择对应的展示文案（用于按钮上）。 */
export function aiModelDisplayName(selected: string, models: NavAiModelOption[], defaultModel = ""): string {
  const v = String(selected ?? "").trim();
  if (v) {
    const hit = models.find((m) => m.name === v);
    if (hit) return hit.label;
  }
  if (defaultModel) {
    const def = models.find((m) => m.name === defaultModel);
    if (def) return `默认模型（${def.label}）`;
  }
  return "默认模型";
}
