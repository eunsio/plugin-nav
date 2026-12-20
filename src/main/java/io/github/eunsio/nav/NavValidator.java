package io.github.eunsio.nav;

import java.net.URI;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 配置校验与规范化：在保存前清理字段、补齐默认值并拒绝非法 URL、图片与超限数据。
 */
public final class NavValidator {

    static final int MAX_TITLE_RUNES = 60;
    static final int MAX_FOOTER_RUNES = 500;
    static final int MAX_ICON_HOST_LEN = 253;
    static final int MAX_IMAGE_BYTES = 300_000;
    static final int MAX_ENGINES = 20;
    static final int MAX_GROUPS = 30;
    static final int MAX_ITEMS_PER_GROUP = 60;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern HEX_COLOR = Pattern.compile("^#[0-9a-fA-F]{6}$");

    private NavValidator() {}

    public static String newId() {
        byte[] bytes = new byte[6];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    public static NavConfig.Spec defaultSpec() {
        NavConfig.Spec spec = new NavConfig.Spec();
        NavConfig.Settings settings = new NavConfig.Settings();
        settings.setTitle("导航");
        settings.setFooter("");
        settings.setShowClock(true);
        settings.setIconMode("letter");
        settings.setFaviconEnabled(false);
        settings.setLogo("");
        settings.setEngines(defaultEngines());
        spec.setSettings(settings);

        NavConfig.Group group = new NavConfig.Group();
        group.setId(newId());
        group.setName("开发");
        NavConfig.Item item = new NavConfig.Item();
        item.setId(newId());
        item.setName("GitHub");
        item.setUrl("https://github.com");
        group.setItems(new ArrayList<>(List.of(item)));
        spec.setGroups(new ArrayList<>(List.of(group)));
        return spec;
    }

    public static List<NavConfig.Engine> defaultEngines() {
        List<NavConfig.Engine> engines = new ArrayList<>();
        engines.add(engine("bing", "必应", "https://www.bing.com/search?q=", "https://cn.bing.com"));
        engines.add(engine("baidu", "百度", "https://www.baidu.com/s?wd=", "https://www.baidu.com"));
        engines.add(engine("google", "Google", "https://www.google.com/search?q=", "https://www.google.com"));
        engines.add(engine("sogou", "搜狗", "https://www.sogou.com/web?query=", "https://www.sogou.com"));
        return engines;
    }

    public static NavConfig.Engine engine(String id, String name, String search, String home) {
        NavConfig.Engine e = new NavConfig.Engine();
        e.setId(id);
        e.setName(name);
        e.setSearch(search);
        e.setHome(home);
        e.setIcon("");
        e.setEnabled(true);
        return e;
    }

    /**
     * 校验并规范化配置，失败抛出 {@link NavValidationException}。
     */
    public static void normalize(NavConfig.Spec spec) {
        if (spec == null) {
            throw new NavValidationException("配置不能为空");
        }
        if (spec.getSettings() == null) {
            spec.setSettings(new NavConfig.Settings());
        }
        NavConfig.Settings settings = spec.getSettings();

        settings.setTitle(trim(settings.getTitle()));
        if (settings.getTitle().isEmpty()) {
            settings.setTitle("导航");
        }
        if (runeLength(settings.getTitle()) > MAX_TITLE_RUNES) {
            throw new NavValidationException("页面标题过长（最多 " + MAX_TITLE_RUNES + " 字）");
        }

        settings.setFooter(trim(settings.getFooter()));
        if (runeLength(settings.getFooter()) > MAX_FOOTER_RUNES) {
            throw new NavValidationException("页脚文字过长（最多 " + MAX_FOOTER_RUNES + " 字）");
        }

        // 站点默认一律使用首字徽标；旧的 iconMode=icon 配置也统一归一到 letter
        settings.setIconMode("letter");

        String logo = trim(settings.getLogo());
        if (!logo.isEmpty()) {
            if (!validImageRef(logo)) {
                throw new NavValidationException("网站 Logo 地址不合法（需为 http://、https:// 或 png/jpeg/webp/gif 的 data:image/ 地址）");
            }
            if (logo.length() > MAX_IMAGE_BYTES) {
                throw new NavValidationException("网站 Logo 数据过大（上限 300KB）");
            }
        }
        settings.setLogo(logo);

        List<NavConfig.Engine> engines = settings.getEngines();
        if (engines == null) {
            engines = new ArrayList<>();
        }
        List<NavConfig.Engine> normalizedEngines = new ArrayList<>(engines.size());
        Set<String> seenEngine = new HashSet<>();
        for (int i = 0; i < engines.size(); i++) {
            NavConfig.Engine e = engines.get(i);
            if (e == null) {
                throw new NavValidationException("第 " + (i + 1) + " 个搜索引擎配置为空");
            }
            e.setId(trim(e.getId()));
            e.setName(trim(e.getName()));
            e.setSearch(trim(e.getSearch()));
            e.setHome(trim(e.getHome()));
            e.setIcon(trim(e.getIcon()));
            if (e.getName().isEmpty()) {
                throw new NavValidationException("第 " + (i + 1) + " 个搜索引擎缺少名称");
            }
            if (runeLength(e.getName()) > 20) {
                throw new NavValidationException("搜索引擎「" + e.getName() + "」名称过长（最多 20 字）");
            }
            if (!validSearchUrl(e.getSearch())) {
                throw new NavValidationException("搜索引擎「" + e.getName() + "」的搜索地址不合法（需为 http:// 或 https:// 地址）");
            }
            if (!e.getHome().isEmpty() && !validUrl(e.getHome())) {
                throw new NavValidationException("搜索引擎「" + e.getName() + "」的主页地址不合法（需为 http:// 或 https:// 地址）");
            }
            if (!e.getIcon().isEmpty() && !validImageRef(e.getIcon())) {
                throw new NavValidationException("搜索引擎「" + e.getName() + "」的图标地址不合法（需为 http://、https:// 或 png/jpeg/webp/gif 的 data:image/ 地址）");
            }
            if (e.getIcon().length() > MAX_IMAGE_BYTES) {
                throw new NavValidationException("搜索引擎「" + e.getName() + "」的图标数据过大（上限 300KB）");
            }
            if (e.getId().isEmpty() || e.getId().length() > 40 || seenEngine.contains(e.getId())) {
                e.setId(newId());
            }
            seenEngine.add(e.getId());
            e.setEnabled(e.getEnabled() == null || e.getEnabled());
            normalizedEngines.add(e);
        }
        if (normalizedEngines.size() > MAX_ENGINES) {
            throw new NavValidationException("搜索引擎不能超过 " + MAX_ENGINES + " 个");
        }
        if (normalizedEngines.isEmpty()) {
            normalizedEngines = defaultEngines();
        }
        long enabledCount = normalizedEngines.stream().filter(e -> Boolean.TRUE.equals(e.getEnabled())).count();
        if (enabledCount == 0) {
            throw new NavValidationException("至少开启一个搜索引擎");
        }
        settings.setEngines(normalizedEngines);
        settings.setSiteContent(normalizeSiteContent(settings.getSiteContent()));

        List<NavConfig.Group> groups = spec.getGroups();
        if (groups == null || groups.isEmpty()) {
            throw new NavValidationException("至少保留一个分类");
        }
        if (groups.size() > MAX_GROUPS) {
            throw new NavValidationException("分类不能超过 " + MAX_GROUPS + " 个");
        }
        Set<String> seenGroup = new HashSet<>();
        for (int gi = 0; gi < groups.size(); gi++) {
            NavConfig.Group g = groups.get(gi);
            if (g == null) {
                throw new NavValidationException("第 " + (gi + 1) + " 个分类配置为空");
            }
            g.setName(trim(g.getName()));
            if (g.getName().isEmpty()) {
                throw new NavValidationException("第 " + (gi + 1) + " 个分类缺少名称");
            }
            if (runeLength(g.getName()) > 20) {
                throw new NavValidationException("分类「" + g.getName() + "」名称过长（最多 20 字）");
            }
            String gid = trim(g.getId());
            if (gid.isEmpty() || seenGroup.contains(gid)) {
                gid = newId();
            }
            g.setId(gid);
            seenGroup.add(gid);

            List<NavConfig.Item> items = g.getItems();
            if (items == null) {
                items = new ArrayList<>();
            }
            if (items.size() > MAX_ITEMS_PER_GROUP) {
                throw new NavValidationException("分类「" + g.getName() + "」站点过多（最多 " + MAX_ITEMS_PER_GROUP + " 个）");
            }
            Set<String> seenItem = new HashSet<>();
            List<NavConfig.Item> normalizedItems = new ArrayList<>(items.size());
            for (int ii = 0; ii < items.size(); ii++) {
                NavConfig.Item it = items.get(ii);
                if (it == null) {
                    throw new NavValidationException("分类「" + g.getName() + "」中有站点配置为空");
                }
                it.setName(trim(it.getName()));
                it.setUrl(trim(it.getUrl()));
                if (it.getName().isEmpty()) {
                    throw new NavValidationException("分类「" + g.getName() + "」中有站点缺少名称");
                }
                if (runeLength(it.getName()) > 40) {
                    throw new NavValidationException("站点「" + it.getName() + "」名称过长");
                }
                if (!validUrl(it.getUrl())) {
                    throw new NavValidationException("站点「" + it.getName() + "」的链接不合法（需以 http:// 或 https:// 开头）");
                }
                String iid = trim(it.getId());
                if (iid.isEmpty() || seenItem.contains(iid)) {
                    iid = newId();
                }
                it.setId(iid);
                seenItem.add(iid);

                it.setIcon(trim(it.getIcon()));
                if (!it.getIcon().isEmpty() && !validImageRef(it.getIcon())) {
                    throw new NavValidationException("站点「" + it.getName() + "」的图标地址不合法（需为 http://、https:// 或 png/jpeg/webp/gif 的 data:image/ 地址）");
                }
                if (it.getIcon().length() > MAX_IMAGE_BYTES) {
                    throw new NavValidationException("站点「" + it.getName() + "」的图标数据过大（上限 300KB）");
                }
                String initial = trim(it.getInitial());
                if (runeLength(initial) > 2) {
                    initial = firstRunes(initial, 2);
                }
                it.setInitial(initial);
                it.setTint(validColor(it.getTint()));
                it.setLetterColor(validColor(it.getLetterColor()));
                it.setIconHost(faviconHost(it.getIconHost()));
                if (it.getIconHost().length() > MAX_ICON_HOST_LEN) {
                    throw new NavValidationException("站点「" + it.getName() + "」的图标域名过长（最多 " + MAX_ICON_HOST_LEN + " 个字符）");
                }
                normalizedItems.add(it);
            }
            g.setItems(normalizedItems);
        }
    }

    /**
     * 规范化站内内容聚合配置：空值补齐默认值，数量上限 1~50，标题为空时使用默认标题。
     */
    static NavConfig.SiteContent normalizeSiteContent(NavConfig.SiteContent c) {
        if (c == null) {
            c = new NavConfig.SiteContent();
        }
        c.setPostsTitle(siteTitle(c.getPostsTitle(), "最新文章"));
        c.setPagesTitle(siteTitle(c.getPagesTitle(), "独立页面"));
        c.setCategoriesTitle(siteTitle(c.getCategoriesTitle(), "内容分类"));
        c.setTagsTitle(siteTitle(c.getTagsTitle(), "内容标签"));
        c.setMaxPosts(siteMax(c.getMaxPosts(), 12));
        c.setMaxPages(siteMax(c.getMaxPages(), 12));
        c.setMaxCategories(siteMax(c.getMaxCategories(), 12));
        c.setMaxTags(siteMax(c.getMaxTags(), 20));
        return c;
    }

    private static String siteTitle(String v, String fallback) {
        String t = trim(v);
        if (t.isEmpty()) {
            return fallback;
        }
        if (runeLength(t) > 20) {
            throw new NavValidationException("站内内容分组标题「" + t + "」过长（最多 20 字）");
        }
        return t;
    }

    private static int siteMax(int v, int fallback) {
        if (v == 0) {
            return fallback;
        }
        if (v < 1 || v > 50) {
            throw new NavValidationException("站内内容分组最多显示条数需在 1~50 之间");
        }
        return v;
    }

    static String trim(String v) {
        return v == null ? "" : v.trim();
    }

    static int runeLength(String v) {
        if (v == null) {
            return 0;
        }
        return v.codePointCount(0, v.length());
    }

    static String firstRunes(String v, int n) {
        int count = Math.min(n, v.codePointCount(0, v.length()));
        int end = v.offsetByCodePoints(0, count);
        return v.substring(0, end);
    }

    public static boolean isHexColor(String v) {
        return v != null && HEX_COLOR.matcher(v).matches();
    }

    static String validColor(String v) {
        String t = trim(v);
        return isHexColor(t) ? t.toLowerCase() : "";
    }

    static boolean validSearchUrl(String v) {
        if (v == null || v.isEmpty() || v.length() > 500) {
            return false;
        }
        return validUrl(v.replace("%s", "test"));
    }

    /**
     * 校验 http(s) 地址：必须带协议且包含主机名，并拒绝空白、控制字符与引号等危险字符。
     */
    static boolean validUrl(String v) {
        if (v == null || v.isEmpty() || v.length() > 2048) {
            return false;
        }
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (Character.isWhitespace(c) || Character.isISOControl(c) || "\"'<>\\`".indexOf(c) >= 0) {
                return false;
            }
        }
        String lower = v.toLowerCase();
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return false;
        }
        try {
            URI uri = new URI(v);
            if (uri.getScheme() == null || uri.getHost() == null || uri.getHost().isEmpty()) {
                // 少数含下划线等主机名的 URL，URI 解析出的 host 可能为 null，按 authority 兜底判断
                String authority = uri.getRawAuthority();
                return authority != null && !authority.isBlank() && !authority.startsWith(":");
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 只接受 png/jpeg/webp/gif 的 base64 data URI，拒绝 SVG（同源打开时可能执行脚本）。
     */
    static boolean validImageData(String v) {
        if (v == null) {
            return false;
        }
        String lower = v.toLowerCase();
        String[] prefixes = {
            "data:image/png;base64,",
            "data:image/jpeg;base64,",
            "data:image/jpg;base64,",
            "data:image/webp;base64,",
            "data:image/gif;base64,"
        };
        for (String prefix : prefixes) {
            if (lower.startsWith(prefix) && v.length() > prefix.length()) {
                return true;
            }
        }
        return false;
    }

    static boolean validImageRef(String v) {
        return validUrl(v) || validImageData(v);
    }

    /**
     * 把用户填写的域名整理成纯主机名：去掉协议、路径、查询串和空白。
     */
    static String faviconHost(String raw) {
        String h = trim(raw);
        if (h.isEmpty()) {
            return "";
        }
        int scheme = h.indexOf("://");
        if (scheme >= 0) {
            h = h.substring(scheme + 3);
        }
        if (h.startsWith("//")) {
            h = h.substring(2);
        }
        int cut = -1;
        for (char c : new char[] {'/', '?', '#'}) {
            int idx = h.indexOf(c);
            if (idx >= 0 && (cut < 0 || idx < cut)) {
                cut = idx;
            }
        }
        if (cut >= 0) {
            h = h.substring(0, cut);
        }
        h = h.trim();
        while (h.endsWith("/")) {
            h = h.substring(0, h.length() - 1);
        }
        return h;
    }
}
