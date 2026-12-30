package cn.in12.nav;

/**
 * 后台 AI 面板「生成模型」下拉中的一项：来自 AI Foundation 中已启用的语言模型。
 *
 * @param name AI Foundation 中 AiModel 的 metadata.name（请求时作为 modelName 传回）
 * @param label 展示名称（displayName，缺省回退 modelId / name）
 * @param provider 提供方展示名称（可为空串）
 * @param isDefault 是否为 AI Foundation 当前的默认语言模型
 */
public record NavAiModelOption(String name, String label, String provider, boolean isDefault) {}
