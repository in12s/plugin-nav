/**
 * 页面设计（AI 生成样式）与站点设计（AI 站点草稿）共用的语言模型选择：
 * 两个面板是两个独立的 store，各自只在模块加载时读一次存储，若各自持有选中值，
 * 在一个分区切换模型后另一个分区仍是旧值。这里用同一个响应式来源，并以
 * localStorage['nav-ai-model'] 持久化，切换分区、刷新页面都保持一致。
 */
import { ref } from "vue";
import type { NavAiModelOption } from "../types/nav";
import { readStoredAiModel, resolveSelectedAiModel, writeStoredAiModel } from "../utils/aiModel.ts";

/** 当前选中的模型名（AiModel.metadata.name）；空串表示使用 AI Foundation 默认语言模型。 */
export const aiModelSelection = ref<string>(readStoredAiModel());

/** 模型列表加载后校正选中值：选中项已失效（被禁用/删除）时回退默认模型并写回存储。 */
export function syncAiModelSelection(models: NavAiModelOption[]): void {
  const resolved = resolveSelectedAiModel(aiModelSelection.value, models);
  if (resolved !== aiModelSelection.value) {
    aiModelSelection.value = resolved;
    writeStoredAiModel(resolved);
  }
}

/** 选择模型（空串 = 默认模型），写入存储并同步到两个分区。 */
export function setAiModelSelection(name: string, models: NavAiModelOption[]): void {
  const v = resolveSelectedAiModel(name, models);
  aiModelSelection.value = v;
  writeStoredAiModel(v);
}
