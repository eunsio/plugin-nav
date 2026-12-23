package io.github.eunsio.nav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/**
 * AI 主题生成服务：提示词构造、局部合并、对比度自动修正一次、错误映射与状态分支（桩网关，不依赖真实模型）。
 */
class NavAiThemeServiceTest {

    private static NavConfigService configService() {
        return mock(NavConfigService.class);
    }

    private static NavAiRawResult rawOk(Map<String, Object> output) {
        return new NavAiRawResult(output, List.of(), 100, 60, "STOP");
    }

    private static NavAiRawResult rawOk(Object output) {
        return new NavAiRawResult(output, List.of(), 100, 60, "STOP");
    }

    /** 按顺序返回给定响应并记录每次调用的网关。 */
    private static final class ScriptedGateway implements NavAiGateway {
        final boolean available;

        final Deque<Object> script = new ArrayDeque<>();
        final List<Spec> specs = new ArrayList<>();
        final AtomicInteger calls = new AtomicInteger();

        ScriptedGateway(boolean available, Object... responses) {
            this.available = available;
            for (Object r : responses) {
                script.add(r);
            }
        }

        @Override
        public Mono<Boolean> available() {
            return Mono.just(available);
        }

        @Override
        public Mono<Boolean> modelReady() {
            return Mono.just(true);
        }

        @Override
        public Mono<NavAiRawResult> generateText(Spec spec) {
            calls.incrementAndGet();
            specs.add(spec);
            Object next = script.isEmpty() ? null : script.poll();
            if (next instanceof RuntimeException e) {
                return Mono.error(e);
            }
            if (next instanceof NavAiRawResult r) {
                return Mono.just(r);
            }
            return Mono.error(new IllegalStateException("no scripted response"));
        }
    }

    @Test
    void rejectsShortAndLongThemePrompts() {
        NavAiService service = new NavAiService(configService(), () -> new ScriptedGateway(true, rawOk(Map.of("radius", "lg"))));
        NavAiThemeRequest blank = new NavAiThemeRequest();
        blank.setPrompt("  ");
        StepVerifier.create(service.generateTheme(blank))
            .expectErrorSatisfies(e -> {
                NavAiException nav = (NavAiException) e;
                assertEquals(400, nav.getStatus());
                assertEquals("ai-prompt-invalid", nav.getCode());
            })
            .verify();

        NavAiThemeRequest longReq = new NavAiThemeRequest();
        longReq.setPrompt("很长的描述".repeat(600));
        StepVerifier.create(service.generateTheme(longReq))
            .expectErrorSatisfies(e -> {
                NavAiException nav = (NavAiException) e;
                assertEquals(400, nav.getStatus());
                assertEquals("ai-prompt-too-long", nav.getCode());
            })
            .verify();
    }

    @Test
    void unavailableWithoutGatewayOrFoundation() {
        NavAiThemeRequest req = new NavAiThemeRequest();
        req.setPrompt("改成薄荷绿");
        NavAiService none = new NavAiService(configService(), () -> null);
        StepVerifier.create(none.generateTheme(req))
            .expectErrorSatisfies(e -> {
                assertEquals(503, ((NavAiException) e).getStatus());
                assertEquals("foundation-unavailable", ((NavAiException) e).getCode());
            })
            .verify();

        NavAiService disabled = new NavAiService(configService(),
            () -> new ScriptedGateway(false, rawOk(Map.of("radius", "lg"))));
        StepVerifier.create(disabled.generateTheme(req))
            .expectErrorSatisfies(e -> assertEquals(503, ((NavAiException) e).getStatus()))
            .verify();
    }

    @Test
    void generatesThemeMergingCurrentAndSendingPromptWithHistory() {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("radius", "lg");
        output.put("light", Map.of("accent", "#0f766e", "bgTop", "#f5fdfc"));
        ScriptedGateway gw = new ScriptedGateway(true, rawOk(output));
        NavAiService service = new NavAiService(configService(), () -> gw);

        NavConfig.Theme current = NavValidator.defaultTheme();
        current.setDensity("compact");
        NavAiThemeRequest req = new NavAiThemeRequest();
        req.setPrompt("换成薄荷青，圆角大一点");
        req.setCurrent(current);
        req.setHistory(List.of(new NavAiThemeRequest.Turn("user", "初始需求")));

        StepVerifier.create(service.generateTheme(req))
            .assertNext(result -> {
                NavConfig.Theme t = result.theme();
                assertEquals("lg", t.getRadius());
                assertEquals("compact", t.getDensity(), "当前主题中未被要求的字段保留");
                assertEquals("#0f766e", t.getLight().getAccent());
                assertEquals("custom", t.getPreset());
                assertEquals(3, result.changes().size());
                assertFalse(result.warnings().stream().anyMatch(w -> w.contains("对比度")),
                    "浅色 #0f766e vs #f5fdfc 满足 4.5:1，不应有对比度警告: " + result.warnings());
            })
            .verifyComplete();

        assertEquals(1, gw.calls.get(), "无需修正时只调用一次模型");
        NavAiGateway.Spec spec = gw.specs.get(0);
        assertEquals(NavAiThemePrompts.systemPrompt(), spec.system());
        assertEquals(NavAiThemePrompts.outputSchema(), spec.schema());
        assertEquals(NavAiThemePrompts.MAX_OUTPUT_TOKENS, spec.maxOutputTokens());
        assertTrue(spec.prompt().contains("换成薄荷青，圆角大一点"));
        assertTrue(spec.prompt().contains("\"density\":\"compact\""), "应带上当前主题: " + spec.prompt());
        assertTrue(spec.prompt().contains("初始需求"));
    }

    @Test
    void correctsContrastOnceAndReturnsCorrectedTheme() {
        // 第一次：主色与浅色背景完全同色（对比度 1:1），触发修正
        Map<String, Object> bad = new LinkedHashMap<>();
        bad.put("radius", "lg");
        bad.put("light", Map.of("accent", "#f8fbff", "bgTop", "#f8fbff", "bgBottom", "#e3e9f4"));
        // 第二次修正：只改主色为深蓝，对比度达标
        Map<String, Object> fix = new LinkedHashMap<>();
        fix.put("light", Map.of("accent", "#1e3a8a", "bgTop", "#f8fbff"));
        ScriptedGateway gw = new ScriptedGateway(true, rawOk(bad), rawOk(fix));
        NavAiService service = new NavAiService(configService(), () -> gw);

        NavAiThemeRequest req = new NavAiThemeRequest();
        req.setPrompt("蓝色主题，大圆角");
        StepVerifier.create(service.generateTheme(req))
            .assertNext(result -> {
                assertEquals("lg", result.theme().getRadius());
                assertEquals("#1e3a8a", result.theme().getLight().getAccent());
                assertEquals("#f8fbff", result.theme().getLight().getBgTop());
                assertTrue(result.warnings().isEmpty(), "修正成功后不应有对比度警告: " + result.warnings());
                // 改动清单相对最初主题计算，且不重复
                assertEquals(2, result.changes().size());
                assertTrue(result.changes().stream().anyMatch(c ->
                    c.field().equals("light.accent") && c.from().equals("#3b5bfd") && c.to().equals("#1e3a8a")));
            })
            .verifyComplete();

        assertEquals(2, gw.calls.get(), "对比度不足应自动修正一次");
        NavAiGateway.Spec fixSpec = gw.specs.get(1);
        assertTrue(fixSpec.prompt().contains("可读性问题"));
        assertTrue(fixSpec.prompt().contains("#f8fbff"));
        assertEquals(NavAiThemePrompts.systemPrompt(), fixSpec.system());
    }

    @Test
    void keepsFirstResultAndWarnsWhenCorrectionFails() {
        Map<String, Object> bad = new LinkedHashMap<>();
        bad.put("light", Map.of("accent", "#f8fbff", "bgTop", "#f8fbff"));
        ScriptedGateway gw = new ScriptedGateway(true, rawOk(bad),
            new NavAiException(504, "ai-timeout", "生成超时"));
        NavAiService service = new NavAiService(configService(), () -> gw);

        NavAiThemeRequest req = new NavAiThemeRequest();
        req.setPrompt("极浅配色");
        StepVerifier.create(service.generateTheme(req))
            .assertNext(result -> {
                assertEquals("#f8fbff", result.theme().getLight().getAccent());
                assertTrue(result.warnings().stream().anyMatch(w -> w.contains("未能自动提升配色对比度")));
                assertTrue(result.warnings().stream().anyMatch(w -> w.contains("偏低")));
            })
            .verifyComplete();
        assertEquals(2, gw.calls.get());
    }

    @Test
    void warnsWhenCorrectionStillLowContrast() {
        Map<String, Object> bad = new LinkedHashMap<>();
        bad.put("light", Map.of("accent", "#f8fbff", "bgTop", "#f8fbff"));
        Map<String, Object> still = new LinkedHashMap<>();
        still.put("light", Map.of("accent", "#808a99", "bgTop", "#f8fbff"));
        ScriptedGateway gw = new ScriptedGateway(true, rawOk(bad), rawOk(still));
        NavAiService service = new NavAiService(configService(), () -> gw);

        NavAiThemeRequest req = new NavAiThemeRequest();
        req.setPrompt("极浅配色");
        StepVerifier.create(service.generateTheme(req))
            .assertNext(result -> {
                assertEquals("#808a99", result.theme().getLight().getAccent());
                assertTrue(result.warnings().stream().anyMatch(w -> w.contains("略低")));
                assertFalse(result.warnings().stream().anyMatch(w -> w.contains("未能自动提升")));
            })
            .verifyComplete();
    }

    @Test
    void mapsNoChangeAndGatewayErrors() {
        ScriptedGateway noChange = new ScriptedGateway(true, rawOk(Map.of("radius", "md")));
        NavAiService service = new NavAiService(configService(), () -> noChange);
        NavAiThemeRequest req = new NavAiThemeRequest();
        req.setPrompt("别改任何东西");
        StepVerifier.create(service.generateTheme(req))
            .expectErrorSatisfies(e -> {
                assertEquals(422, ((NavAiException) e).getStatus());
                assertEquals("ai-no-change", ((NavAiException) e).getCode());
            })
            .verify();

        ScriptedGateway timeout = new ScriptedGateway(true, new NavAiException(504, "ai-timeout", "生成超时"));
        NavAiService timedOut = new NavAiService(configService(), () -> timeout);
        StepVerifier.create(timedOut.generateTheme(req))
            .expectErrorSatisfies(e -> {
                assertEquals(504, ((NavAiException) e).getStatus());
                assertEquals("ai-timeout", ((NavAiException) e).getCode());
            })
            .verify();

        ScriptedGateway weird = new ScriptedGateway(true, new IllegalStateException("boom"));
        NavAiService broken = new NavAiService(configService(), () -> weird);
        StepVerifier.create(broken.generateTheme(req))
            .expectErrorSatisfies(e -> {
                assertEquals(502, ((NavAiException) e).getStatus());
                assertEquals("ai-failed", ((NavAiException) e).getCode());
            })
            .verify();
    }

    @Test
    void handlesNullRequestAndNullCurrentTheme() {
        ScriptedGateway gw = new ScriptedGateway(true, rawOk(Map.of("radius", "sm")));
        NavAiService service = new NavAiService(configService(), () -> gw);
        NavAiThemeRequest req = new NavAiThemeRequest();
        req.setPrompt("小圆角");
        req.setCurrent(null);
        AtomicReference<NavAiThemeResult> ref = new AtomicReference<>();
        StepVerifier.create(service.generateTheme(req).doOnNext(ref::set))
            .expectNextCount(1)
            .verifyComplete();
        assertNotNull(ref.get());
        assertEquals("sm", ref.get().theme().getRadius());
        assertEquals("soft", ref.get().theme().getCard(), "当前主题为空时以默认主题为基准");
        assertEquals("system", ref.get().theme().getDefaultMode());
        // null 请求直接当作空提示词 → 400
        StepVerifier.create(service.generateTheme(null))
            .expectErrorSatisfies(e -> assertEquals(400, ((NavAiException) e).getStatus()))
            .verify();
    }
}
