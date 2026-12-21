package io.github.eunsio.nav;

import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

/**
 * 站点前台路由：/nav 公开导航页与内置 Logo。
 *
 * <p>管理后台已改为 Halo Console 原生插件页面（见 ui/ 模块），入口在 Console 左侧菜单「工具 → 网址导航」，
 * 所有读写都走 /apis/console.api.eunsio.github.io/v1alpha1/** 并由 Halo RBAC 鉴权，因此本类不再提供独立管理页。</p>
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
            .GET(NavRender.PUBLIC_PATH, this::publicPage)
            .GET(NavRender.PUBLIC_PATH + "/", this::publicPage)
            .GET(NavRender.LOGO_PATH, this::builtinLogo)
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
}
