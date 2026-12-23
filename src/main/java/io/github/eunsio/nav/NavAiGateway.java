package io.github.eunsio.nav;

import java.time.Duration;
import java.util.Map;
import reactor.core.publisher.Mono;

/**
 * 插件自有的 AI 能力接口：隔离 AI Foundation 的可选依赖。
 * 唯一实现 {@link NavAiBridge} 才直接引用 run.halo.aifoundation.* 类型，由 NavAiService 反射式按需创建；
 * 测试可注入桩实现，无需真实模型。
 */
interface NavAiGateway {

    /** AI Foundation 是否已安装并启用（AiModelService 扩展是否存在）。 */
    Mono<Boolean> available();

    /** 是否解析到默认语言模型（不发起外部请求）。 */
    Mono<Boolean> modelReady();

    /** 发起一次结构化文本生成，返回纯数据结果；可预期错误映射为 {@link NavAiException}。 */
    Mono<NavAiRawResult> generateText(Spec spec);

    /**
     * 一次生成调用的参数（与 AI Foundation 类型无关）。
     *
     * @param system 系统提示词
     * @param prompt 用户提示词
     * @param schema 输出 JSON Schema（Map 形式）
     * @param temperature 采样温度
     * @param maxOutputTokens 输出 token 上限
     * @param maxRetries AI Foundation 层重试次数
     * @param timeout 整次生成超时
     */
    record Spec(
        String system,
        String prompt,
        Map<String, Object> schema,
        double temperature,
        int maxOutputTokens,
        int maxRetries,
        Duration timeout
    ) {}
}
