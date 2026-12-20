package io.github.eunsio.nav;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.sourceforge.pinyin4j.PinyinHelper;
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType;
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat;
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType;
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType;
import org.springframework.stereotype.Component;

/**
 * 前台页面、后台页面与导出 JSON 的渲染：把模板占位符替换为当前配置生成的 HTML。
 */
@Component
public class NavRender {

    public static final String CONSOLE_API_BASE = "/apis/" + NavConsoleEndpoint.GROUP + "/" + NavConsoleEndpoint.VERSION;
    public static final String PUBLIC_PATH = "/nav";
    public static final String ADMIN_PATH = "/nav-admin";
    /** 内置 Logo 的可访问路径（由插件路由提供，避免依赖站点根路径的 /logo.png）。 */
    public static final String LOGO_PATH = "/nav/logo.png";
    /** 可选的第三方 favicon 服务地址，仅在 settings.faviconEnabled 开启时使用。 */
    static final String FAVICON_SERVICE = "https://favicon.im/";

    // 默认配色（晨雾蓝）：所有设备未在本机调色板选过颜色时使用的固定配色
    static final String DEFAULT_ACCENT = "#3b5bfd";
    static final String DEFAULT_BG_TOP = "#f8fbff";
    static final String DEFAULT_BG_BOTTOM = "#e3e9f4";
    static final String DEFAULT_ACCENT_DARK = "#8496ff";
    static final String DEFAULT_BG_TOP_DARK = "#101319";
    static final String DEFAULT_BG_BOTTOM_DARK = "#0d1016";

    private static final String TEMPLATE_NAV = readText("web/nav.html");
    private static final String TEMPLATE_ADMIN = readText("web/admin.html");
    private static final byte[] LOGO_PNG = readBytes("logo.png");
    private static final String DEFAULT_LOGO_DATA =
        "data:image/png;base64," + Base64.getEncoder().encodeToString(LOGO_PNG);

    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private static final Pattern PLACEHOLDER = Pattern.compile("__NAV_[A-Z0-9_]+__");

    /** 匹配 http(s) 完整地址或不带协议的域名（如 example.com、www.example.com/path）。 */
    private static final Pattern FOOTER_LINK = Pattern.compile(
        "(?i)(https?://[^\\s<>\"']+|(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,}(?:/[^\\s<>\"']*)?)");
    /** 匹配链接末尾可能误带的标点，这些要留给后面的普通文本。 */
    private static final Pattern FOOTER_TAIL = Pattern.compile("[.,;:!?)\\]）】》」，。；：！？、'\"]+$");

    private static final Map<Integer, String> PINYIN_CACHE = new ConcurrentHashMap<>();
    private static final HanyuPinyinOutputFormat PINYIN_FORMAT = new HanyuPinyinOutputFormat();

    static {
        PINYIN_FORMAT.setCaseType(HanyuPinyinCaseType.LOWERCASE);
        PINYIN_FORMAT.setToneType(HanyuPinyinToneType.WITHOUT_TONE);
        PINYIN_FORMAT.setVCharType(HanyuPinyinVCharType.WITH_V);
    }

    // ------------------------------------------------------------------
    // 前台页面
    // ------------------------------------------------------------------

    public String renderPage(NavConfig.Spec spec) {
        return renderPage(spec, List.of());
    }

    /** 渲染前台导航页：除手工维护的外部站点分组外，附加由 Halo 站内内容聚合出的分组。 */
    public String renderPage(NavConfig.Spec spec, List<NavSiteContentService.GroupView> siteGroups) {
        NavConfig.Settings settings = spec.getSettings();
        boolean favicon = settings.isFaviconEnabled();
        List<EngineView> engines = enabledEngines(spec, favicon);

        Map<String, String> vars = new HashMap<>();
        vars.put("__NAV_TITLE__", esc(settings.getTitle()));
        vars.put("__NAV_THEME_CSS__", themeCSS());
        String brandHref = footerFirstUrl(settings.getFooter());
        vars.put("__NAV_BRAND_HREF__", brandHref.isEmpty() ? "" : " href=\"" + escAttr(brandHref) + "\"");
        vars.put("__NAV_LOGO__", escAttr(resolvedLogo(settings)));
        vars.put("__NAV_CLOCK_HIDDEN__", settings.isShowClock() ? "" : " hidden");
        vars.put("__NAV_FIRST_ENGINE_LABEL__", esc(engines.get(0).label));
        vars.put("__NAV_ENGINE_OPTIONS__", engineOptionsHtml(engines));
        vars.put("__NAV_GROUPS__", joinGroups(groupsHtml(spec, favicon),
            siteGroupsHtml(siteGroups == null ? List.of() : siteGroups)));
        vars.put("__NAV_FOOTER__", footerHtml(settings.getFooter()));
        return fill(TEMPLATE_NAV, vars);
    }

    private static String joinGroups(String external, String internal) {
        if (internal.isEmpty()) {
            return external;
        }
        if (external.isEmpty()) {
            return internal;
        }
        return external + "\n" + internal;
    }

    /** 站内内容分组：链接指向本站文章/页面/分类/标签，卡片带 inner 标记与首字徽标。 */
    private String siteGroupsHtml(List<NavSiteContentService.GroupView> siteGroups) {
        StringBuilder b = new StringBuilder();
        for (NavSiteContentService.GroupView g : siteGroups) {
            if (g == null || g.items() == null || g.items().isEmpty()) {
                continue;
            }
            b.append("  <section class=\"inner-group\">\n");
            b.append("    <h2 data-n=\"")
                .append(g.items().size())
                .append("\" data-kind=\"inner\">")
                .append(esc(g.title()))
                .append("</h2>\n");
            b.append("    <div class=\"grid\">\n");
            for (NavSiteContentService.ItemView it : g.items()) {
                String name = it.name() == null ? "" : it.name();
                b.append("      <a class=\"card inner\" href=\"")
                    .append(escAttr(it.url()))
                    .append("\" data-search=\"")
                    .append(escAttr(searchKey(name)))
                    .append("\">\n");
                b.append("        <span class=\"badge inner\">\n");
                b.append("          <span class=\"ph\">")
                    .append(esc(siteInitial(name)))
                    .append("</span>\n");
                b.append("        </span>\n");
                b.append("        <span class=\"name\">").append(esc(name)).append("</span>\n");
                b.append("      </a>\n");
            }
            b.append("    </div>\n");
            b.append("  </section>\n");
        }
        return b.toString().stripTrailing();
    }

    private static String siteInitial(String name) {
        for (int i = 0; i < name.length(); ) {
            int cp = name.codePointAt(i);
            if (Character.isLetterOrDigit(cp)) {
                return new String(Character.toChars(cp)).toUpperCase();
            }
            i += Character.charCount(cp);
        }
        return "·";
    }

    private static final class EngineView {
        String key;
        String label;
        String icon;
        String search;
        String home;
    }

    private List<EngineView> enabledEngines(NavConfig.Spec spec, boolean faviconEnabled) {
        List<EngineView> out = new ArrayList<>();
        List<NavConfig.Engine> engines = spec.getSettings().getEngines();
        if (engines != null) {
            for (NavConfig.Engine e : engines) {
                if (e.getEnabled() != null && !e.getEnabled()) {
                    continue;
                }
                EngineView ev = new EngineView();
                ev.key = e.getId();
                ev.label = e.getName();
                ev.icon = engineIconUrl(e, faviconEnabled);
                ev.search = e.getSearch();
                ev.home = engineHomeUrl(e);
                out.add(ev);
            }
        }
        if (out.isEmpty()) {
            NavConfig.Engine bing = NavValidator.engine("bing", "必应", "https://www.bing.com/search?q=", "https://cn.bing.com");
            EngineView ev = new EngineView();
            ev.key = bing.getId();
            ev.label = bing.getName();
            ev.icon = engineIconUrl(bing, faviconEnabled);
            ev.search = bing.getSearch();
            ev.home = engineHomeUrl(bing);
            out.add(ev);
        }
        return out;
    }

    private String engineOptionsHtml(List<EngineView> engines) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < engines.size(); i++) {
            EngineView e = engines.get(i);
            b.append("<button class=\"opt\" type=\"button\" role=\"menuitemradio\" data-engine=\"")
                .append(escAttr(e.key))
                .append("\" data-label=\"")
                .append(escAttr(e.label))
                .append("\" data-icon=\"")
                .append(escAttr(e.icon))
                .append("\" data-search=\"")
                .append(escAttr(e.search))
                .append("\" data-home=\"")
                .append(escAttr(e.home))
                .append("\" aria-checked=\"")
                .append(i == 0 ? "true" : "false")
                .append("\">\n");
            if (!e.icon.isEmpty()) {
                b.append("            <img src=\"")
                    .append(escAttr(e.icon))
                    .append("\" alt=\"\" onerror=\"this.style.display='none'\">\n");
            }
            b.append("            <span>").append(esc(e.label)).append("</span>\n");
            b.append("            <svg class=\"tick\" viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"2.6\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"m5 12.5 4.5 4.5L19 7\"></path></svg>\n");
            b.append("          </button>");
            if (i < engines.size() - 1) {
                b.append("\n");
            }
        }
        return b.toString();
    }

    private String groupsHtml(NavConfig.Spec spec, boolean faviconEnabled) {
        StringBuilder b = new StringBuilder();
        List<NavConfig.Group> groups = spec.getGroups();
        if (groups == null) {
            return "";
        }
        for (NavConfig.Group g : groups) {
            if (g.isDisabled()) {
                continue;
            }
            List<NavConfig.Item> items = new ArrayList<>();
            if (g.getItems() != null) {
                for (NavConfig.Item it : g.getItems()) {
                    if (!it.isDisabled()) {
                        items.add(it);
                    }
                }
            }
            if (items.isEmpty()) {
                continue;
            }
            b.append("  <section>\n");
            b.append("    <h2 data-n=\"").append(items.size()).append("\">").append(esc(g.getName())).append("</h2>\n");
            b.append("    <div class=\"grid\">\n");
            for (NavConfig.Item it : items) {
                String icon = iconFor(it, faviconEnabled);
                String style = badgeStyle(it);
                b.append("      <a class=\"card\" href=\"")
                    .append(escAttr(it.getUrl()))
                    .append("\" target=\"_blank\" rel=\"noopener noreferrer\" data-search=\"")
                    .append(escAttr(searchKey(it.getName())))
                    .append("\">\n");
                b.append("        <span class=\"badge")
                    .append(NavValidator.isHexColor(it.getTint()) ? " tinted" : "")
                    .append("\"")
                    .append(style.isEmpty() ? "" : " style=\"" + escAttr(style) + "\"")
                    .append(">\n");
                b.append("          <span class=\"ph\">").append(esc(firstLetter(it))).append("</span>\n");
                if (!icon.isEmpty()) {
                    b.append("          <img src=\"")
                        .append(escAttr(icon))
                        .append("\" alt=\"\" loading=\"lazy\" onload=\"this.parentNode.classList.add('ok')\" onerror=\"this.remove()\">\n");
                }
                b.append("        </span>\n");
                b.append("        <span class=\"name\">").append(esc(it.getName())).append("</span>\n");
                b.append("      </a>\n");
            }
            b.append("    </div>\n");
            b.append("  </section>\n");
        }
        return b.toString().stripTrailing();
    }

    // ------------------------------------------------------------------
    // 后台页面
    // ------------------------------------------------------------------

    public String renderAdmin(NavConfig.Spec spec) {
        NavConfig.Settings settings = spec.getSettings();
        String logo = resolvedLogo(settings);
        String footer = footerHtml(settings.getFooter());
        String style = "<style id=\"site-theme\">" + adminThemeCSS() + "</style>";
        String boot = adminBootScript();

        String html = TEMPLATE_ADMIN;
        html = html.replace("__NAV_LOGO__", escAttr(logo));
        html = html.replace("<!--ADMIN_FOOTER-->", footer);
        html = html.replace("<!--NAV_BOOT-->", boot);
        html = html.replace("</head>", style + "\n</head>");
        return html;
    }

    private String adminBootScript() {
        return "<script>\n"
            + "window.NAV_API_BASE = '" + CONSOLE_API_BASE + "';\n"
            + "window.NAV_PUBLIC_URL = '" + PUBLIC_PATH + "';\n"
            + "window.NAV_LOGO_URL = (document.querySelector('link[rel=\"icon\"]') || {}).href || '';\n"
            + "(function(){\n"
            + "  var orig = window.fetch.bind(window);\n"
            + "  window.fetch = function(input, init){\n"
            + "    if (typeof input === 'string' && input.indexOf('/api/') === 0){\n"
            + "      input = window.NAV_API_BASE + input.slice(4);\n"
            + "    }\n"
            + "    return orig(input, init);\n"
            + "  };\n"
            + "})();\n"
            + "</script>";
    }

    private String adminThemeCSS() {
        return ":root{--accent:" + DEFAULT_ACCENT + ";--accent-soft:color-mix(in srgb, " + DEFAULT_ACCENT + " 10%, transparent);}"
            + "body{background-color:" + DEFAULT_BG_TOP + ";"
            + "background-image:radial-gradient(1100px 560px at 50% -14%, color-mix(in srgb, " + DEFAULT_ACCENT + " 15%, transparent), transparent 62%),"
            + "linear-gradient(170deg, " + DEFAULT_BG_TOP + " 0%, " + DEFAULT_BG_BOTTOM + " 100%);}";
    }

    // ------------------------------------------------------------------
    // 导出
    // ------------------------------------------------------------------

    public String exportJson(NavConfig.Spec spec) {
        try {
            return JSON.writeValueAsString(spec);
        } catch (Exception e) {
            throw new IllegalStateException("导出失败", e);
        }
    }

    // ------------------------------------------------------------------
    // 页脚 / 徽标 / 图标 / 搜索键
    // ------------------------------------------------------------------

    /** 把纯文本页脚转成安全 HTML：保留换行，普通文字转义，网址与域名变为可点击链接。 */
    public static String footerHtml(String text) {
        text = text == null ? "" : text.trim();
        if (text.isEmpty()) {
            return "";
        }
        Matcher m = FOOTER_LINK.matcher(text);
        StringBuilder b = new StringBuilder();
        int last = 0;
        boolean found = false;
        while (m.find()) {
            found = true;
            if (m.start() > last) {
                b.append(escapeWithBreaks(text.substring(last, m.start())));
            }
            String raw = m.group();
            String tail = "";
            Matcher tm = FOOTER_TAIL.matcher(raw);
            if (tm.find()) {
                tail = tm.group();
                raw = raw.substring(0, raw.length() - tail.length());
            }
            String href = hrefOf(raw);
            b.append("<a href=\"").append(escAttr(href)).append("\">").append(esc(raw)).append("</a>");
            if (!tail.isEmpty()) {
                b.append(esc(tail));
            }
            last = m.end();
        }
        if (!found) {
            return escapeWithBreaks(text);
        }
        if (last < text.length()) {
            b.append(escapeWithBreaks(text.substring(last)));
        }
        return b.toString();
    }

    /** 取页脚文本里的第一个网址/域名，作为左上角品牌链接。 */
    public static String footerFirstUrl(String text) {
        if (text == null) {
            return "";
        }
        Matcher m = FOOTER_LINK.matcher(text);
        if (!m.find()) {
            return "";
        }
        String raw = FOOTER_TAIL.matcher(m.group()).replaceAll("");
        if (raw.isEmpty()) {
            return "";
        }
        return hrefOf(raw);
    }

    private static String hrefOf(String raw) {
        String lower = raw.toLowerCase();
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return "https://" + raw;
        }
        return raw;
    }

    private static String escapeWithBreaks(String s) {
        return esc(s).replace("\n", "<br>");
    }

    /**
     * 引擎图标：自定义图标始终生效；未自定义且开启 favicon 开关时，才按域名向第三方服务 favicon.im 取图标。
     * 开关关闭时返回空串（页面不发起任何第三方图标请求）。
     */
    public static String engineIconUrl(NavConfig.Engine e) {
        return engineIconUrl(e, true);
    }

    public static String engineIconUrl(NavConfig.Engine e, boolean faviconEnabled) {
        if (e.getIcon() != null && !e.getIcon().isEmpty()) {
            return e.getIcon();
        }
        if (!faviconEnabled) {
            return "";
        }
        String host = engineHost(e);
        return host.isEmpty() ? "" : FAVICON_SERVICE + host + "?size=64";
    }

    /** 引擎的搜索地址前缀：没有填主页时用搜索地址的协议 + 主机。 */
    public static String engineHomeUrl(NavConfig.Engine e) {
        if (e.getHome() != null && !e.getHome().isEmpty()) {
            return e.getHome();
        }
        String raw = e.getSearch() == null ? "" : e.getSearch().replace("%s", "q");
        String host = hostOf(raw);
        if (host.isEmpty()) {
            return "";
        }
        try {
            URI u = new URI(raw);
            if (u.getScheme() != null) {
                return u.getScheme() + "://" + u.getRawAuthority() + "/";
            }
        } catch (Exception ignored) {
            // 忽略，走下面的兜底
        }
        return "";
    }

    private static String engineHost(NavConfig.Engine e) {
        String fromHome = hostOf(e.getHome());
        if (!fromHome.isEmpty()) {
            return fromHome;
        }
        return hostOf(e.getSearch() == null ? "" : e.getSearch().replace("%s", "q"));
    }

    private static String hostOf(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        try {
            URI u = new URI(raw);
            if (u.getHost() != null && !u.getHost().isEmpty()) {
                return u.getHost();
            }
            String auth = u.getRawAuthority();
            if (auth != null && !auth.isEmpty()) {
                int at = auth.lastIndexOf('@');
                if (at >= 0) {
                    auth = auth.substring(at + 1);
                }
                if (auth.startsWith("[")) {
                    int end = auth.indexOf(']');
                    return end > 0 ? auth.substring(0, end + 1) : auth;
                }
                int colon = auth.indexOf(':');
                return colon >= 0 ? auth.substring(0, colon) : auth;
            }
        } catch (Exception ignored) {
            // 非法地址视为无主机名
        }
        return "";
    }

    /**
     * 站点图标：单独设置的图标地址始终生效；仅当开启 favicon 开关时，才按「取图标域名」向 favicon.im 取图标。
     * 开关关闭或两者都留空返回空串（前台显示首字）。
     */
    public static String iconFor(NavConfig.Item it) {
        return iconFor(it, true);
    }

    public static String iconFor(NavConfig.Item it, boolean faviconEnabled) {
        String icon = NavValidator.trim(it.getIcon());
        if (!icon.isEmpty()) {
            return icon;
        }
        if (!faviconEnabled) {
            return "";
        }
        String host = NavValidator.faviconHost(it.getIconHost());
        if (host.isEmpty()) {
            return "";
        }
        return FAVICON_SERVICE + host + "?size=64";
    }

    /** 徽标内联样式：底色与首字颜色各自独立配置；只填底色时首字默认白色。 */
    public static String badgeStyle(NavConfig.Item it) {
        List<String> parts = new ArrayList<>();
        if (NavValidator.isHexColor(it.getTint())) {
            parts.add("background:" + it.getTint().toLowerCase());
        }
        if (NavValidator.isHexColor(it.getLetterColor())) {
            parts.add("color:" + it.getLetterColor().toLowerCase());
        } else if (NavValidator.isHexColor(it.getTint())) {
            parts.add("color:#fff");
        }
        return String.join(";", parts);
    }

    /** 取首字或首字母，找不到时返回「·」。 */
    public static String firstLetter(NavConfig.Item it) {
        String initial = NavValidator.trim(it.getInitial());
        if (!initial.isEmpty()) {
            return firstRunesUpper(initial);
        }
        String name = it.getName() == null ? "" : it.getName();
        for (int i = 0; i < name.length(); ) {
            int cp = name.codePointAt(i);
            if (Character.isLetterOrDigit(cp)) {
                return new String(Character.toChars(cp)).toUpperCase();
            }
            i += Character.charCount(cp);
        }
        return "·";
    }

    private static String firstRunesUpper(String v) {
        int cp = v.codePointAt(0);
        return new String(Character.toChars(cp)).toUpperCase();
    }

    /**
     * 站内搜索键：名称原文、全拼、分词拼音与首字母缩写。
     * 例如「开发工具」→ 开发工具 kaifagongju kai fa gong ju kfgj。
     */
    public static String searchKey(String name) {
        name = name == null ? "" : name.trim();
        String original = name.toLowerCase();
        List<String> keys = new ArrayList<>();
        keys.add(original);

        StringBuilder full = new StringBuilder();
        StringBuilder spaced = new StringBuilder();
        StringBuilder initials = new StringBuilder();
        StringBuilder latin = new StringBuilder();

        Runnable flushLatin = () -> {
            if (latin.length() == 0) {
                return;
            }
            String tok = latin.toString();
            latin.setLength(0);
            full.append(tok);
            if (spaced.length() > 0) {
                spaced.append(' ');
            }
            spaced.append(tok);
            initials.appendCodePoint(tok.codePointAt(0));
        };

        for (int i = 0; i < name.length(); ) {
            int cp = name.codePointAt(i);
            i += Character.charCount(cp);
            if (isHan(cp)) {
                flushLatin.run();
                String syl = pinyinOf(cp);
                if (syl.isEmpty()) {
                    continue;
                }
                full.append(syl);
                if (spaced.length() > 0) {
                    spaced.append(' ');
                }
                spaced.append(syl);
                initials.append(syl, 0, 1);
            } else if (Character.isLetterOrDigit(cp)) {
                latin.appendCodePoint(Character.toLowerCase(cp));
            } else {
                flushLatin.run();
            }
        }
        flushLatin.run();

        for (String s : new String[] {full.toString(), spaced.toString(), initials.toString()}) {
            if (!s.isEmpty() && !s.equals(original)) {
                keys.add(s);
            }
        }
        return String.join(" ", keys);
    }

    private static boolean isHan(int cp) {
        Character.UnicodeScript script = Character.UnicodeScript.of(cp);
        return script == Character.UnicodeScript.HAN;
    }

    private static String pinyinOf(int codePoint) {
        return PINYIN_CACHE.computeIfAbsent(codePoint, cp -> {
            try {
                String[] rows = PinyinHelper.toHanyuPinyinStringArray((char) cp.intValue(), PINYIN_FORMAT);
                if (rows != null && rows.length > 0 && rows[0] != null) {
                    return rows[0].toLowerCase();
                }
            } catch (Exception ignored) {
                // 非汉字或转换失败返回空
            }
            return "";
        });
    }

    // ------------------------------------------------------------------
    // Logo 与基础工具
    // ------------------------------------------------------------------

    /** 页面使用的 Logo：后台可自定义图片，未设置时使用内置 logo.png 的 data URI。 */
    public static String resolvedLogo(NavConfig.Settings s) {
        String logo = NavValidator.trim(s.getLogo());
        return logo.isEmpty() ? DEFAULT_LOGO_DATA : logo;
    }

    public static String defaultLogoData() {
        return DEFAULT_LOGO_DATA;
    }

    /** 内置 Logo 的 PNG 字节，供 /nav/logo.png 路由直接输出。 */
    public static byte[] builtinLogoPng() {
        return LOGO_PNG;
    }

    private static String fill(String template, Map<String, String> vars) {
        Matcher m = PLACEHOLDER.matcher(template);
        StringBuilder b = new StringBuilder(template.length() + 1024);
        while (m.find()) {
            String value = vars.get(m.group());
            m.appendReplacement(b, Matcher.quoteReplacement(value == null ? "" : value));
        }
        m.appendTail(b);
        return b.toString();
    }

    public static String esc(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> b.append("&amp;");
                case '<' -> b.append("&lt;");
                case '>' -> b.append("&gt;");
                case '"' -> b.append("&quot;");
                case '\'' -> b.append("&#39;");
                default -> b.append(c);
            }
        }
        return b.toString();
    }

    public static String escAttr(String s) {
        return esc(s);
    }

    /** 默认配色与基础 CSS 变量（固定晨雾蓝，与前台 PRESETS 第一项一致）。 */
    public static String themeCSS() {
        String tile = "#ffffff";
        String tileBd = "rgba(17,19,23,.16)";
        String tileShadow = "0 1px 2px rgba(17,19,23,.06)";
        String letter = "#566070";
        String darkTile = "rgba(255,255,255,.055)";
        String darkTileBd = "rgba(255,255,255,.10)";
        String darkLetter = "#c6cedb";
        String darkShadow = "none";

        return ":root{\n"
            + "  --accent-light:" + DEFAULT_ACCENT + ";\n"
            + "  --accent-dark:" + DEFAULT_ACCENT_DARK + ";\n"
            + "  --accent:" + DEFAULT_ACCENT + ";\n"
            + "  --accent-soft:color-mix(in srgb, " + DEFAULT_ACCENT + " 10%, transparent);\n"
            + "  --g-light-a:" + DEFAULT_BG_TOP + ";\n"
            + "  --g-light-b:" + DEFAULT_BG_BOTTOM + ";\n"
            + "  --g-dark-a:" + DEFAULT_BG_TOP_DARK + ";\n"
            + "  --g-dark-b:" + DEFAULT_BG_BOTTOM_DARK + ";\n"
            + "  --bg-fallback:" + DEFAULT_BG_TOP + ";\n"
            + "  --surface:#ffffff;\n"
            + "  --text:#111317;\n"
            + "  --muted:#8b919c;\n"
            + "  --line:rgba(17,19,23,.075);\n"
            + "  --tile:" + tile + ";\n"
            + "  --tile-bd:" + tileBd + ";\n"
            + "  --tile-shadow:" + tileShadow + ";\n"
            + "  --letter:" + letter + ";\n"
            + "  --hover:0 8px 22px -14px rgba(17,19,23,.45);\n"
            + "  --panel-shadow:0 1px 2px rgba(17,19,23,.035), 0 14px 34px -28px rgba(17,19,23,.38);\n"
            + "}\n"
            + "[data-theme=\"dark\"]{\n"
            + "  --accent:" + DEFAULT_ACCENT_DARK + ";\n"
            + "  --accent-soft:color-mix(in srgb, " + DEFAULT_ACCENT_DARK + " 14%, transparent);\n"
            + "  --surface:#13161d;\n"
            + "  --text:#e8eaef;\n"
            + "  --muted:#8a92a1;\n"
            + "  --line:rgba(255,255,255,.07);\n"
            + "  --tile:" + darkTile + ";\n"
            + "  --tile-bd:" + darkTileBd + ";\n"
            + "  --tile-shadow:" + darkShadow + ";\n"
            + "  --letter:" + darkLetter + ";\n"
            + "  --hover:0 10px 24px -16px rgba(0,0,0,1);\n"
            + "  --panel-shadow:0 1px 2px rgba(0,0,0,.35), 0 18px 40px -30px rgba(0,0,0,.9);\n"
            + "}";
    }

    private static String readText(String path) {
        return new String(readBytes(path), StandardCharsets.UTF_8);
    }

    private static byte[] readBytes(String path) {
        ClassLoader cl = NavRender.class.getClassLoader();
        try (InputStream in = cl.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("缺少资源文件: " + path);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("读取资源文件失败: " + path, e);
        }
    }
}
