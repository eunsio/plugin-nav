package io.github.eunsio.nav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NavAiMapperTest {

    private static NavAiRawResult raw(Object output) {
        return raw(output, "STOP", List.of(), 100, 200);
    }

    private static NavAiRawResult raw(Object output, String finishReason, List<String> warnings, int in, int out) {
        return new NavAiRawResult(output, warnings, in, out, finishReason);
    }

    private static Map<String, Object> group(String name, Object... sites) {
        Map<String, Object> g = new LinkedHashMap<>();
        g.put("name", name);
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i + 1 < sites.length; i += 2) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", sites[i]);
            item.put("url", sites[i + 1]);
            items.add(item);
        }
        g.put("items", items);
        return g;
    }

    private static Map<String, Object> out(Object... groups) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("groups", List.of(groups));
        return root;
    }

    @Test
    void mapsValidGroupsAndItems() {
        NavAiResult result = NavAiMapper.map(raw(out(
            group("AI 工具", "ChatGPT", "https://chatgpt.com", "Claude", "https://claude.ai"),
            group("开发", "GitHub", "https://github.com"))));

        assertEquals(2, result.stats().groups());
        assertEquals(3, result.stats().items());
        assertEquals(0, result.stats().dropped());
        assertEquals(0, result.stats().duplicates());
        assertEquals("STOP", result.finishReason());
        assertEquals(100, result.usage().inputTokens());
        assertEquals(200, result.usage().outputTokens());
        assertEquals("AI 工具", result.groups().get(0).getName());
        assertFalse(result.groups().get(0).isDisabled());
        NavConfig.Item first = result.groups().get(0).getItems().get(0);
        assertEquals("ChatGPT", first.getName());
        assertEquals("https://chatgpt.com", first.getUrl());
        assertNotNull(first.getId());
        assertEquals(12, first.getId().length());
        assertFalse(first.isDisabled());
        // 图标相关字段留空，由前台按名称/域名生成首字徽标
        assertEquals(null, first.getIcon());
    }

    @Test
    void dropsInvalidUrlAndKeepsValidOnes() {
        NavAiResult result = NavAiMapper.map(raw(out(group("工具",
            "好站点", "https://example.com",
            "脚本链接", "javascript:alert(1)",
            "相对链接", "/local/path",
            "缺链接", ""))));

        assertEquals(1, result.stats().items());
        assertEquals(3, result.stats().dropped());
        assertEquals(1, result.groups().size());
        assertTrue(result.dropped().stream().anyMatch(d -> "/local/path".equals(d.url()) && "链接不合法".equals(d.reason())));
        assertTrue(result.dropped().stream().anyMatch(d -> d.url().startsWith("javascript:") && "链接不合法".equals(d.reason())));
        // 合法域名会补全 https://
        assertEquals("https://example.com", result.groups().get(0).getItems().get(0).getUrl());
    }

    @Test
    void repairsSchemelessUrlsAndTruncatesNames() {
        StringBuilder longName = new StringBuilder();
        longName.append("超长站点名称".repeat(20));
        String groupName = "分类名称超过二十个字需要在映射时被截断处理掉多余部分";
        NavAiResult result = NavAiMapper.map(raw(out(group(groupName,
            longName.toString(), "//example.org/a",
            "站点 换行\n名称", "example.net/b"))));

        NavConfig.Group g = result.groups().get(0);
        assertEquals(20, NavValidator.runeLength(g.getName()));
        assertEquals("分类名称超过二十个字需要在映射时被截断处", g.getName());
        NavConfig.Item i0 = g.getItems().get(0);
        assertEquals(40, NavValidator.runeLength(i0.getName()));
        assertEquals("https://example.org/a", i0.getUrl());
        NavConfig.Item i1 = g.getItems().get(1);
        assertEquals("站点 换行 名称", i1.getName());
        assertEquals("https://example.net/b", i1.getUrl());
    }

    @Test
    void mergesSameNameGroupsAndDedupesUrls() {
        NavAiResult result = NavAiMapper.map(raw(out(
            group("AI 工具", "ChatGPT", "https://chatgpt.com", "Claude", "https://claude.ai"),
            group("ai 工具", "ChatGPT", "https://www.chatgpt.com/", "Gemini", "https://gemini.google.com"))));

        assertEquals(1, result.stats().groups());
        assertEquals(3, result.stats().items());
        assertEquals(1, result.stats().duplicates());
        assertEquals("AI 工具", result.groups().get(0).getName());
        assertEquals(3, result.groups().get(0).getItems().size());
    }

    @Test
    void truncatesAtThirtyGroups() {
        List<Object> groups = new ArrayList<>();
        for (int i = 0; i < 33; i++) {
            groups.add(group("分类" + i, "站点" + i, "https://example.com/" + i));
        }
        NavAiResult result = NavAiMapper.map(raw(out(groups.toArray())));

        assertEquals(30, result.stats().groups());
        assertEquals(30, result.stats().items());
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("分类数量超过 30")));
        assertEquals("分类0", result.groups().get(0).getName());
        assertEquals("分类29", result.groups().get(29).getName());
    }

    @Test
    void truncatesAtSixtyItemsPerGroup() {
        Object[] sites = new Object[140];
        for (int i = 0; i < 70; i++) {
            sites[i * 2] = "站点" + i;
            sites[i * 2 + 1] = "https://example.com/" + i;
        }
        NavAiResult result = NavAiMapper.map(raw(out(group("大分类", sites))));

        assertEquals(60, result.groups().get(0).getItems().size());
        assertEquals(60, result.stats().items());
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("站点超过 60")));
    }

    @Test
    void dropsGroupWithNoUsableItemsAndWarns() {
        Map<String, Object> empty = new LinkedHashMap<>();
        empty.put("name", "空分类");
        empty.put("items", List.of());
        NavAiResult result = NavAiMapper.map(raw(out(empty, group("有效分类", "A", "https://a.example"))));
        assertEquals(1, result.stats().groups());
        assertEquals("有效分类", result.groups().get(0).getName());
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("没有可用站点")));
    }

    @Test
    void toleratesRootArrayAndUsesHostWhenNameBlank() {
        List<Map<String, Object>> items = new ArrayList<>();
        Map<String, Object> item = new HashMap<>();
        item.put("name", "  ");
        item.put("url", "https://www.example.org/x");
        items.add(item);
        Map<String, Object> g = new HashMap<>();
        g.put("name", "分类");
        g.put("items", items);

        NavAiResult result = NavAiMapper.map(raw(List.of(g)));
        assertEquals(1, result.stats().items());
        assertEquals("example.org", result.groups().get(0).getItems().get(0).getName());
    }

    @Test
    void keepsAiFoundationWarningsAndAddsLengthWarning() {
        NavAiResult result = NavAiMapper.map(raw(
            out(group("分类", "A", "https://a.example")),
            "LENGTH", List.of("structured-output-prompt-guidance"), 10, 20));
        assertTrue(result.warnings().contains("structured-output-prompt-guidance"));
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("长度上限")));
        assertEquals("LENGTH", result.finishReason());
    }

    @Test
    void throwsWhenOutputEmptyOrNoUsableGroups() {
        NavAiException nullOutput = assertThrows(NavAiException.class,
            () -> NavAiMapper.map(raw(null)));
        assertEquals(422, nullOutput.getStatus());
        assertEquals("ai-invalid-output", nullOutput.getCode());

        NavAiException emptyGroups = assertThrows(NavAiException.class,
            () -> NavAiMapper.map(raw(Map.of("groups", List.of()))));
        assertEquals(422, emptyGroups.getStatus());

        NavAiException allDropped = assertThrows(NavAiException.class,
            () -> NavAiMapper.map(raw(out(group("分类", "坏链接", "ftp://example.com")))));
        assertEquals(422, allDropped.getStatus());
        assertEquals("ai-empty-result", allDropped.getCode());
    }

    @Test
    void mappedGroupsPassNavValidatorNormalizeAsSecondPass() {
        Object[] sites = new Object[140];
        for (int i = 0; i < 70; i++) {
            sites[i * 2] = "站点" + i;
            sites[i * 2 + 1] = "https://example.com/" + i;
        }
        NavAiResult result = NavAiMapper.map(raw(out(
            group("超长分类名".repeat(10), sites),
            group("开发", "GitHub", "https://github.com", "坏", "not a url"))));

        NavConfig.Spec spec = NavValidator.defaultSpec();
        spec.setGroups(new ArrayList<>(result.groups()));
        NavValidator.normalize(spec);
        assertEquals(2, spec.getGroups().size());
        assertEquals(60, spec.getGroups().get(0).getItems().size());
        assertEquals(1, spec.getGroups().get(1).getItems().size());
    }

    @Test
    void dedupeKeyNormalizesSchemeWwwCaseAndTrailingSlash() {
        assertEquals(NavAiMapper.dedupeKey("https://www.Example.com/Path/"), NavAiMapper.dedupeKey("http://example.com/Path"));
        assertEquals(NavAiMapper.dedupeKey("https://github.com"), NavAiMapper.dedupeKey("https://github.com/#top"));
        org.junit.jupiter.api.Assertions.assertNotEquals(
            NavAiMapper.dedupeKey("https://example.com/a"), NavAiMapper.dedupeKey("https://example.com/b"));
    }
}
