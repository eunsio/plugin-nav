package io.github.eunsio.nav;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;

/**
 * 把模型返回的结构化导航数据「宽容修复」为合法的 {@link NavConfig.Group} 列表：
 * 截断超长名称、丢弃非法链接并记录原因、合并同名分类、按 URL 去重、裁剪超限数量。
 * 纯数据逻辑，不依赖 AI Foundation 类型，便于单元测试。
 */
final class NavAiMapper {

    /** 与 AI Foundation 警告码区分：映射器自身的提示直接使用中文可读文本。 */
    private NavAiMapper() {}

    static NavAiResult map(NavAiRawResult raw) {
        List<String> warnings = new ArrayList<>();
        if (raw.warnings() != null) {
            for (String w : raw.warnings()) {
                if (w != null && !w.isBlank() && !warnings.contains(w)) {
                    warnings.add(w);
                }
            }
        }
        String finishReason = raw.finishReason() == null || raw.finishReason().isBlank()
            ? "UNKNOWN" : raw.finishReason();
        if ("LENGTH".equalsIgnoreCase(finishReason)) {
            warnings.add("模型输出达到长度上限，结果可能不完整；可减少生成数量后重试");
        } else if ("CONTENT_FILTER".equalsIgnoreCase(finishReason)) {
            warnings.add("模型输出被内容审核中断，结果可能不完整");
        }

        List<?> entries = groupEntries(raw.output());
        if (entries == null || entries.isEmpty()) {
            throw new NavAiException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "ai-invalid-output",
                "模型没有返回可用的导航数据，请重试；若持续失败请调整提示词或更换模型");
        }

        List<NavAiResult.Dropped> dropped = new ArrayList<>();
        // 以分类名（忽略大小写）为键合并同名分类，保留首次出现的名称
        Map<String, DraftGroup> byName = new LinkedHashMap<>();
        Set<String> seenUrls = new HashSet<>();
        int duplicates = 0;
        boolean groupsTruncated = false;

        for (Object entry : entries) {
            if (!(entry instanceof Map<?, ?> groupMap)) {
                dropped.add(new NavAiResult.Dropped("", "", "分类格式不正确"));
                continue;
            }
            String groupName = cleanText(str(groupMap.get("name")), 20);
            if (groupName.isEmpty()) {
                dropped.add(new NavAiResult.Dropped(truncate(cleanText(str(groupMap.get("name")), 40), 40), "", "分类名称为空"));
                continue;
            }
            String groupKey = groupName.toLowerCase(Locale.ROOT);
            DraftGroup group = byName.get(groupKey);
            if (group == null) {
                if (byName.size() >= NavValidator.MAX_GROUPS) {
                    if (!groupsTruncated) {
                        groupsTruncated = true;
                        warnings.add("分类数量超过 " + NavValidator.MAX_GROUPS + " 个，已只保留前 "
                            + NavValidator.MAX_GROUPS + " 个");
                    }
                    continue;
                }
                group = new DraftGroup(groupName);
                byName.put(groupKey, group);
            }
            if (group.truncated) {
                // 该分类已达到站点上限，后续同名分类里的站点同样忽略
                continue;
            }

            Object itemsObj = groupMap.get("items");
            if (!(itemsObj instanceof List<?> rawItems) || rawItems.isEmpty()) {
                continue;
            }
            for (Object rawItem : rawItems) {
                if (!(rawItem instanceof Map<?, ?> itemMap)) {
                    dropped.add(new NavAiResult.Dropped("", "", "站点格式不正确"));
                    continue;
                }
                String rawName = str(itemMap.get("name"));
                String rawUrl = str(itemMap.get("url"));
                String url = repairUrl(rawUrl);
                if (url.isEmpty()) {
                    dropped.add(new NavAiResult.Dropped(cleanText(rawName, 40), "", "缺少链接"));
                    continue;
                }
                if (!NavValidator.validUrl(url)) {
                    dropped.add(new NavAiResult.Dropped(cleanText(rawName, 40), truncate(rawUrl.trim(), 200), "链接不合法"));
                    continue;
                }
                String siteName = cleanText(rawName, 40);
                if (siteName.isEmpty()) {
                    siteName = hostOf(url);
                }
                if (siteName.isEmpty()) {
                    dropped.add(new NavAiResult.Dropped("", truncate(url, 200), "缺少站点名称"));
                    continue;
                }
                if (!seenUrls.add(dedupeKey(url))) {
                    duplicates++;
                    continue;
                }
                if (group.items.size() >= NavValidator.MAX_ITEMS_PER_GROUP) {
                    group.truncated = true;
                    warnings.add("分类「" + group.name + "」站点超过 " + NavValidator.MAX_ITEMS_PER_GROUP
                        + " 个，已只保留前 " + NavValidator.MAX_ITEMS_PER_GROUP + " 个");
                    break;
                }
                NavConfig.Item item = new NavConfig.Item();
                item.setId(NavValidator.newId());
                item.setName(siteName);
                item.setUrl(url);
                item.setDisabled(false);
                group.items.add(item);
            }
        }

        List<NavConfig.Group> groups = new ArrayList<>();
        int itemCount = 0;
        for (DraftGroup draft : byName.values()) {
            if (draft.items.isEmpty()) {
                warnings.add("分类「" + draft.name + "」没有可用站点，已忽略");
                continue;
            }
            NavConfig.Group group = new NavConfig.Group();
            group.setId(NavValidator.newId());
            group.setName(draft.name);
            group.setItems(draft.items);
            group.setDisabled(false);
            groups.add(group);
            itemCount += draft.items.size();
        }

        if (groups.isEmpty()) {
            throw new NavAiException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "ai-empty-result",
                "模型没有返回可用的导航数据，请重试；若持续失败请调整提示词或更换模型");
        }

        NavAiResult.Usage usage = new NavAiResult.Usage(
            Math.max(0, raw.inputTokens()), Math.max(0, raw.outputTokens()));
        NavAiResult.Stats stats = new NavAiResult.Stats(groups.size(), itemCount, dropped.size(), duplicates);
        return new NavAiResult(List.copyOf(groups), stats, List.copyOf(dropped), List.copyOf(warnings), usage, finishReason);
    }

    private static final class DraftGroup {
        final String name;
        final List<NavConfig.Item> items = new ArrayList<>();
        boolean truncated;

        DraftGroup(String name) {
            this.name = name;
        }
    }

    /** 从模型输出中取出分类数组：优先 {@code {"groups": [...]}}，也容忍根节点直接是数组。 */
    private static List<?> groupEntries(Object output) {
        if (output instanceof Map<?, ?> map) {
            Object groups = map.get("groups");
            if (groups instanceof List<?> list) {
                return list;
            }
            return null;
        }
        if (output instanceof List<?> list) {
            return list;
        }
        return null;
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    /** 清洗文本：去零宽字符、折叠空白（含换行/控制字符）、去首尾空白并按字符数截断。 */
    static String cleanText(String v, int maxRunes) {
        if (v == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(v.length());
        boolean pendingSpace = false;
        for (int i = 0; i < v.length(); ) {
            int cp = v.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == 0xFEFF || cp == 0x200B || cp == 0x200C || cp == 0x200D || cp == 0x2060) {
                continue;
            }
            if (Character.isWhitespace(cp) || Character.isISOControl(cp) || Character.isSpaceChar(cp)) {
                if (sb.length() > 0) {
                    pendingSpace = true;
                }
                continue;
            }
            if (pendingSpace) {
                sb.append(' ');
                pendingSpace = false;
            }
            sb.appendCodePoint(cp);
        }
        String out = sb.toString();
        if (NavValidator.runeLength(out) > maxRunes) {
            out = NavValidator.firstRunes(out, maxRunes);
        }
        return out.trim();
    }

    /**
     * 宽容修复链接：去掉包裹的引号/尖括号、补全省略协议或写成 //host 的地址（只补 https://，不改变已有协议）。
     */
    static String repairUrl(String raw) {
        String t = raw == null ? "" : raw.trim();
        if (t.isEmpty()) {
            return "";
        }
        if (t.length() >= 2) {
            char first = t.charAt(0);
            char last = t.charAt(t.length() - 1);
            if ((first == '<' && last == '>') || (first == '"' && last == '"') || (first == '\'' && last == '\'')
                || (first == '\u201c' && last == '\u201d') || (first == '\u300c' && last == '\u300d')) {
                t = t.substring(1, t.length() - 1).trim();
            }
        }
        if (t.isEmpty() || t.contains("://")) {
            return t;
        }
        if (t.startsWith("//")) {
            return "https:" + t;
        }
        if (t.matches("^[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)+(?::\\d+)?(?:[/?#].*)?$")) {
            return "https://" + t;
        }
        return t;
    }

    /** URL 去重键：忽略协议、大小写、www. 前缀、片段与末尾斜杠。 */
    static String dedupeKey(String url) {
        String u = url == null ? "" : url.trim();
        int hash = u.indexOf('#');
        if (hash >= 0) {
            u = u.substring(0, hash);
        }
        int scheme = u.indexOf("://");
        if (scheme >= 0) {
            u = u.substring(scheme + 3);
        }
        int slash = u.indexOf('/');
        String host = slash >= 0 ? u.substring(0, slash) : u;
        String path = slash >= 0 ? u.substring(slash) : "";
        host = host.toLowerCase(Locale.ROOT);
        if (host.startsWith("www.")) {
            host = host.substring(4);
        }
        while (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return host + path;
    }

    private static String hostOf(String url) {
        try {
            URI uri = new URI(url);
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                return "";
            }
            host = host.toLowerCase(Locale.ROOT);
            if (host.startsWith("www.")) {
                host = host.substring(4);
            }
            return host;
        } catch (Exception e) {
            return "";
        }
    }

    private static String truncate(String v, int maxRunes) {
        if (v == null) {
            return "";
        }
        return NavValidator.runeLength(v) > maxRunes ? NavValidator.firstRunes(v, maxRunes) : v;
    }
}
