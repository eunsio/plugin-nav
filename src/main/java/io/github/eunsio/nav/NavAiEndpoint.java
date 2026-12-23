package io.github.eunsio.nav;

import static org.springframework.http.MediaType.APPLICATION_JSON;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.endpoint.CustomEndpoint;
import run.halo.app.extension.GroupVersion;

/**
 * AI 能力（AI 创作 / AI 主题）的 Console API：GET /ai 查询可用性，POST /ai 生成导航草稿，
 * POST /ai-theme 按提示词生成/修改导航主题样式。
 * 与 {@link NavConsoleEndpoint} 共用组 console.api.eunsio.github.io/v1alpha1，权限由角色模板 ai: [list, create] 控制。
 */
@Component
public class NavAiEndpoint implements CustomEndpoint {

    private static final Logger log = LoggerFactory.getLogger(NavAiEndpoint.class);

    private final NavAiService service;

    public NavAiEndpoint(NavAiService service) {
        this.service = service;
    }

    @Override
    public GroupVersion groupVersion() {
        return new GroupVersion(NavConsoleEndpoint.GROUP, NavConsoleEndpoint.VERSION);
    }

    @Override
    public RouterFunction<ServerResponse> endpoint() {
        return RouterFunctions.route()
            .GET("/ai", this::status)
            .POST("/ai", this::generate)
            .POST("/ai-theme", this::generateTheme)
            .build();
    }

    private Mono<ServerResponse> status(ServerRequest request) {
        return service
            .status()
            .flatMap(NavAiEndpoint::ok)
            .onErrorResume(e -> error(HttpStatus.INTERNAL_SERVER_ERROR.value(), "ai-failed", "AI 状态检测失败，请稍后重试"));
    }

    private Mono<ServerResponse> generate(ServerRequest request) {
        return request
            .bodyToMono(NavAiRequest.class)
            .onErrorMap(e -> !(e instanceof NavAiException), e -> new NavAiException(
                HttpStatus.BAD_REQUEST, "ai-bad-request", "请求格式不正确"))
            .flatMap(service::generate)
            .flatMap(NavAiEndpoint::ok)
            .onErrorResume(NavAiException.class, e -> error(e.getStatus(), e.getCode(), messageOf(e)))
            .onErrorResume(e -> {
                log.warn("Nav AI endpoint failed: {}", e.getClass().getSimpleName());
                return error(HttpStatus.BAD_GATEWAY.value(), "ai-failed", "模型服务调用失败，请稍后重试或查看 AI Foundation 日志");
            });
    }

    private Mono<ServerResponse> generateTheme(ServerRequest request) {
        return request
            .bodyToMono(NavAiThemeRequest.class)
            .onErrorMap(e -> !(e instanceof NavAiException), e -> new NavAiException(
                HttpStatus.BAD_REQUEST, "ai-bad-request", "请求格式不正确"))
            .flatMap(service::generateTheme)
            .flatMap(NavAiEndpoint::ok)
            .onErrorResume(NavAiException.class, e -> error(e.getStatus(), e.getCode(), messageOf(e)))
            .onErrorResume(e -> {
                log.warn("Nav AI theme endpoint failed: {}", e.getClass().getSimpleName());
                return error(HttpStatus.BAD_GATEWAY.value(), "ai-failed", "模型服务调用失败，请稍后重试或查看 AI Foundation 日志");
            });
    }

    private static String messageOf(Throwable e) {
        return e.getMessage() == null || e.getMessage().isBlank() ? e.getClass().getSimpleName() : e.getMessage();
    }

    private static Mono<ServerResponse> ok(Object body) {
        return ServerResponse.ok().contentType(APPLICATION_JSON).bodyValue(body);
    }

    private static Mono<ServerResponse> error(int status, String code, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", message);
        body.put("code", code);
        return ServerResponse.status(HttpStatusCode.valueOf(status)).contentType(APPLICATION_JSON).bodyValue(body);
    }
}
