package io.github.eunsio.nav;

import java.util.List;

/**
 * POST /ai 的响应：清洗后的导航草稿（分类 + 站点，带后端生成的 id）与本次生成的统计信息。
 * 草稿只存在于内存，不写库；管理员在后台预览、勾选后点「应用到站点」再走原有保存链路。
 */
public record NavAiResult(
    List<NavConfig.Group> groups,
    Stats stats,
    List<Dropped> dropped,
    List<String> warnings,
    Usage usage,
    String finishReason
) {

    public record Stats(int groups, int items, int dropped, int duplicates) {}

    public record Dropped(String name, String url, String reason) {}

    public record Usage(int inputTokens, int outputTokens) {}
}
