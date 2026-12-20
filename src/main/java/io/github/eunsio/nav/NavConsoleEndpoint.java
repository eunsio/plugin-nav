package io.github.eunsio.nav;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.TEXT_HTML;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.endpoint.CustomEndpoint;
import run.halo.app.extension.GroupVersion;

/**
 * Console 端自定义 API（/apis/console.api.eunsio.github.io/v1alpha1/**），供后台管理页读写配置与导出数据。
 * 鉴权交给 Halo：超级管理员或拥有本插件角色模板权限的用户可访问。
 */
@Component
public class NavConsoleEndpoint implements CustomEndpoint {

    public static final String GROUP = "console.api." + NavConfig.GROUP;
    public static final String VERSION = "v1alpha1";
    private static final MediaType TEXT_HTML_UTF8 = new MediaType("text", "html", StandardCharsets.UTF_8);

    private final NavConfigService service;
    private final NavRender render;
    private final NavSiteContentService siteContent;

    public NavConsoleEndpoint(NavConfigService service, NavRender render, NavSiteContentService siteContent) {
        this.service = service;
        this.render = render;
        this.siteContent = siteContent;
    }

    @Override
    public GroupVersion groupVersion() {
        return new GroupVersion(GROUP, VERSION);
    }

    @Override
    public RouterFunction<ServerResponse> endpoint() {
        return RouterFunctions.route()
            .GET("/session", this::session)
            .GET("/state", this::getState)
            .PUT("/state", this::saveState)
            .GET("/export", this::export)
            .GET("/html", this::downloadHtml)
            .build();
    }

    private Mono<ServerResponse> session(ServerRequest request) {
        return ReactiveSecurityContextHolder.getContext()
            .map(SecurityContext::getAuthentication)
            .filter(NavConsoleEndpoint::isLoggedIn)
            .map(auth -> {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("authed", true);
                body.put("username", auth.getName());
                return body;
            })
            .defaultIfEmpty(Map.of("authed", false))
            .flatMap(NavConsoleEndpoint::ok);
    }

    private Mono<ServerResponse> getState(ServerRequest request) {
        return service.getConfig().flatMap(cfg -> ok(cfg.getSpec()));
    }

    private Mono<ServerResponse> saveState(ServerRequest request) {
        return request
            .bodyToMono(NavConfig.Spec.class)
            .onErrorMap(e -> !(e instanceof NavValidationException), e -> new NavValidationException("数据格式不正确"))
            .flatMap(service::save)
            .flatMap(saved -> {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("ok", true);
                body.put("state", saved.getSpec());
                return ok(body);
            })
            .onErrorResume(NavValidationException.class, e -> error(HttpStatus.BAD_REQUEST, messageOf(e)))
            .onErrorResume(NavConflictException.class, e -> {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("error", messageOf(e));
                body.put("state", e.getState());
                return ServerResponse.status(HttpStatus.CONFLICT).contentType(APPLICATION_JSON).bodyValue(body);
            })
            .onErrorResume(e -> error(HttpStatus.INTERNAL_SERVER_ERROR, "保存失败: " + messageOf(e)));
    }

    private Mono<ServerResponse> export(ServerRequest request) {
        return service
            .getConfig()
            .flatMap(cfg -> ServerResponse.ok()
                .contentType(APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"nav-site.json\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .bodyValue(render.exportJson(cfg.getSpec())));
    }

    private Mono<ServerResponse> downloadHtml(ServerRequest request) {
        return service
            .getConfig()
            .flatMap(cfg -> siteContent
                .load(cfg.getSpec().getSettings().getSiteContent())
                .map(groups -> render.renderPage(cfg.getSpec(), groups)))
            .flatMap(html -> ServerResponse.ok()
                .contentType(TEXT_HTML_UTF8)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"index.html\"")
                .header("X-HTML-Source", "generated")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .bodyValue(html));
    }

    private static boolean isLoggedIn(org.springframework.security.core.Authentication auth) {
        return auth != null
            && auth.isAuthenticated()
            && !(auth instanceof AnonymousAuthenticationToken)
            && !"anonymousUser".equals(auth.getName());
    }

    private static String messageOf(Throwable e) {
        return e.getMessage() == null || e.getMessage().isBlank() ? e.getClass().getSimpleName() : e.getMessage();
    }

    private static Mono<ServerResponse> ok(Object body) {
        return ServerResponse.ok().contentType(APPLICATION_JSON).bodyValue(body);
    }

    private static Mono<ServerResponse> error(HttpStatus status, String message) {
        return ServerResponse.status(status).contentType(APPLICATION_JSON).bodyValue(Map.of("error", message));
    }
}
