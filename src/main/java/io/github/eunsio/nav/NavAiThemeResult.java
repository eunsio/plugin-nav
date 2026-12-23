package io.github.eunsio.nav;

import java.util.List;

/**
 * POST /ai-theme 的响应：合并并清洗后的完整主题、逐项改动清单、警告与用量。
 * 只返回数据，不写库；后台拿到后应用到本地草稿并刷新实时预览，仍需点底部「保存」才会生效。
 */
public record NavAiThemeResult(
    NavConfig.Theme theme,
    List<Change> changes,
    List<String> warnings,
    Usage usage,
    String finishReason
) {

    /**
     * 单项改动（用于后台展示「浅色主色 #3b5bfd → #e11d48」）。
     *
     * @param field 字段路径，如 light.accent / radius
     * @param label 字段中文名，如 浅色主色 / 圆角
     * @param from 改动前（已格式化为展示文案）
     * @param to 改动后（已格式化为展示文案）
     */
    public record Change(String field, String label, String from, String to) {}

    public record Usage(int inputTokens, int outputTokens) {}
}
