package io.github.eunsio.nav;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import reactor.core.Exceptions;
import reactor.core.publisher.Mono;
import run.halo.aifoundation.AiModelService;
import run.halo.aifoundation.chat.FinishReason;
import run.halo.aifoundation.chat.GenerateTextRequest;
import run.halo.aifoundation.chat.GenerateTextResult;
import run.halo.aifoundation.chat.GenerationTimeouts;
import run.halo.aifoundation.chat.GenerationWarning;
import run.halo.aifoundation.chat.LanguageModel;
import run.halo.aifoundation.chat.LanguageModelUsage;
import run.halo.aifoundation.control.CancellationSource;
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
import run.halo.aifoundation.exception.UnsupportedModelCapabilityException;
import run.halo.aifoundation.schema.OutputSpec;
import run.halo.app.plugin.extensionpoint.ExtensionGetter;

/**
 * {@link NavAiGateway} 的真实实现：唯一直接引用 run.halo.aifoundation.* 类型的类。
 * 仅在检测到 AI Foundation 的 AiModelService 类可加载后，由 {@link NavAiGateways} 反射创建，
 * 因此 AI Foundation 未安装/未启用时本类不会被加载，不会影响插件启动与其它功能。
 * 任何异常在这里映射为带中文可操作提示的 {@link NavAiException}；日志不记录提示词与模型原始输出。
 */
public final class NavAiBridge implements NavAiGateway {

    private static final Logger log = LoggerFactory.getLogger(NavAiBridge.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ExtensionGetter extensions;

    public NavAiBridge(ExtensionGetter extensions) {
        this.extensions = extensions;
    }

    @Override
    public Mono<Boolean> available() {
        return Mono.defer(() -> extensions.getEnabledExtension(AiModelService.class))
            .hasElement()
            .onErrorReturn(false);
    }

    @Override
    public Mono<Boolean> modelReady() {
        return Mono.defer(() -> extensions.getEnabledExtension(AiModelService.class))
            .flatMap(AiModelService::languageModel)
            .hasElement()
            .onErrorReturn(false);
    }

    @Override
    public Mono<NavAiRawResult> generateText(Spec spec) {
        return Mono.defer(() -> {
                CancellationSource cancellation = new CancellationSource();
                GenerateTextRequest request = GenerateTextRequest.builder()
                    .system(spec.system())
                    .prompt(spec.prompt())
                    .output(OutputSpec.object(spec.schema()))
                    .temperature(spec.temperature())
                    .maxOutputTokens(spec.maxOutputTokens())
                    .maxRetries(spec.maxRetries())
                    .timeouts(GenerationTimeouts.total(spec.timeout()))
                    .cancellationToken(cancellation.token())
                    .build();
                return extensions.getEnabledExtension(AiModelService.class)
                    .switchIfEmpty(Mono.error(NavAiException.unavailable()))
                    .flatMap(AiModelService::languageModel)
                    .flatMap((LanguageModel model) -> model.generateText(request))
                    .map(NavAiBridge::toRaw)
                    .timeout(spec.timeout().plusSeconds(5))
                    .doOnCancel(cancellation::cancel);
            })
            .onErrorMap(NavAiBridge::mapError);
    }

    private static NavAiRawResult toRaw(GenerateTextResult result) {
        Object output = result.getOutput();
        if (output == null) {
            output = parseJson(result.getOutputText());
        }
        List<String> warnings = new ArrayList<>();
        List<GenerationWarning> rawWarnings = result.getWarnings();
        if (rawWarnings != null) {
            for (GenerationWarning w : rawWarnings) {
                if (w != null && w.getCode() != null && !w.getCode().isBlank()) {
                    warnings.add(w.getCode());
                }
            }
        }
        LanguageModelUsage usage = result.getUsage() != null ? result.getUsage() : result.getTotalUsage();
        int inputTokens = usage != null && usage.getInputTokens() != null ? Math.max(0, usage.getInputTokens()) : 0;
        int outputTokens = usage != null && usage.getOutputTokens() != null ? Math.max(0, usage.getOutputTokens()) : 0;
        FinishReason finishReason = result.getFinishReason();
        String reason = finishReason == null ? "UNKNOWN" : finishReason.name();
        return new NavAiRawResult(output, warnings, inputTokens, outputTokens, reason);
    }

    private static Object parseJson(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String t = text.trim();
        if (t.startsWith("```")) {
            int firstLine = t.indexOf('\n');
            int closing = t.lastIndexOf("```");
            if (firstLine > 0 && closing > firstLine) {
                t = t.substring(firstLine + 1, closing).trim();
            }
        }
        try {
            return MAPPER.readValue(t, new TypeReference<Object>() {});
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 异常 → 中文可操作提示映射（见需求文档 FR4 失败映射表）。只记录异常类型与安全字段，不记录提示词/输出原文。
     */
    static Throwable mapError(Throwable error) {
        Throwable e = Exceptions.unwrap(error);
        if (e instanceof NavAiException nav) {
            return nav;
        }
        NavAiException mapped;
        if (e instanceof AiGenerationCancelledException) {
            mapped = NavAiException.cancelled();
        } else if (e instanceof DefaultModelNotConfiguredException) {
            mapped = new NavAiException(
                HttpStatus.BAD_REQUEST,
                "ai-model-not-configured",
                "AI Foundation 尚未配置默认语言模型，请前往 AI Foundation 设置");
        } else if (e instanceof ModelNotFoundException
            || e instanceof ModelDisabledException
            || e instanceof ProviderDisabledException) {
            mapped = new NavAiException(
                HttpStatus.BAD_REQUEST,
                "ai-model-unavailable",
                "默认模型或其供应商不可用（已停用/已删除），请检查 AI Foundation 配置");
        } else if (e instanceof UnsupportedModelCapabilityException) {
            mapped = new NavAiException(
                HttpStatus.BAD_REQUEST,
                "ai-unsupported",
                "当前模型不支持结构化输出，请在 AI Foundation 中为默认模型选择支持结构化输出的语言模型");
        } else if (e instanceof StructuredOutputTerminationException termination) {
            FinishReason reason = termination.getFinishReason();
            if (reason == FinishReason.LENGTH) {
                mapped = new NavAiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "ai-output-truncated",
                    "模型输出被长度上限截断，请减少生成数量后重试，或更换输出上限更大的模型");
            } else {
                mapped = new NavAiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "ai-invalid-output",
                    "模型返回的数据不符合要求，请重试；若持续失败请简化描述或更换模型");
            }
            log.warn("Nav AI structured output terminated: finishReason={} validationPath={}",
                reason == null ? "UNKNOWN" : reason.name(), termination.getValidationPath());
        } else if (e instanceof StructuredOutputValidationException validation) {
            mapped = new NavAiException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "ai-invalid-output",
                "模型返回的数据不符合要求，请重试；若持续失败请简化描述或更换模型");
            log.warn("Nav AI structured output invalid: validationPath={} outputType={}",
                validation.getValidationPath(), validation.getOutputType());
        } else if (e instanceof StructuredOutputSchemaException schema) {
            mapped = new NavAiException(
                HttpStatus.BAD_REQUEST,
                "ai-unsupported",
                "当前模型或供应商不支持该结构化输出格式，请更换支持结构化输出的语言模型");
            log.warn("Nav AI structured output schema rejected: validationPath={} outputType={}",
                schema.getValidationPath(), schema.getOutputType());
        } else if (e instanceof AiGenerationTimeoutException || e instanceof TimeoutException) {
            mapped = new NavAiException(
                HttpStatus.GATEWAY_TIMEOUT,
                "ai-timeout",
                "生成超时，请稍后重试或减少生成数量");
        } else if (e instanceof ProviderApiException provider) {
            mapped = new NavAiException(
                HttpStatus.BAD_GATEWAY,
                "ai-provider-error",
                "模型服务调用失败，请稍后重试或查看 AI Foundation 日志");
            log.warn("Nav AI provider API error: providerType={} httpStatus={}",
                provider.getProviderType(), provider.getStatusCode());
        } else {
            mapped = new NavAiException(
                HttpStatus.BAD_GATEWAY,
                "ai-failed",
                "模型服务调用失败，请稍后重试或查看 AI Foundation 日志");
        }
        log.warn("Nav AI generation failed: type={} code={} httpStatus={}",
            e.getClass().getSimpleName(), mapped.getCode(), mapped.getStatus());
        return mapped;
    }
}
