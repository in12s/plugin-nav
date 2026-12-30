package cn.in12.nav;

/**
 * GET /ai 的响应：AI 创作是否可用，以及不可用/未就绪的原因。
 *
 * @param available 是否可发起生成（AI Foundation 已启用且默认语言模型可用）
 * @param foundationEnabled 是否检测到已启用的 AI Foundation
 * @param modelReady 是否解析到默认语言模型
 * @param reason 不可用或未就绪时的中文原因（可用时为空串）
 * @param canChooseModel 是否可以在 AI 面板选择具体语言模型（AI Foundation 已启用且存在可选模型时）
 */
public record NavAiStatus(
    boolean available,
    boolean foundationEnabled,
    boolean modelReady,
    String reason,
    boolean canChooseModel
) {

    public NavAiStatus(boolean available, boolean foundationEnabled, boolean modelReady, String reason) {
        this(available, foundationEnabled, modelReady, reason, available);
    }

    public static NavAiStatus ok() {
        return new NavAiStatus(true, true, true, "", true);
    }

    public static NavAiStatus ok(boolean canChooseModel) {
        return new NavAiStatus(true, true, true, "", canChooseModel);
    }

    public static NavAiStatus unavailable(String reason) {
        return new NavAiStatus(false, false, false, reason, false);
    }

    public static NavAiStatus notReady(String reason) {
        return new NavAiStatus(false, true, false, reason, false);
    }
}
