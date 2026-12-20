package io.github.eunsio.nav;

import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * 导航配置的读取与保存（基于 Halo 自定义模型 NavConfig，单例对象 metadata.name = default）。
 */
@Service
public class NavConfigService {

    public static final String CONFIG_NAME = "default";
    private static final String API_VERSION = NavConfig.GROUP + "/v1alpha1";
    private static final String KIND = "NavConfig";

    private final ReactiveExtensionClient client;

    public NavConfigService(ReactiveExtensionClient client) {
        this.client = client;
    }

    /**
     * 读取配置；若对象不存在（例如被手动删除）则按默认配置创建一份。
     */
    public Mono<NavConfig> getConfig() {
        return client.fetch(NavConfig.class, CONFIG_NAME).switchIfEmpty(Mono.defer(this::createInitial));
    }

    private Mono<NavConfig> createInitial() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        spec.setRev(1);
        spec.setUpdatedAt(Instant.now().toString());
        return create(spec);
    }

    private Mono<NavConfig> create(NavConfig.Spec spec) {
        NavConfig cfg = new NavConfig();
        cfg.setApiVersion(API_VERSION);
        cfg.setKind(KIND);
        Metadata metadata = new Metadata();
        metadata.setName(CONFIG_NAME);
        cfg.setMetadata(metadata);
        cfg.setSpec(spec);
        return client
            .create(cfg)
            .onErrorResume(e -> client.fetch(NavConfig.class, CONFIG_NAME))
            .switchIfEmpty(Mono.error(new IllegalStateException("初始化导航配置失败")));
    }

    /**
     * 校验并保存配置。带 rev 做乐观锁，过期时抛出 {@link NavConflictException}（携带最新配置）。
     */
    public Mono<NavConfig> save(NavConfig.Spec incoming) {
        return Mono.fromCallable(() -> {
                NavValidator.normalize(incoming);
                return incoming;
            })
            .flatMap(normalized -> getConfig()
                .flatMap(existing -> {
                    NavConfig.Spec current =
                        existing.getSpec() == null ? NavValidator.defaultSpec() : existing.getSpec();
                    long currentRev = current.getRev();
                    if (normalized.getRev() != 0 && normalized.getRev() != currentRev) {
                        return Mono.error(new NavConflictException("配置已被其他页面更新，请刷新后重试", current));
                    }
                    normalized.setRev(currentRev + 1);
                    normalized.setUpdatedAt(Instant.now().toString());
                    existing.setSpec(normalized);
                    return client
                        .update(existing)
                        .onErrorResume(e -> isConflict(e), e -> client
                            .fetch(NavConfig.class, CONFIG_NAME)
                            .flatMap(latest -> Mono.error(new NavConflictException(
                                "配置已被其他页面更新，请刷新后重试",
                                latest.getSpec() == null ? current : latest.getSpec()))));
                }));
    }

    private static boolean isConflict(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof ResponseStatusException rse && rse.getStatusCode().value() == 409) {
                return true;
            }
            String name = t.getClass().getName().toLowerCase();
            if (name.contains("conflict") || name.contains("optimistic") || name.contains("concurrent")) {
                return true;
            }
            if (t == t.getCause()) {
                break;
            }
        }
        return false;
    }
}
