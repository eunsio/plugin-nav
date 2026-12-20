package io.github.eunsio.nav;

import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

/**
 * 站点前台路由：/nav 公开导航页，/nav-admin 管理页面（需要已登录的 Halo 用户）。
 */
@Configuration(proxyBeanMethods = false)
public class NavPageRouter {

    private static final MediaType TEXT_HTML_UTF8 = new MediaType("text", "html", StandardCharsets.UTF_8);
    private static final MediaType TEXT_PLAIN_UTF8 = new MediaType("text", "plain", StandardCharsets.UTF_8);

    private final NavConfigService service;
    private final NavRender render;
    private final NavSiteContentService siteContent;

    public NavPageRouter(NavConfigService service, NavRender render, NavSiteContentService siteContent) {
        this.service = service;
        this.render = render;
        this.siteContent = siteContent;
    }

    @Bean
    RouterFunction<ServerResponse> navPageRoutes() {
        return RouterFunctions.route()
            .GET("/nav", this::publicPage)
            .GET("/nav/", this::publicPage)
            .GET(NavRender.LOGO_PATH, this::builtinLogo)
            .GET(NavRender.ADMIN_PATH, this::adminPage)
            .build();
    }

    /** 内置 Logo：供预览页默认值与页面图标引用，不依赖 Halo 根路径下的静态资源。 */
    private Mono<ServerResponse> builtinLogo(ServerRequest request) {
        return ServerResponse.ok()
            .contentType(MediaType.IMAGE_PNG)
            .header(HttpHeaders.CACHE_CONTROL, "public, max-age=86400")
            .bodyValue(NavRender.builtinLogoPng());
    }

    private Mono<ServerResponse> publicPage(ServerRequest request) {
        return service
            .getConfig()
            .flatMap(cfg -> siteContent
                .load(cfg.getSpec().getSettings().getSiteContent())
                .map(groups -> render.renderPage(cfg.getSpec(), groups)))
            .flatMap(html -> ServerResponse.ok()
                .contentType(TEXT_HTML_UTF8)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .header("Referrer-Policy", "no-referrer")
                .bodyValue(html))
            .onErrorResume(e -> ServerResponse.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(TEXT_PLAIN_UTF8)
                .bodyValue("页面渲染失败"));
    }

    private Mono<ServerResponse> adminPage(ServerRequest request) {
        return ReactiveSecurityContextHolder.getContext()
            .map(SecurityContext::getAuthentication)
            .filter(NavPageRouter::isLoggedIn)
            .flatMap(auth -> canManage(auth) ? adminResponse() : messagePage(
                HttpStatus.FORBIDDEN,
                "无权限访问",
                "当前 Halo 账号没有「网址导航」管理权限，请联系管理员分配相应角色。"))
            .switchIfEmpty(Mono.defer(() -> messagePage(
                HttpStatus.OK,
                "请先登录 Halo 控制台",
                "请先登录 Halo 控制台，再从左侧菜单「工具 → 网址导航」进入管理页面。"
                    + "<p><a href=\"/console/\">前往 Halo 控制台</a></p>")));
    }

    private Mono<ServerResponse> adminResponse() {
        return service
            .getConfig()
            .map(cfg -> render.renderAdmin(cfg.getSpec()))
            .flatMap(html -> ServerResponse.ok()
                .contentType(TEXT_HTML_UTF8)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .header("X-Frame-Options", "SAMEORIGIN")
                .header("Referrer-Policy", "no-referrer")
                .bodyValue(html))
            .onErrorResume(e -> ServerResponse.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(TEXT_PLAIN_UTF8)
                .bodyValue("页面渲染失败"));
    }

    private static boolean isLoggedIn(Authentication auth) {
        return auth != null
            && auth.isAuthenticated()
            && !(auth instanceof AnonymousAuthenticationToken)
            && !"anonymousUser".equals(auth.getName());
    }

    /**
     * 允许超级管理员或拥有本插件角色模板（plugin-nav-role-manage / plugin-nav）的用户进入管理页；
     * 实际数据接口的权限仍由 Halo RBAC 对 /apis/console.api.eunsio.github.io/** 强制校验。
     */
    private static boolean canManage(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> {
            String name = a.getAuthority() == null ? "" : a.getAuthority();
            String lower = name.toLowerCase();
            return lower.contains("super-role")
                || lower.contains("super_admin")
                || lower.contains("plugin-nav");
        });
    }

    private static Mono<ServerResponse> messagePage(HttpStatus status, String title, String body) {
        String html = "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"UTF-8\">"
            + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
            + "<title>" + NavRender.esc(title) + "</title>"
            + "<style>body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;"
            + "background:#f8fbff;color:#111317;font:15px/1.7 system-ui,-apple-system,\"Segoe UI\",\"PingFang SC\",\"Microsoft YaHei\",sans-serif}"
            + ".card{max-width:440px;margin:24px;padding:28px 32px;border-radius:16px;background:#fff;"
            + "box-shadow:0 12px 40px -24px rgba(17,19,23,.35)}h1{margin:0 0 10px;font-size:18px}p{margin:6px 0;color:#566070}"
            + "a{color:#3b5bfd}</style></head><body><div class=\"card\"><h1>" + NavRender.esc(title)
            + "</h1><p>" + body + "</p></div></body></html>";
        return ServerResponse.status(status)
            .contentType(TEXT_HTML_UTF8)
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .bodyValue(html);
    }
}
