package io.github.eunsio.nav;

/**
 * GET /ai 的响应：AI 创作是否可用，以及不可用/未就绪的原因。
 *
 * @param available 是否可发起生成（AI Foundation 已启用且默认语言模型可用）
 * @param foundationEnabled 是否检测到已启用的 AI Foundation
 * @param modelReady 是否解析到默认语言模型
 * @param reason 不可用或未就绪时的中文原因（可用时为空串）
 */
public record NavAiStatus(boolean available, boolean foundationEnabled, boolean modelReady, String reason) {

    public static NavAiStatus ok() {
        return new NavAiStatus(true, true, true, "");
    }

    public static NavAiStatus unavailable(String reason) {
        return new NavAiStatus(false, false, false, reason);
    }

    public static NavAiStatus notReady(String reason) {
        return new NavAiStatus(false, true, false, reason);
    }
}
