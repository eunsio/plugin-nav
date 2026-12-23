package io.github.eunsio.nav;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import run.halo.app.plugin.extensionpoint.ExtensionGetter;

/**
 * AI 创作服务：可用性检测、提示词构造、调用 AI Foundation（经 {@link NavAiGateway} 隔离）与结果清洗映射。
 * 生成是只读操作，不修改也不保存配置；生成的草稿由前端勾选后再走原有的保存链路。
 */
@Service
public class NavAiService {

    private static final Logger log = LoggerFactory.getLogger(NavAiService.class);

    private static final Duration GENERATION_TIMEOUT = Duration.ofSeconds(120);
    private static final double TEMPERATURE = 0.3;
    private static final int MAX_RETRIES = 1;

    private static final String REASON_NO_FOUNDATION = "未安装或未启用 AI Foundation，请先在应用市场安装并启用「AI Foundation」";
    private static final String REASON_NO_MODEL = "尚未配置默认语言模型，请前往 AI Foundation 设置";

    private final NavConfigService configService;
    private final Supplier<NavAiGateway> gatewaySupplier;
    private volatile NavAiGateway gateway;

    @Autowired
    public NavAiService(NavConfigService configService, ExtensionGetter extensions) {
        this(configService, () -> NavAiGateways.open(extensions));
    }

    /** 测试用：直接注入网关提供者。 */
    NavAiService(NavConfigService configService, Supplier<NavAiGateway> gatewaySupplier) {
        this.configService = configService;
        this.gatewaySupplier = gatewaySupplier;
    }

    /**
     * 检测 AI 创作是否可用。不发起外部模型请求：仅检查扩展是否存在、默认语言模型能否解析。
     */
    public Mono<NavAiStatus> status() {
        return Mono.defer(() -> {
                NavAiGateway gw = gateway();
                if (gw == null) {
                    return Mono.just(NavAiStatus.unavailable(REASON_NO_FOUNDATION));
                }
                return gw.available()
                    .onErrorReturn(false)
                    .flatMap(enabled -> {
                        if (!Boolean.TRUE.equals(enabled)) {
                            return Mono.just(NavAiStatus.unavailable(REASON_NO_FOUNDATION));
                        }
                        return gw.modelReady()
                            .onErrorReturn(false)
                            .map(ready -> Boolean.TRUE.equals(ready)
                                ? NavAiStatus.ok()
                                : NavAiStatus.notReady(REASON_NO_MODEL));
                    });
            })
            .onErrorResume(e -> {
                log.warn("Nav AI status check failed: {}", e.getClass().getSimpleName());
                return Mono.just(NavAiStatus.unavailable(REASON_NO_FOUNDATION));
            });
    }

    /**
     * 根据提示词生成导航草稿并清洗映射。失败时返回 {@link NavAiException}（含中文提示与建议状态码）。
     */
    public Mono<NavAiResult> generate(NavAiRequest request) {
        return Mono.defer(() -> {
            NavAiRequest req = request == null ? new NavAiRequest() : request;
            String prompt = req.getPrompt() == null ? "" : req.getPrompt().trim();
            int promptRunes = NavValidator.runeLength(prompt);
            if (promptRunes < NavAiPrompts.MIN_PROMPT_RUNES) {
                return Mono.error(new NavAiException(
                    HttpStatus.BAD_REQUEST, "ai-prompt-invalid", "请输入需要生成的导航内容描述（至少 "
                        + NavAiPrompts.MIN_PROMPT_RUNES + " 个字）"));
            }
            if (promptRunes > NavAiPrompts.MAX_PROMPT_RUNES) {
                return Mono.error(new NavAiException(
                    HttpStatus.BAD_REQUEST, "ai-prompt-too-long", "描述过长（最多 "
                        + NavAiPrompts.MAX_PROMPT_RUNES + " 字），请精简后重试"));
            }
            String mode = normalizeMode(req.getMode());
            int groupCount = clamp(req.getGroupCount(), NavAiPrompts.MIN_GROUP_COUNT,
                NavAiPrompts.MAX_GROUP_COUNT, NavAiPrompts.DEFAULT_GROUP_COUNT);
            int itemsPerGroup = clamp(req.getItemsPerGroup(), NavAiPrompts.MIN_ITEMS_PER_GROUP,
                NavAiPrompts.MAX_ITEMS_PER_GROUP, NavAiPrompts.DEFAULT_ITEMS_PER_GROUP);

            NavAiGateway gw = gateway();
            if (gw == null) {
                return Mono.error(NavAiException.unavailable());
            }
            return gw.available()
                .onErrorReturn(false)
                .flatMap(enabled -> {
                    if (!Boolean.TRUE.equals(enabled)) {
                        return Mono.error(NavAiException.unavailable());
                    }
                    return existingGroupNames()
                        .map(names -> new NavAiGateway.Spec(
                            NavAiPrompts.systemPrompt(),
                            NavAiPrompts.userPrompt(prompt, groupCount, itemsPerGroup, mode, names),
                            NavAiPrompts.outputSchema(),
                            TEMPERATURE,
                            NavAiPrompts.maxOutputTokens(groupCount, itemsPerGroup),
                            MAX_RETRIES,
                            GENERATION_TIMEOUT))
                        .flatMap(spec -> gw.generateText(spec))
                        .map(NavAiMapper::map)
                        .doOnSuccess(result -> log.info(
                            "Nav AI generated: groups={} items={} dropped={} duplicates={} finishReason={} inputTokens={} outputTokens={}",
                            result.stats().groups(), result.stats().items(), result.stats().dropped(),
                            result.stats().duplicates(), result.finishReason(),
                            result.usage().inputTokens(), result.usage().outputTokens()))
                        .onErrorMap(NavAiService::asNavAiException);
                });
        });
    }

    /** 读取现有分类名（≤30 个）仅用于提示词去重；读取失败不影响生成。 */
    private Mono<List<String>> existingGroupNames() {
        return configService.getConfig()
            .map(cfg -> {
                List<String> names = new ArrayList<>();
                if (cfg.getSpec() != null && cfg.getSpec().getGroups() != null) {
                    for (NavConfig.Group g : cfg.getSpec().getGroups()) {
                        if (g != null && g.getName() != null && !g.getName().isBlank()) {
                            names.add(g.getName().trim());
                        }
                    }
                }
                return names;
            })
            .onErrorReturn(List.of());
    }

    private NavAiGateway gateway() {
        NavAiGateway gw = gateway;
        if (gw != null) {
            return gw;
        }
        try {
            gw = gatewaySupplier.get();
        } catch (Exception | LinkageError e) {
            gw = null;
        }
        if (gw != null) {
            gateway = gw;
        }
        return gw;
    }

    static String normalizeMode(String mode) {
        String m = mode == null ? "" : mode.trim().toLowerCase(Locale.ROOT);
        if (NavAiRequest.MODE_MERGE.equals(m)) {
            return NavAiRequest.MODE_MERGE;
        }
        if (NavAiRequest.MODE_REPLACE.equals(m)) {
            return NavAiRequest.MODE_REPLACE;
        }
        return NavAiRequest.MODE_APPEND;
    }

    private static int clamp(int value, int min, int max, int fallback) {
        if (value <= 0) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }

    private static Throwable asNavAiException(Throwable error) {
        return error instanceof NavAiException ? error : new NavAiException(
            HttpStatus.BAD_GATEWAY, "ai-failed", "模型服务调用失败，请稍后重试或查看 AI Foundation 日志");
    }
}
