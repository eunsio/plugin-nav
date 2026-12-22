package io.github.eunsio.nav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class NavRenderTest {

    private final NavRender render = new NavRender();

    @Test
    void footerHtmlTurnsUrlsAndDomainsIntoLinks() {
        String html = NavRender.footerHtml("Copyright © 2026 example.com，hello");
        assertEquals(
            "Copyright © 2026 <a href=\"https://example.com\">example.com</a>，hello", html);

        String multi = NavRender.footerHtml("第一行\n第二行 https://example.com/a?b=1.");
        assertTrue(multi.contains("第一行<br>第二行"));
        assertTrue(multi.contains("<a href=\"https://example.com/a?b=1\">https://example.com/a?b=1</a>."));
    }

    @Test
    void footerHtmlEscapesDangerousText() {
        String html = NavRender.footerHtml("<script>alert(1)</script> example.com\"x");
        assertFalse(html.contains("<script>"));
        assertTrue(html.contains("&lt;script&gt;"));
        assertTrue(html.contains("&quot;"));
        assertTrue(html.contains("<a href=\"https://example.com\">example.com</a>"));
    }

    @Test
    void footerFirstUrlPicksFirstLink() {
        assertEquals("https://example.com", NavRender.footerFirstUrl("Copyright © 2026 example.com"));
        assertEquals("https://example.com/x", NavRender.footerFirstUrl("see https://example.com/x, ok"));
        assertEquals("", NavRender.footerFirstUrl("no link here"));
    }

    @Test
    void searchKeySupportsPinyinAndInitials() {
        String key = NavRender.searchKey("学习通");
        assertTrue(key.startsWith("学习通 "), key);
        assertTrue(key.contains("xuexitong"), key);
        assertTrue(key.contains("xue xi tong"), key);
        assertTrue(key.contains("xxt"), key);

        assertEquals("github g", NavRender.searchKey("GitHub"));
    }

    @Test
    void badgeStyleAndFirstLetter() {
        NavConfig.Item item = new NavConfig.Item();
        item.setName("千问");
        assertEquals("千", NavRender.firstLetter(item));

        item.setTint("#052FFF");
        item.setLetterColor("#ABCDEF");
        assertEquals("background:#052fff;color:#abcdef", NavRender.badgeStyle(item));

        item.setLetterColor("");
        assertEquals("background:#052fff;color:#fff", NavRender.badgeStyle(item));

        item.setTint("red");
        assertEquals("", NavRender.badgeStyle(item));

        item.setInitial("qz");
        assertEquals("Q", NavRender.firstLetter(item));

        NavConfig.Item emoji = new NavConfig.Item();
        emoji.setName("😀");
        assertEquals("·", NavRender.firstLetter(emoji));
    }

    @Test
    void renderPageFillsAllPlaceholdersAndEscapes() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        spec.getSettings().setTitle("<b>我的导航</b>");
        spec.getSettings().setFooter("Copyright example.com");

        String html = render.renderPage(spec);
        assertFalse(html.contains("__NAV_"), "仍有未替换的占位符");
        assertTrue(html.contains("<title>&lt;b&gt;我的导航&lt;/b&gt;</title>"), "标题需转义");
        assertTrue(html.contains("<a class=\"brand\" id=\"brandLink\" href=\"https://example.com\">"));
        assertTrue(html.contains("data-engine=\"bing\""));
        assertTrue(html.contains("href=\"https://github.com\""));
        assertTrue(html.contains("data-search=\"github g\""));
        assertTrue(html.contains("<a href=\"https://example.com\">example.com</a>"));
        assertTrue(html.contains("data:image/png;base64,"));
        assertTrue(html.contains("<div class=\"clock\" id=\"clock\">"), "默认显示时钟");
    }

    @Test
    void faviconServiceIsOffByDefaultAndRespectsExplicitIcons() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        NavConfig.Item item = spec.getGroups().get(0).getItems().get(0);
        item.setIconHost("github.com");
        NavConfig.Engine engine = spec.getSettings().getEngines().get(0);
        engine.setHome("https://cn.bing.com");

        assertFalse(spec.getSettings().isFaviconEnabled(), "预置配置默认关闭第三方 favicon");
        String off = render.renderPage(spec);
        assertFalse(off.contains("favicon.im"), "关闭时页面不应出现第三方 favicon 地址");

        // 显式设置的图标不受开关影响
        item.setIcon("https://cdn.example.com/gh.png");
        engine.setIcon("https://cdn.example.com/bing.png");
        String explicit = render.renderPage(spec);
        assertTrue(explicit.contains("https://cdn.example.com/gh.png"));
        assertTrue(explicit.contains("https://cdn.example.com/bing.png"));
        assertFalse(explicit.contains("favicon.im"));

        // 开启开关后，未单独设置图标的站点/引擎才按域名取 favicon
        spec.getSettings().setFaviconEnabled(true);
        item.setIcon("");
        engine.setIcon("");
        String on = render.renderPage(spec);
        assertTrue(on.contains("https://favicon.im/github.com?size=64"));
        assertTrue(on.contains("https://favicon.im/cn.bing.com?size=64"));
    }

    @Test
    void iconHelpersFollowFaviconSwitch() {
        NavConfig.Item item = new NavConfig.Item();
        item.setIconHost("https://chat.deepseek.com/path");
        assertEquals("", NavRender.iconFor(item, false));
        assertEquals("https://favicon.im/chat.deepseek.com?size=64", NavRender.iconFor(item, true));

        item.setIcon("https://cdn.example.com/a.png");
        assertEquals("https://cdn.example.com/a.png", NavRender.iconFor(item, false));

        NavConfig.Engine engine = NavValidator.engine("bing", "必应", "https://www.bing.com/search?q=", "https://cn.bing.com");
        assertEquals("", NavRender.engineIconUrl(engine, false));
        assertEquals("https://favicon.im/cn.bing.com?size=64", NavRender.engineIconUrl(engine, true));
    }

    @Test
    void renderPageSkipsDisabledGroupsAndItems() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        NavConfig.Item hidden = new NavConfig.Item();
        hidden.setId("h1");
        hidden.setName("HiddenSite");
        hidden.setUrl("https://hidden.example.com");
        hidden.setDisabled(true);
        spec.getGroups().get(0).getItems().add(hidden);

        NavConfig.Group disabledGroup = new NavConfig.Group();
        disabledGroup.setId("g2");
        disabledGroup.setName("DisabledGroup");
        disabledGroup.setDisabled(true);
        NavConfig.Item inDisabled = new NavConfig.Item();
        inDisabled.setId("x1");
        inDisabled.setName("InDisabled");
        inDisabled.setUrl("https://disabled.example.com");
        disabledGroup.setItems(new ArrayList<>(List.of(inDisabled)));
        spec.getGroups().add(disabledGroup);

        String html = render.renderPage(spec);
        assertTrue(html.contains("GitHub"));
        assertFalse(html.contains("HiddenSite"));
        assertFalse(html.contains("DisabledGroup"));
        assertFalse(html.contains("InDisabled"));
    }

    @Test
    void validatorNormalizesAndRejectsInvalidData() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        NavConfig.Item item = spec.getGroups().get(0).getItems().get(0);
        item.setIconHost("  https://chat.deepseek.com/path?q=1  ");
        item.setTint("#AABBCC");
        item.setLetterColor("red");
        item.setInitial("  工具  ");
        item.setId("");
        NavValidator.normalize(spec);
        assertEquals("chat.deepseek.com", item.getIconHost());
        assertEquals("#aabbcc", item.getTint());
        assertEquals("", item.getLetterColor());
        assertEquals("工具", item.getInitial());
        assertNotNull(item.getId());
        assertEquals(12, item.getId().length());
        assertEquals("letter", spec.getSettings().getIconMode());
        assertTrue(spec.getSettings().getEngines().stream().allMatch(e -> Boolean.TRUE.equals(e.getEnabled())));

        NavConfig.Spec badUrl = NavValidator.defaultSpec();
        badUrl.getGroups().get(0).getItems().get(0).setUrl("javascript:alert(1)");
        NavValidationException ex = assertThrows(NavValidationException.class, () -> NavValidator.normalize(badUrl));
        assertTrue(ex.getMessage().contains("链接不合法"));

        NavConfig.Spec badLogo = NavValidator.defaultSpec();
        badLogo.getSettings().setLogo("data:image/svg+xml;base64,PHN2Zz4=");
        assertThrows(NavValidationException.class, () -> NavValidator.normalize(badLogo));

        NavConfig.Spec noGroup = NavValidator.defaultSpec();
        noGroup.setGroups(new ArrayList<>());
        assertThrows(NavValidationException.class, () -> NavValidator.normalize(noGroup));

        NavConfig.Spec noEngine = NavValidator.defaultSpec();
        noEngine.getSettings().getEngines().forEach(e -> e.setEnabled(false));
        assertThrows(NavValidationException.class, () -> NavValidator.normalize(noEngine));
    }

    @Test
    void renderPageAppendsSiteContentGroups() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        List<NavSiteContentService.GroupView> groups = List.of(
            new NavSiteContentService.GroupView("最新文章", List.of(
                new NavSiteContentService.ItemView("Halo 入门指南", "/archives/hello"))),
            new NavSiteContentService.GroupView("内容标签", List.of(
                new NavSiteContentService.ItemView("Java", "/tags/java"))));

        String html = render.renderPage(spec, groups);
        assertFalse(html.contains("__NAV_"), "仍有未替换的占位符");
        assertTrue(html.contains("<section class=\"inner-group\">"));
        assertTrue(html.contains("data-kind=\"inner\">最新文章</h2>"));
        assertTrue(html.contains("href=\"/archives/hello\""));
        assertTrue(html.contains("href=\"/tags/java\""));
        assertTrue(html.contains("<span class=\"name\">Halo 入门指南</span>"));
        assertTrue(html.contains("data-search=\"halo 入门指南"));
        // 外部站点分组仍然保留
        assertTrue(html.contains("href=\"https://github.com\""));

        // 常规导航与站内导航分成两个面板，顶部模式切换控件在存在站内内容时显示
        int webAt = html.indexOf("<div class=\"mode-panel\" id=\"webPanel\"");
        int siteAt = html.indexOf("<div class=\"mode-panel\" id=\"sitePanel\"");
        assertTrue(webAt > 0 && siteAt > webAt, "两个模式面板需按常规、站内顺序输出");
        assertTrue(html.contains("<section class=\"inner-group\">"));
        assertTrue(html.substring(webAt, siteAt).contains("href=\"https://github.com\""), "外部站点应在常规导航面板");
        assertTrue(html.indexOf("href=\"/archives/hello\"") > siteAt, "站内内容应在站内导航面板");
        assertTrue(html.contains("<div class=\"modes\" id=\"modes\">"), "有站内内容时显示模式切换");
        assertFalse(html.contains("<div class=\"modes\" id=\"modes\" hidden>"));
        assertTrue(html.contains("aria-selected=\"true\" aria-controls=\"webPanel\""), "默认选中常规导航");
        assertTrue(html.contains("data-mode=\"site\" hidden"), "站内面板默认隐藏");
    }

    @Test
    void renderPageHidesModeSwitchWhenNoSiteContent() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        String html = render.renderPage(spec);
        assertTrue(html.contains("<div class=\"modes\" id=\"modes\" hidden>"), "无站内内容时隐藏模式切换");
        assertTrue(html.contains("<div class=\"mode-panel\" id=\"sitePanel\" role=\"tabpanel\" aria-labelledby=\"modeSite\" data-mode=\"site\" hidden>"));
        assertTrue(html.contains("href=\"https://github.com\""));
    }

    @Test
    void renderPageSkipsEmptySiteContentGroupsAndEscapesTitles() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        List<NavSiteContentService.GroupView> groups = List.of(
            new NavSiteContentService.GroupView("<b>空分组</b>", List.of()),
            new NavSiteContentService.GroupView("<script>x</script>", List.of(
                new NavSiteContentService.ItemView("A&B<", "/archives/a"))));

        String html = render.renderPage(spec, groups);
        assertFalse(html.contains("空分组"), "空分组不应输出");
        assertFalse(html.contains("<script>x</script>"));
        assertTrue(html.contains("&lt;script&gt;x&lt;/script&gt;"));
        assertTrue(html.contains("<span class=\"name\">A&amp;B&lt;</span>"));
    }

    @Test
    void siteContentDefaultsAndLimits() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        assertTrue(spec.getSettings().getSiteContent().isEnabled(), "站内内容默认开启");
        assertEquals("最新文章", spec.getSettings().getSiteContent().getPostsTitle());
        assertEquals(12, spec.getSettings().getSiteContent().getMaxPosts());

        NavConfig.SiteContent bad = new NavConfig.SiteContent();
        bad.setMaxPosts(0);
        bad.setMaxTags(51);
        assertThrows(NavValidationException.class, () -> NavValidator.normalizeSiteContent(bad));

        NavConfig.SiteContent tuned = new NavConfig.SiteContent();
        tuned.setPostsTitle("  ");
        tuned.setMaxCategories(0);
        tuned.setMaxTags(30);
        NavConfig.SiteContent normalized = NavValidator.normalizeSiteContent(tuned);
        assertEquals("最新文章", normalized.getPostsTitle());
        assertEquals(12, normalized.getMaxCategories());
        assertEquals(30, normalized.getMaxTags());
        // 未设置的开关保持默认（开启）
        assertTrue(normalized.isPagesEnabled());
    }

    @Test
    void shortNameTruncatesLongTitles() {
        assertEquals("短标题", NavSiteContentService.shortName(" 短标题 "));
        String longTitle = "这是一个非常非常非常非常非常长的文章标题用来测试截断逻辑";
        String shorted = NavSiteContentService.shortName(longTitle);
        assertTrue(shorted.endsWith("…"));
        assertEquals(24, shorted.codePointCount(0, shorted.length()));
    }

    @Test
    void validatorGeneratesDefaultsWhenEnginesEmpty() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        spec.getSettings().setEngines(new ArrayList<>());
        NavValidator.normalize(spec);
        assertEquals(4, spec.getSettings().getEngines().size());
    }
}
