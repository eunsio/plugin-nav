package run.halo.nav;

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
    void renderAdminInjectsBootConfigAndFooter() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        spec.getSettings().setFooter("Copyright example.com");
        String html = render.renderAdmin(spec);
        assertFalse(html.contains("__NAV_"), "仍有未替换的占位符");
        assertFalse(html.contains("<!--NAV_BOOT-->"));
        assertFalse(html.contains("<!--SITE_FOOTER-->"));
        assertTrue(html.contains("window.NAV_API_BASE = '" + NavRender.CONSOLE_API_BASE + "';"));
        assertTrue(html.contains("window.NAV_PUBLIC_URL = '/nav';"));
        assertTrue(html.contains("<a href=\"https://example.com\">example.com</a>"));
        assertTrue(html.contains("data:image/png;base64,"));
        assertTrue(html.contains("<style id=\"site-theme\">"));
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
    void validatorGeneratesDefaultsWhenEnginesEmpty() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        spec.getSettings().setEngines(new ArrayList<>());
        NavValidator.normalize(spec);
        assertEquals(4, spec.getSettings().getEngines().size());
    }
}
