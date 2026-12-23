package io.github.eunsio.nav;

import java.util.List;

/**
 * 从 AI Foundation 的 GenerateTextResult 抽取出的纯数据，避免清洗/映射代码直接依赖 AI Foundation 类型。
 *
 * @param output 模型输出的结构化对象（通常是 Map），已尝试把 JSON 文本解析为对象
 * @param warnings AI Foundation 返回的警告码（如 structured-output-prompt-guidance）
 * @param inputTokens 输入 token 数（未知时为 0）
 * @param outputTokens 输出 token 数（未知时为 0）
 * @param finishReason 结束原因（STOP / LENGTH / ...）
 */
record NavAiRawResult(
    Object output,
    List<String> warnings,
    int inputTokens,
    int outputTokens,
    String finishReason
) {}
