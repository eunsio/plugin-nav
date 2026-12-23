package io.github.eunsio.nav;

import org.springframework.http.HttpStatus;

/**
 * AI 创作过程中的可预期错误：携带建议的 HTTP 状态码、稳定的错误码与中文可操作提示。
 * 由 {@link NavAiEndpoint} 统一转成 { "error": "...", "code": "..." } 响应体。
 * 状态码用 int 保存，以便表达 499（客户端主动取消）这类非标准状态。
 */
public class NavAiException extends RuntimeException {

    private final int status;
    private final String code;

    public NavAiException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public NavAiException(HttpStatus status, String code, String message) {
        this(status.value(), code, message);
    }

    public int getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    /** 未安装或未启用 AI Foundation。 */
    public static NavAiException unavailable() {
        return new NavAiException(
            HttpStatus.SERVICE_UNAVAILABLE,
            "foundation-unavailable",
            "未安装或未启用 AI Foundation，请先在应用市场安装并启用「AI Foundation」");
    }

    /** 客户端取消了生成（请求被中止），不必向用户提示错误。 */
    public static NavAiException cancelled() {
        return new NavAiException(499, "ai-cancelled", "已取消生成");
    }
}
