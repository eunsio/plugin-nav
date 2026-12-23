package io.github.eunsio.nav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 主题 DIY 的服务端规则：默认主题输出与旧版一致、各枚举分支的变量、非法值回落、属性占位符。
 */
class NavThemeTest {

    private final NavRender render = new NavRender();

    @Test
    void defaultThemeOutputMatchesLegacyHardcodedPalette() {
        String css = NavRender.themeCSS();
        assertTrue(css.startsWith(":root{\n"), css);
        assertTrue(css.contains("--accent-light:#3b5bfd;"), css);
        assertTrue(css.contains("--g-dark-b:#0d1016;"), css);
        assertTrue(css.contains("--panel-radius:18px;"), css);
        assertTrue(css.contains("--card-radius:12px;"), css);
        assertTrue(css.contains("--cols:5;"), css);
        assertTrue(css.contains("--page-max:1120px;"), css);
        assertTrue(css.contains("--bg-pattern:none;"), css);
        assertTrue(css.contains("--font-body:system-ui"), css);

        // 旧调用方式（无参）与显式空 theme 输出一致
        NavConfig.Settings empty = new NavConfig.Settings();
        assertEquals(css, NavRender.themeCSS(empty));

        // 默认主题不输出任何属性
        assertEquals("", NavRender.themeAttrs(empty));
    }

    @Test
    void themeCssReflectsColorAndShapeEnums() {
        NavConfig.Settings s = new NavConfig.Settings();
        NavConfig.Theme t = new NavConfig.Theme();
        t.setLight(colors("#112233", "#fafafa", "#eeeeee"));
        t.setDark(colors("#aabbcc", "#101010", "#000000"));
        t.setRadius("lg");
        t.setCard("outline");
        t.setDensity("cozy");
        t.setColumns(6);
        t.setMaxWidth(1440);
        t.setBackground("dots");
        t.setFont("mono");
        s.setTheme(t);

        String css = NavRender.themeCSS(s);
        assertTrue(css.contains("--accent-light:#112233;"), css);
        assertTrue(css.contains("--accent-dark:#aabbcc;"), css);
        assertTrue(css.contains("--g-light-a:#fafafa;"), css);
        assertTrue(css.contains("--g-dark-b:#000000;"), css);
        assertTrue(css.contains("--panel-radius:26px;"), css);
        assertTrue(css.contains("--card-radius:20px;"), css);
        assertTrue(css.contains("--badge-radius:18px;"), css);
        assertTrue(css.contains("--card-bg:transparent;"), css);
        assertTrue(css.contains("--card-bd:var(--line);"), css);
        assertTrue(css.contains("--panel-pad:20px 26px 26px;"), css);
        assertTrue(css.contains("--card-min-h:62px;"), css);
        assertTrue(css.contains("--grid-gap:10px;"), css);
        assertTrue(css.contains("--cols:6;"), css);
        assertTrue(css.contains("--page-max:1440px;"), css);
        assertTrue(css.contains("--bg-pattern:radial-gradient(var(--bg-line) 1.1px, transparent 1.2px);"), css);
        assertTrue(css.contains("--bg-pattern-size:18px 18px, auto, auto;"), css);
        assertTrue(css.contains("--font-body:ui-monospace"), css);

        // 其余圆角 / 卡片 / 密度 / 背景 / 字体分支
        t.setRadius("none");
        t.setCard("solid");
        t.setDensity("compact");
        t.setBackground("plain");
        t.setFont("serif");
        String css2 = NavRender.themeCSS(s);
        assertTrue(css2.contains("--panel-radius:0px;"), css2);
        assertTrue(css2.contains("--card-bg:var(--surface);"), css2);
        assertTrue(css2.contains("--panel-pad:12px 16px 16px;"), css2);
        assertTrue(css2.contains("--bg-grad:none;"), css2);
        assertTrue(css2.contains("--bg-grad-dark:none;"), css2);
        assertTrue(css2.contains("--font-body:Georgia"), css2);
        assertTrue(css2.contains("--bg-pattern:none;"), css2);

        t.setRadius("sm");
        t.setCard("ghost");
        t.setDensity("normal");
        t.setBackground("grid");
        t.setFont("round");
        String css3 = NavRender.themeCSS(s);
        assertTrue(css3.contains("--panel-radius:12px;"), css3);
        assertTrue(css3.contains("--card-bg:transparent;"), css3);
        assertTrue(css3.contains("--card-bd:transparent;"), css3);
        assertTrue(css3.contains("--bg-pattern:repeating-linear-gradient(0deg"), css3);
        assertTrue(css3.contains("--font-body:ui-rounded"), css3);
    }

    @Test
    void invalidThemeValuesFallBackToDefaultsWithoutThrowing() {
        NavConfig.Settings s = new NavConfig.Settings();
        NavConfig.Theme t = new NavConfig.Theme();
        t.setPreset("Bad Preset!");
        t.setDefaultMode("neon");
        t.setLight(colors("red", "#xyz", null));
        t.setDark(colors("url(javascript:alert(1))", "#ABCDEF", "  "));
        t.setRadius("huge");
        t.setCard("glass");
        t.setDensity("tight");
        t.setColumns(99);
        t.setMaxWidth(5000);
        t.setBackground("image");
        t.setFont("comic");
        s.setTheme(t);

        NavValidator.normalizeTheme(t);
        assertEquals("mist", t.getPreset());
        assertEquals("system", t.getDefaultMode());
        assertEquals("#3b5bfd", t.getLight().getAccent());
        assertEquals("#f8fbff", t.getLight().getBgTop());
        assertEquals("#e3e9f4", t.getLight().getBgBottom());
        assertEquals("#8496ff", t.getDark().getAccent());
        assertEquals("#abcdef", t.getDark().getBgTop());
        assertEquals("#0d1016", t.getDark().getBgBottom());
        assertEquals("md", t.getRadius());
        assertEquals("soft", t.getCard());
        assertEquals("normal", t.getDensity());
        assertEquals(0, t.getColumns());
        assertEquals(1120, t.getMaxWidth());
        assertEquals("gradient", t.getBackground());
        assertEquals("system", t.getFont());

        // 渲染端同样不受非法值影响：输出里不会出现用户输入的注入片段
        String css = NavRender.themeCSS(s);
        assertFalse(css.contains("javascript"), css);
        assertFalse(css.contains("url("), css);
        assertTrue(css.contains("--accent-light:#3b5bfd;"), css);
    }

    @Test
    void themeAttrsOnlyEmitNonDefaultFlags() {
        NavConfig.Settings s = new NavConfig.Settings();
        NavConfig.Theme t = new NavConfig.Theme();
        t.setMotion(false);
        s.setTheme(t);
        assertEquals(" data-motion=\"off\"", NavRender.themeAttrs(s));

        t.setMotion(true);
        t.setShowSearch(false);
        assertEquals(" data-search=\"off\"", NavRender.themeAttrs(s));

        t.setShowSearch(true);
        t.setAllowVisitorOverride(false);
        assertEquals(" data-allow-override=\"false\"", NavRender.themeAttrs(s));

        t.setAllowVisitorOverride(true);
        t.setDefaultMode("dark");
        assertEquals(" data-default-mode=\"dark\"", NavRender.themeAttrs(s));

        t.setMotion(false);
        t.setShowSearch(false);
        t.setAllowVisitorOverride(false);
        t.setDefaultMode("light");
        assertEquals(
            " data-motion=\"off\" data-search=\"off\" data-allow-override=\"false\" data-default-mode=\"light\"",
            NavRender.themeAttrs(s));
    }

    @Test
    void normalizeFillsMissingThemeOnSaveButLeavesNullReadable() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        // 默认配置不强制带 theme：旧数据/预置数据读出来仍为 null，渲染按默认
        assertEquals(null, spec.getSettings().getTheme());
        String html = render.renderPage(spec);
        assertTrue(html.contains("<html lang=\"zh-CN\" data-theme=\"light\">"), html.substring(0, 300));
        assertFalse(html.substring(0, 300).contains("data-motion="), "默认主题不应在 html 标签上输出 data-motion");

        // 保存时补全为默认主题
        NavValidator.normalize(spec);
        assertEquals("mist", spec.getSettings().getTheme().getPreset());
        assertEquals("#3b5bfd", spec.getSettings().getTheme().getLight().getAccent());
        assertTrue(spec.getSettings().getTheme().isMotion());
        assertTrue(spec.getSettings().getTheme().isShowSearch());
        assertTrue(spec.getSettings().getTheme().isAllowVisitorOverride());
    }

    @Test
    void renderPageOutputsThemeAttrsAndCssFromSettings() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        NavConfig.Theme t = new NavConfig.Theme();
        t.setLight(colors("#e11d48", "#fff7f8", "#fbe3e9"));
        t.setMotion(false);
        t.setShowSearch(false);
        t.setAllowVisitorOverride(false);
        spec.getSettings().setTheme(t);

        String html = render.renderPage(spec);
        assertFalse(html.contains("__NAV_"), "仍有未替换的占位符");
        assertTrue(html.contains("<html lang=\"zh-CN\" data-theme=\"light\" data-motion=\"off\" data-search=\"off\" data-allow-override=\"false\">"), html.substring(0, 400));
        assertTrue(html.contains("--accent-light:#e11d48;"), "颜色应写入 CSS 变量");
        assertTrue(html.contains("--card-bg:color-mix(in srgb, var(--text) 3.2%, transparent);"));
    }

    @Test
    void themeDefaultPresetConstantAndLexiconAreConsistent() {
        assertEquals("mist", NavValidator.THEME_DEFAULT_PRESET);
        NavConfig.Theme d = NavValidator.defaultTheme();
        assertEquals("mist", d.getPreset());
        assertEquals("#3b5bfd", d.getLight().getAccent());
        assertEquals("md", d.getRadius());
        assertEquals("soft", d.getCard());
        assertEquals("normal", d.getDensity());
        assertEquals(0, d.getColumns());
        assertEquals(1120, d.getMaxWidth());
        assertEquals("gradient", d.getBackground());
        assertEquals("system", d.getFont());
        assertTrue(d.isMotion());
        assertTrue(d.isShowSearch());
        assertTrue(d.isAllowVisitorOverride());
    }

    private static NavConfig.ThemeColors colors(String accent, String bgTop, String bgBottom) {
        NavConfig.ThemeColors c = new NavConfig.ThemeColors();
        c.setAccent(accent);
        c.setBgTop(bgTop);
        c.setBgBottom(bgBottom);
        return c;
    }
}
