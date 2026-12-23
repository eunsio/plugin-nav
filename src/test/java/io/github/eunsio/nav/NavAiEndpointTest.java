package io.github.eunsio.nav;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

/**
 * 通过 WebTestClient 直接调用 NavAiEndpoint 的路由函数，校验状态码、错误体与成功响应。
 */
class NavAiEndpointTest {

    private static WebTestClient client(NavAiService service) {
        return WebTestClient.bindToRouterFunction(new NavAiEndpoint(service).endpoint()).build();
    }

    private static NavAiResult draft() {
        NavConfig.Group group = new NavConfig.Group();
        group.setId("abc123def456");
        group.setName("AI 工具");
        NavConfig.Item item = new NavConfig.Item();
        item.setId("111122223333");
        item.setName("ChatGPT");
        item.setUrl("https://chatgpt.com");
        group.setItems(List.of(item));
        return new NavAiResult(
            List.of(group),
            new NavAiResult.Stats(1, 1, 0, 0),
            List.of(),
            List.of("structured-output-prompt-guidance"),
            new NavAiResult.Usage(10, 20),
            "STOP");
    }

    @Test
    void getAiReturnsStatus() {
        NavAiService service = mock(NavAiService.class);
        when(service.status()).thenReturn(Mono.just(NavAiStatus.notReady("尚未配置默认语言模型，请前往 AI Foundation 设置")));

        client(service).get().uri("/ai")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.available").isEqualTo(false)
            .jsonPath("$.foundationEnabled").isEqualTo(true)
            .jsonPath("$.modelReady").isEqualTo(false)
            .jsonPath("$.reason").isEqualTo("尚未配置默认语言模型，请前往 AI Foundation 设置");
    }

    @Test
    void getAiMapsUnexpectedFailureTo500() {
        NavAiService service = mock(NavAiService.class);
        when(service.status()).thenReturn(Mono.error(new IllegalStateException("boom")));

        client(service).get().uri("/ai")
            .exchange()
            .expectStatus().isEqualTo(500)
            .expectBody()
            .jsonPath("$.code").isEqualTo("ai-failed")
            .jsonPath("$.error").isNotEmpty();
    }

    @Test
    void postAiReturnsDraft() {
        NavAiService service = mock(NavAiService.class);
        when(service.generate(any())).thenReturn(Mono.just(draft()));

        client(service).post().uri("/ai")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(Map.of("prompt", "生成 AI 工具导航", "mode", "append", "groupCount", 3, "itemsPerGroup", 5))
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.groups[0].name").isEqualTo("AI 工具")
            .jsonPath("$.groups[0].items[0].url").isEqualTo("https://chatgpt.com")
            .jsonPath("$.stats.groups").isEqualTo(1)
            .jsonPath("$.stats.items").isEqualTo(1)
            .jsonPath("$.warnings[0]").isEqualTo("structured-output-prompt-guidance")
            .jsonPath("$.usage.inputTokens").isEqualTo(10)
            .jsonPath("$.finishReason").isEqualTo("STOP");
    }

    @Test
    void postAiMapsNavAiExceptionToStatusAndBody() {
        NavAiService service = mock(NavAiService.class);
        when(service.generate(any())).thenReturn(Mono.error(
            new NavAiException(422, "ai-invalid-output", "模型返回的数据不符合要求，请重试")));

        client(service).post().uri("/ai")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(Map.of("prompt", "生成 AI 工具导航"))
            .exchange()
            .expectStatus().isEqualTo(422)
            .expectBody()
            .jsonPath("$.code").isEqualTo("ai-invalid-output")
            .jsonPath("$.error").isEqualTo("模型返回的数据不符合要求，请重试");
    }

    @Test
    void postAiMapsCancelledTo499() {
        NavAiService service = mock(NavAiService.class);
        when(service.generate(any())).thenReturn(Mono.error(NavAiException.cancelled()));

        client(service).post().uri("/ai")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(Map.of("prompt", "生成 AI 工具导航"))
            .exchange()
            .expectStatus().isEqualTo(499)
            .expectBody()
            .jsonPath("$.code").isEqualTo("ai-cancelled");
    }

    @Test
    void postAiMapsUnexpectedErrorTo502() {
        NavAiService service = mock(NavAiService.class);
        when(service.generate(any())).thenReturn(Mono.error(new IllegalStateException("boom")));

        client(service).post().uri("/ai")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(Map.of("prompt", "生成 AI 工具导航"))
            .exchange()
            .expectStatus().isEqualTo(502)
            .expectBody()
            .jsonPath("$.code").isEqualTo("ai-failed");
    }

    @Test
    void postAiRejectsInvalidJsonBodyWith400() {
        NavAiService service = mock(NavAiService.class);

        client(service).post().uri("/ai")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue("not-json")
            .exchange()
            .expectStatus().isBadRequest()
            .expectBody()
            .jsonPath("$.code").isEqualTo("ai-bad-request");
    }

    @Test
    void endpointUsesConsoleApiGroupVersion() {
        NavAiEndpoint endpoint = new NavAiEndpoint(mock(NavAiService.class));
        org.junit.jupiter.api.Assertions.assertEquals(
            new run.halo.app.extension.GroupVersion(NavConsoleEndpoint.GROUP, NavConsoleEndpoint.VERSION),
            endpoint.groupVersion());
    }
}
