package io.github.eunsio.nav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import run.halo.aifoundation.AiModelService;
import run.halo.aifoundation.chat.FinishReason;
import run.halo.aifoundation.chat.GenerateTextRequest;
import run.halo.aifoundation.chat.GenerateTextResult;
import run.halo.aifoundation.chat.GenerationWarning;
import run.halo.aifoundation.chat.LanguageModel;
import run.halo.aifoundation.chat.LanguageModelUsage;
import run.halo.aifoundation.exception.AiGenerationCancelledException;
import run.halo.aifoundation.exception.AiGenerationTimeoutException;
import run.halo.aifoundation.exception.DefaultModelNotConfiguredException;
import run.halo.aifoundation.exception.ModelDisabledException;
import run.halo.aifoundation.exception.ModelNotFoundException;
import run.halo.aifoundation.exception.ProviderApiException;
import run.halo.aifoundation.exception.ProviderDisabledException;
import run.halo.aifoundation.exception.StructuredOutputSchemaException;
import run.halo.aifoundation.exception.StructuredOutputTerminationException;
import run.halo.aifoundation.exception.StructuredOutputValidationException;
import run.halo.aifoundation.schema.OutputType;
import run.halo.app.plugin.extensionpoint.ExtensionGetter;

/**
 * 用桩 LanguageModel 覆盖 NavAiBridge 的调用、结果抽取与异常映射（不依赖真实模型）。
 */
class NavAiBridgeTest {

    private static final NavAiGateway.Spec SPEC = new NavAiGateway.Spec(
        "system", "prompt", NavAiPrompts.outputSchema(), 0.3, 2048, 1, Duration.ofSeconds(30));

    private static NavAiBridge bridgeWith(LanguageModel model) {
        ExtensionGetter getter = mock(ExtensionGetter.class);
        AiModelService service = mock(AiModelService.class);
        Mockito.<Mono<AiModelService>>when(getter.getEnabledExtension(AiModelService.class))
            .thenReturn(Mono.just(service));
        when(service.languageModel()).thenReturn(Mono.just(model));
        return new NavAiBridge(getter);
    }

    private static NavAiBridge bridgeWithGeneration(Mono<GenerateTextResult> result) {
        LanguageModel model = new LanguageModel() {
            @Override
            public Mono<GenerateTextResult> generateText(String prompt) {
                return result;
            }

            @Override
            public Mono<GenerateTextResult> generateText(GenerateTextRequest request) {
                return result;
            }

            @Override
            public run.halo.aifoundation.chat.StreamTextResult streamText(GenerateTextRequest request) {
                throw new UnsupportedOperationException();
            }
        };
        return bridgeWith(model);
    }

    @Test
    void availableAndModelReadyReflectExtensionState() {
        LanguageModel model = mock(LanguageModel.class);
        NavAiBridge bridge = bridgeWith(model);
        StepVerifier.create(bridge.available()).expectNext(true).verifyComplete();
        StepVerifier.create(bridge.modelReady()).expectNext(true).verifyComplete();

        ExtensionGetter empty = mock(ExtensionGetter.class);
        Mockito.<Mono<AiModelService>>when(empty.getEnabledExtension(AiModelService.class))
            .thenReturn(Mono.empty());
        NavAiBridge none = new NavAiBridge(empty);
        StepVerifier.create(none.available()).expectNext(false).verifyComplete();
        StepVerifier.create(none.modelReady()).expectNext(false).verifyComplete();

        ExtensionGetter failing = mock(ExtensionGetter.class);
        Mockito.<Mono<AiModelService>>when(failing.getEnabledExtension(AiModelService.class))
            .thenReturn(Mono.error(new LinkageError("simulated missing class")));
        NavAiBridge broken = new NavAiBridge(failing);
        StepVerifier.create(broken.available()).expectNext(false).verifyComplete();
    }

    @Test
    void generateTextReturnsStructuredOutputUsageWarningsAndFinishReason() {
        Map<String, Object> output = Map.of("groups", List.of());
        GenerateTextResult result = GenerateTextResult.builder()
            .output(output)
            .outputText("{\"groups\":[]}")
            .finishReason(FinishReason.STOP)
            .usage(LanguageModelUsage.builder().inputTokens(123).outputTokens(456).build())
            .warnings(List.of(GenerationWarning.builder().code("structured-output-prompt-guidance").build()))
            .build();
        NavAiBridge bridge = bridgeWithGeneration(Mono.just(result));

        StepVerifier.create(bridge.generateText(SPEC))
            .assertNext(raw -> {
                assertEquals(output, raw.output());
                assertEquals("STOP", raw.finishReason());
                assertEquals(123, raw.inputTokens());
                assertEquals(456, raw.outputTokens());
                assertEquals(List.of("structured-output-prompt-guidance"), raw.warnings());
            })
            .verifyComplete();
    }

    @Test
    void generateTextFallsBackToParsingOutputTextWhenOutputMissing() {
        GenerateTextResult result = GenerateTextResult.builder()
            .outputText("```json\n{\"groups\":[{\"name\":\"开发\",\"items\":[]}]}\n```")
            .finishReason(FinishReason.STOP)
            .build();
        NavAiBridge bridge = bridgeWithGeneration(Mono.just(result));

        StepVerifier.create(bridge.generateText(SPEC))
            .assertNext(raw -> assertTrue(raw.output() instanceof Map<?, ?>,
                "output 为空时应尝试解析 outputText: " + raw.output()))
            .verifyComplete();
    }

    @Test
    void mapsExpectedExceptionsToChineseMessagesAndStatus() {
        assertMapped(Mono.error(new DefaultModelNotConfiguredException("no default")), 400, "ai-model-not-configured");
        assertMapped(Mono.error(new ModelNotFoundException("missing")), 400, "ai-model-unavailable");
        assertMapped(Mono.error(new ModelDisabledException("disabled")), 400, "ai-model-unavailable");
        assertMapped(Mono.error(new ProviderDisabledException("provider off")), 400, "ai-model-unavailable");
        assertMapped(Mono.error(new StructuredOutputValidationException("invalid")), 422, "ai-invalid-output");
        assertMapped(Mono.error(new StructuredOutputSchemaException("bad schema", OutputType.OBJECT, "$")),
            400, "ai-unsupported");
        assertMapped(Mono.error(new AiGenerationTimeoutException("t", "step")), 504, "ai-timeout");
        assertMapped(Mono.error(new TimeoutException("reactor timeout")), 504, "ai-timeout");
        assertMapped(Mono.error(new ProviderApiException("openai", 500, "boom")), 502, "ai-provider-error");
        assertMapped(Mono.error(new IllegalStateException("unexpected")), 502, "ai-failed");
        assertMapped(Mono.error(new AiGenerationCancelledException("cancelled")), 499, "ai-cancelled");
    }

    @Test
    void mapsLengthTerminationToTruncatedHint() {
        StructuredOutputTerminationException ex = new StructuredOutputTerminationException(
            "truncated", null, OutputType.OBJECT, "{", "$.groups", 0,
            null, null, FinishReason.LENGTH, "length");
        Throwable mapped = NavAiBridge.mapError(ex);
        assertTrue(mapped instanceof NavAiException);
        NavAiException nav = (NavAiException) mapped;
        assertEquals(422, nav.getStatus());
        assertEquals("ai-output-truncated", nav.getCode());
        assertTrue(nav.getMessage().contains("减少生成数量"));
    }

    @Test
    void mapsNonLengthTerminationToInvalidOutput() {
        StructuredOutputTerminationException ex = new StructuredOutputTerminationException(
            "terminated", null, OutputType.OBJECT, "{}", "$", 0,
            null, null, FinishReason.CONTENT_FILTER, "content_filter");
        NavAiException nav = (NavAiException) NavAiBridge.mapError(ex);
        assertEquals(422, nav.getStatus());
        assertEquals("ai-invalid-output", nav.getCode());
    }

    @Test
    void missingAiModelServiceClassDegradesToUnavailableAtGeneration() {
        ExtensionGetter getter = mock(ExtensionGetter.class);
        Mockito.<Mono<AiModelService>>when(getter.getEnabledExtension(AiModelService.class))
            .thenReturn(Mono.empty());
        NavAiBridge bridge = new NavAiBridge(getter);
        StepVerifier.create(bridge.generateText(SPEC))
            .expectErrorSatisfies(e -> {
                assertTrue(e instanceof NavAiException);
                NavAiException nav = (NavAiException) e;
                assertEquals(503, nav.getStatus());
                assertEquals("foundation-unavailable", nav.getCode());
            })
            .verify();
    }

    private static void assertMapped(Mono<GenerateTextResult> error, int status, String code) {
        NavAiBridge bridge = bridgeWithGeneration(error);
        StepVerifier.create(bridge.generateText(SPEC))
            .expectErrorSatisfies(e -> {
                assertTrue(e instanceof NavAiException, "应映射为 NavAiException: " + e);
                NavAiException nav = (NavAiException) e;
                assertEquals(status, nav.getStatus());
                assertEquals(code, nav.getCode());
                assertTrue(nav.getMessage() != null && !nav.getMessage().isBlank());
            })
            .verify();
    }

    @Test
    void gatewaysReturnsNullWhenFoundationClassMissing() {
        // 用只包含 JDK 类的隔离类加载器模拟「AI Foundation 未安装」
        ClassLoader isolated = new ClassLoader(null) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.startsWith("run.halo.aifoundation.")) {
                    throw new ClassNotFoundException(name);
                }
                return ClassLoader.getPlatformClassLoader().loadClass(name);
            }
        };
        assertNull(NavAiGateways.open(mock(ExtensionGetter.class), isolated));
    }

    @Test
    void gatewaysReflectivelyBuildsBridgeWhenFoundationPresent() {
        ExtensionGetter getter = mock(ExtensionGetter.class);
        NavAiGateway gateway = NavAiGateways.open(getter, NavAiGateways.class.getClassLoader());
        assertTrue(gateway instanceof NavAiBridge, "测试类路径有 aifoundation api，应能反射创建 NavAiBridge");
    }
}
