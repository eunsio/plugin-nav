package io.github.eunsio.nav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class NavAiServiceTest {

    private static NavConfigService configServiceWith(String... groupNames) {
        NavConfigService service = mock(NavConfigService.class);
        NavConfig cfg = new NavConfig();
        NavConfig.Spec spec = new NavConfig.Spec();
        List<NavConfig.Group> groups = new ArrayList<>();
        for (String name : groupNames) {
            NavConfig.Group g = new NavConfig.Group();
            g.setName(name);
            groups.add(g);
        }
        spec.setGroups(groups);
        cfg.setSpec(spec);
        when(service.getConfig()).thenReturn(Mono.just(cfg));
        return service;
    }

    private static NavAiGateway gateway(boolean available, boolean modelReady, NavAiRawResult raw) {
        return new NavAiGateway() {
            @Override
            public Mono<Boolean> available() {
                return Mono.just(available);
            }

            @Override
            public Mono<Boolean> modelReady() {
                return Mono.just(modelReady);
            }

            @Override
            public Mono<NavAiRawResult> generateText(Spec spec) {
                return Mono.just(raw);
            }
        };
    }

    private static NavAiRawResult rawOk() {
        Map<String, Object> group = Map.of(
            "name", "AI 工具",
            "items", List.of(Map.of("name", "ChatGPT", "url", "https://chatgpt.com")));
        return new NavAiRawResult(Map.of("groups", List.of(group)), List.of(), 10, 20, "STOP");
    }

    @Test
    void statusReportsUnavailableWithoutGateway() {
        NavAiService service = new NavAiService(configServiceWith(), () -> null);
        StepVerifier.create(service.status())
            .assertNext(s -> {
                assertEquals(false, s.available());
                assertEquals(false, s.foundationEnabled());
                assertEquals(false, s.modelReady());
                assertTrue(s.reason().contains("AI Foundation"));
            })
            .verifyComplete();
    }

    @Test
    void statusReportsUnavailableWhenFoundationDisabled() {
        NavAiService service = new NavAiService(configServiceWith(),
            () -> gateway(false, false, rawOk()));
        StepVerifier.create(service.status())
            .assertNext(s -> {
                assertEquals(false, s.available());
                assertEquals(false, s.foundationEnabled());
                assertEquals(false, s.modelReady());
            })
            .verifyComplete();
    }

    @Test
    void statusReportsNotReadyWhenModelMissing() {
        NavAiService service = new NavAiService(configServiceWith(),
            () -> gateway(true, false, rawOk()));
        StepVerifier.create(service.status())
            .assertNext(s -> {
                assertEquals(false, s.available());
                assertEquals(true, s.foundationEnabled());
                assertEquals(false, s.modelReady());
                assertTrue(s.reason().contains("默认语言模型"));
            })
            .verifyComplete();
    }

    @Test
    void statusReportsOkWhenEverythingReady() {
        NavAiService service = new NavAiService(configServiceWith(),
            () -> gateway(true, true, rawOk()));
        StepVerifier.create(service.status())
            .assertNext(s -> {
                assertEquals(true, s.available());
                assertEquals(true, s.foundationEnabled());
                assertEquals(true, s.modelReady());
                assertEquals("", s.reason());
            })
            .verifyComplete();
    }

    @Test
    void statusDegradesWhenSupplierThrowsLinkageError() {
        NavAiService service = new NavAiService(configServiceWith(), () -> {
            throw new NoClassDefFoundError("run/halo/aifoundation/AiModelService");
        });
        StepVerifier.create(service.status())
            .assertNext(s -> {
                assertEquals(false, s.available());
                assertTrue(s.reason().contains("AI Foundation"));
            })
            .verifyComplete();
    }

    @Test
    void generateRejectsShortAndLongPrompts() {
        NavAiService service = new NavAiService(configServiceWith(), () -> gateway(true, true, rawOk()));
        NavAiRequest shortReq = new NavAiRequest();
        shortReq.setPrompt("  ");
        StepVerifier.create(service.generate(shortReq))
            .expectErrorSatisfies(e -> {
                assertTrue(e instanceof NavAiException);
                assertEquals(400, ((NavAiException) e).getStatus());
                assertEquals("ai-prompt-invalid", ((NavAiException) e).getCode());
            })
            .verify();

        NavAiRequest longReq = new NavAiRequest();
        longReq.setPrompt("很长的描述".repeat(600));
        StepVerifier.create(service.generate(longReq))
            .expectErrorSatisfies(e -> {
                assertEquals(400, ((NavAiException) e).getStatus());
                assertEquals("ai-prompt-too-long", ((NavAiException) e).getCode());
            })
            .verify();
    }

    @Test
    void generateFailsUnavailableWithoutGatewayOrFoundation() {
        NavAiRequest req = new NavAiRequest();
        req.setPrompt("生成常用办公网站");

        NavAiService noGateway = new NavAiService(configServiceWith(), () -> null);
        StepVerifier.create(noGateway.generate(req))
            .expectErrorSatisfies(e -> assertEquals(503, ((NavAiException) e).getStatus()))
            .verify();

        NavAiService disabled = new NavAiService(configServiceWith(), () -> gateway(false, false, rawOk()));
        StepVerifier.create(disabled.generate(req))
            .expectErrorSatisfies(e -> {
                assertEquals(503, ((NavAiException) e).getStatus());
                assertEquals("foundation-unavailable", ((NavAiException) e).getCode());
            })
            .verify();
    }

    @Test
    void generateBuildsPromptWithCountsAndExistingNamesAndMapsResult() {
        AtomicReference<NavAiGateway.Spec> sent = new AtomicReference<>();
        NavAiGateway gw = new NavAiGateway() {
            @Override
            public Mono<Boolean> available() {
                return Mono.just(true);
            }

            @Override
            public Mono<Boolean> modelReady() {
                return Mono.just(true);
            }

            @Override
            public Mono<NavAiRawResult> generateText(Spec spec) {
                sent.set(spec);
                return Mono.just(rawOk());
            }
        };
        NavAiService service = new NavAiService(configServiceWith("开发", "影音"), () -> gw);

        NavAiRequest req = new NavAiRequest();
        req.setPrompt("生成一批 AI 工具网站");
        req.setMode("merge");
        req.setGroupCount(4);
        req.setItemsPerGroup(10);

        StepVerifier.create(service.generate(req))
            .assertNext(result -> {
                assertNotNull(result);
                assertEquals(1, result.stats().groups());
                assertEquals(1, result.stats().items());
                assertEquals("AI 工具", result.groups().get(0).getName());
            })
            .verifyComplete();

        NavAiGateway.Spec spec = sent.get();
        assertNotNull(spec);
        assertEquals(NavAiPrompts.systemPrompt(), spec.system());
        assertTrue(spec.prompt().contains("生成一批 AI 工具网站"));
        assertTrue(spec.prompt().contains("4 个分类"));
        assertTrue(spec.prompt().contains("10 个站点"));
        assertTrue(spec.prompt().contains("开发、影音"));
        assertEquals(NavAiPrompts.outputSchema(), spec.schema());
        assertTrue(spec.maxOutputTokens() >= 1024);
        assertEquals(0.3, spec.temperature(), 0.0001);
    }

    @Test
    void generateClampsOutOfRangeCountsAndNormalizesModeAndDefaults() {
        AtomicReference<NavAiGateway.Spec> sent = new AtomicReference<>();
        NavAiGateway gw = new NavAiGateway() {
            @Override
            public Mono<Boolean> available() {
                return Mono.just(true);
            }

            @Override
            public Mono<Boolean> modelReady() {
                return Mono.just(true);
            }

            @Override
            public Mono<NavAiRawResult> generateText(Spec spec) {
                sent.set(spec);
                return Mono.just(rawOk());
            }
        };
        NavAiService service = new NavAiService(configServiceWith(), () -> gw);
        NavAiRequest req = new NavAiRequest();
        req.setPrompt("生成常用网站");
        req.setMode("unknown-mode");
        req.setGroupCount(99);
        req.setItemsPerGroup(-3);

        StepVerifier.create(service.generate(req)).expectNextCount(1).verifyComplete();
        NavAiGateway.Spec spec = sent.get();
        assertTrue(spec.prompt().contains("12 个分类"), "分类数应被钳制到上限 12: " + spec.prompt());
        assertTrue(spec.prompt().contains("8 个站点"), "非法站点数应回退到默认 8: " + spec.prompt());
        assertTrue(spec.prompt().contains("追加到现有导航"), "未知模式应回退到追加: " + spec.prompt());
    }

    @Test
    void generatePropagatesGatewayErrorAndMapsUnexpectedToBadGateway() {
        NavAiGateway errorGw = new NavAiGateway() {
            @Override
            public Mono<Boolean> available() {
                return Mono.just(true);
            }

            @Override
            public Mono<Boolean> modelReady() {
                return Mono.just(true);
            }

            @Override
            public Mono<NavAiRawResult> generateText(Spec spec) {
                return Mono.error(new NavAiException(504, "ai-timeout", "生成超时，请稍后重试或减少生成数量"));
            }
        };
        NavAiService service = new NavAiService(configServiceWith(), () -> errorGw);
        NavAiRequest req = new NavAiRequest();
        req.setPrompt("生成常用网站");
        StepVerifier.create(service.generate(req))
            .expectErrorSatisfies(e -> {
                assertEquals(504, ((NavAiException) e).getStatus());
                assertEquals("ai-timeout", ((NavAiException) e).getCode());
            })
            .verify();

        NavAiGateway weirdGw = new NavAiGateway() {
            @Override
            public Mono<Boolean> available() {
                return Mono.just(true);
            }

            @Override
            public Mono<Boolean> modelReady() {
                return Mono.just(true);
            }

            @Override
            public Mono<NavAiRawResult> generateText(Spec spec) {
                return Mono.error(new IllegalStateException("boom"));
            }
        };
        NavAiService weird = new NavAiService(configServiceWith(), () -> weirdGw);
        StepVerifier.create(weird.generate(req))
            .expectErrorSatisfies(e -> {
                assertEquals(502, ((NavAiException) e).getStatus());
                assertEquals("ai-failed", ((NavAiException) e).getCode());
            })
            .verify();
    }

    @Test
    void generateStillWorksWhenExistingConfigReadFails() {
        NavConfigService failing = mock(NavConfigService.class);
        when(failing.getConfig()).thenReturn(Mono.error(new IllegalStateException("db down")));
        NavAiService service = new NavAiService(failing, () -> gateway(true, true, rawOk()));
        NavAiRequest req = new NavAiRequest();
        req.setPrompt("生成常用网站");
        StepVerifier.create(service.generate(req)).expectNextCount(1).verifyComplete();
    }

    @Test
    void normalizeModeFallsBackToAppend() {
        assertEquals("merge", NavAiService.normalizeMode(" MERGE "));
        assertEquals("replace", NavAiService.normalizeMode("replace"));
        assertEquals("append", NavAiService.normalizeMode(null));
        assertEquals("append", NavAiService.normalizeMode("whatever"));
    }
}
