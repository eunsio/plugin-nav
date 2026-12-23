package io.github.eunsio.nav;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.List;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.GVK;

/**
 * 导航站配置：整站外观、搜索引擎与分类/站点数据保存在这个单例自定义模型中（metadata.name = default）。
 */
@GVK(
    group = NavConfig.GROUP,
    version = "v1alpha1",
    kind = "NavConfig",
    plural = "navconfigs",
    singular = "navconfig")
public class NavConfig extends AbstractExtension {

    /** 自定义模型的 GVK group：使用开发者自有域名，不占用 Halo 的 *.halo.run 命名空间。 */
    public static final String GROUP = "eunsio.github.io";

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private Spec spec;

    public Spec getSpec() {
        return spec;
    }

    public void setSpec(Spec spec) {
        this.spec = spec;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "NavConfigSpec")
    public static class Spec {

        private Settings settings;
        private List<Group> groups = new ArrayList<>();
        private String updatedAt;
        private long rev;

        public Settings getSettings() {
            return settings;
        }

        public void setSettings(Settings settings) {
            this.settings = settings;
        }

        public List<Group> getGroups() {
            return groups;
        }

        public void setGroups(List<Group> groups) {
            this.groups = groups;
        }

        public String getUpdatedAt() {
            return updatedAt;
        }

        public void setUpdatedAt(String updatedAt) {
            this.updatedAt = updatedAt;
        }

        public long getRev() {
            return rev;
        }

        public void setRev(long rev) {
            this.rev = rev;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "NavSettings")
    public static class Settings {

        private String title;
        private String footer;
        private String logo;
        private boolean showClock;
        private String iconMode;
        /** 是否允许在未单独设置图标时，按站点域名向第三方服务 favicon.im 请求图标（默认关闭，避免泄露访客访问的站点）。 */
        private boolean faviconEnabled;
        private List<Engine> engines = new ArrayList<>();
        /** 站内内容聚合：把 Halo 中已发布且公开的文章、独立页面、分类与标签追加为导航分组。 */
        private SiteContent siteContent = new SiteContent();
        /** 主题外观（配色、形状、布局、背景、字体、动效、访客覆盖策略）；为空时按默认主题渲染。 */
        private Theme theme;

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getFooter() {
            return footer;
        }

        public void setFooter(String footer) {
            this.footer = footer;
        }

        public String getLogo() {
            return logo;
        }

        public void setLogo(String logo) {
            this.logo = logo;
        }

        public boolean isShowClock() {
            return showClock;
        }

        public void setShowClock(boolean showClock) {
            this.showClock = showClock;
        }

        public String getIconMode() {
            return iconMode;
        }

        public void setIconMode(String iconMode) {
            this.iconMode = iconMode;
        }

        public boolean isFaviconEnabled() {
            return faviconEnabled;
        }

        public void setFaviconEnabled(boolean faviconEnabled) {
            this.faviconEnabled = faviconEnabled;
        }

        public List<Engine> getEngines() {
            return engines;
        }

        public void setEngines(List<Engine> engines) {
            this.engines = engines;
        }

        public SiteContent getSiteContent() {
            return siteContent;
        }

        public void setSiteContent(SiteContent siteContent) {
            this.siteContent = siteContent;
        }

        public Theme getTheme() {
            return theme;
        }

        public void setTheme(Theme theme) {
            this.theme = theme;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "NavSiteContent")
    public static class SiteContent {

        private boolean enabled = true;
        private boolean postsEnabled = true;
        private int maxPosts = 12;
        private String postsTitle = "最新文章";
        private boolean pagesEnabled = true;
        private int maxPages = 12;
        private String pagesTitle = "独立页面";
        private boolean categoriesEnabled = true;
        private int maxCategories = 12;
        private String categoriesTitle = "内容分类";
        private boolean tagsEnabled = true;
        private int maxTags = 20;
        private String tagsTitle = "内容标签";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public boolean isPostsEnabled() {
            return postsEnabled;
        }

        public void setPostsEnabled(boolean postsEnabled) {
            this.postsEnabled = postsEnabled;
        }

        public int getMaxPosts() {
            return maxPosts;
        }

        public void setMaxPosts(int maxPosts) {
            this.maxPosts = maxPosts;
        }

        public String getPostsTitle() {
            return postsTitle;
        }

        public void setPostsTitle(String postsTitle) {
            this.postsTitle = postsTitle;
        }

        public boolean isPagesEnabled() {
            return pagesEnabled;
        }

        public void setPagesEnabled(boolean pagesEnabled) {
            this.pagesEnabled = pagesEnabled;
        }

        public int getMaxPages() {
            return maxPages;
        }

        public void setMaxPages(int maxPages) {
            this.maxPages = maxPages;
        }

        public String getPagesTitle() {
            return pagesTitle;
        }

        public void setPagesTitle(String pagesTitle) {
            this.pagesTitle = pagesTitle;
        }

        public boolean isCategoriesEnabled() {
            return categoriesEnabled;
        }

        public void setCategoriesEnabled(boolean categoriesEnabled) {
            this.categoriesEnabled = categoriesEnabled;
        }

        public int getMaxCategories() {
            return maxCategories;
        }

        public void setMaxCategories(int maxCategories) {
            this.maxCategories = maxCategories;
        }

        public String getCategoriesTitle() {
            return categoriesTitle;
        }

        public void setCategoriesTitle(String categoriesTitle) {
            this.categoriesTitle = categoriesTitle;
        }

        public boolean isTagsEnabled() {
            return tagsEnabled;
        }

        public void setTagsEnabled(boolean tagsEnabled) {
            this.tagsEnabled = tagsEnabled;
        }

        public int getMaxTags() {
            return maxTags;
        }

        public void setMaxTags(int maxTags) {
            this.maxTags = maxTags;
        }

        public String getTagsTitle() {
            return tagsTitle;
        }

        public void setTagsTitle(String tagsTitle) {
            this.tagsTitle = tagsTitle;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "NavEngine")
    public static class Engine {

        private String id;
        private String name;
        private String search;
        private String home;
        private String icon;
        private Boolean enabled;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getSearch() {
            return search;
        }

        public void setSearch(String search) {
            this.search = search;
        }

        public String getHome() {
            return home;
        }

        public void setHome(String home) {
            this.home = home;
        }

        public String getIcon() {
            return icon;
        }

        public void setIcon(String icon) {
            this.icon = icon;
        }

        public Boolean getEnabled() {
            return enabled;
        }

        public void setEnabled(Boolean enabled) {
            this.enabled = enabled;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "NavGroup")
    public static class Group {

        private String id;
        private String name;
        private List<Item> items = new ArrayList<>();
        private boolean disabled;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public List<Item> getItems() {
            return items;
        }

        public void setItems(List<Item> items) {
            this.items = items;
        }

        public boolean isDisabled() {
            return disabled;
        }

        public void setDisabled(boolean disabled) {
            this.disabled = disabled;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "NavItem")
    public static class Item {

        private String id;
        private String name;
        private String url;
        private String icon;
        private String iconHost;
        private String tint;
        private String letterColor;
        private String initial;
        private boolean disabled;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getIcon() {
            return icon;
        }

        public void setIcon(String icon) {
            this.icon = icon;
        }

        public String getIconHost() {
            return iconHost;
        }

        public void setIconHost(String iconHost) {
            this.iconHost = iconHost;
        }

        public String getTint() {
            return tint;
        }

        public void setTint(String tint) {
            this.tint = tint;
        }

        public String getLetterColor() {
            return letterColor;
        }

        public void setLetterColor(String letterColor) {
            this.letterColor = letterColor;
        }

        public String getInitial() {
            return initial;
        }

        public void setInitial(String initial) {
            this.initial = initial;
        }

        public boolean isDisabled() {
            return disabled;
        }

        public void setDisabled(boolean disabled) {
            this.disabled = disabled;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "NavTheme")
    public static class Theme {

        /** 来源模板 id（仅作记录，实际取值以各字段为准）。 */
        private String preset;
        /** 访客首次访问时的深浅模式：system / light / dark。 */
        private String defaultMode;
        /** 浅色模式配色：主色与背景渐变起止色。 */
        private ThemeColors light;
        /** 深色模式配色：主色与背景渐变起止色。 */
        private ThemeColors dark;
        /** 圆角：none / sm / md / lg。 */
        private String radius;
        /** 卡片样式：soft / outline / solid / ghost。 */
        private String card;
        /** 密度：compact / normal / cozy。 */
        private String density;
        /** 宽屏列数：0 表示自动（5 列），可选 4 / 5 / 6。 */
        private int columns;
        /** 页面内容最大宽度：960 / 1120 / 1280 / 1440。 */
        private int maxWidth;
        /** 背景：gradient / plain / grid / dots。 */
        private String background;
        /** 字体栈：system / serif / round / mono。 */
        private String font;
        /** 是否启用过渡与位移动效。 */
        private boolean motion = true;
        /** 是否显示搜索框。 */
        private boolean showSearch = true;
        /** 是否允许访客用右上角调色板在本机覆盖配色。 */
        private boolean allowVisitorOverride = true;

        public String getPreset() {
            return preset;
        }

        public void setPreset(String preset) {
            this.preset = preset;
        }

        public String getDefaultMode() {
            return defaultMode;
        }

        public void setDefaultMode(String defaultMode) {
            this.defaultMode = defaultMode;
        }

        public ThemeColors getLight() {
            return light;
        }

        public void setLight(ThemeColors light) {
            this.light = light;
        }

        public ThemeColors getDark() {
            return dark;
        }

        public void setDark(ThemeColors dark) {
            this.dark = dark;
        }

        public String getRadius() {
            return radius;
        }

        public void setRadius(String radius) {
            this.radius = radius;
        }

        public String getCard() {
            return card;
        }

        public void setCard(String card) {
            this.card = card;
        }

        public String getDensity() {
            return density;
        }

        public void setDensity(String density) {
            this.density = density;
        }

        public int getColumns() {
            return columns;
        }

        public void setColumns(int columns) {
            this.columns = columns;
        }

        public int getMaxWidth() {
            return maxWidth;
        }

        public void setMaxWidth(int maxWidth) {
            this.maxWidth = maxWidth;
        }

        public String getBackground() {
            return background;
        }

        public void setBackground(String background) {
            this.background = background;
        }

        public String getFont() {
            return font;
        }

        public void setFont(String font) {
            this.font = font;
        }

        public boolean isMotion() {
            return motion;
        }

        public void setMotion(boolean motion) {
            this.motion = motion;
        }

        public boolean isShowSearch() {
            return showSearch;
        }

        public void setShowSearch(boolean showSearch) {
            this.showSearch = showSearch;
        }

        public boolean isAllowVisitorOverride() {
            return allowVisitorOverride;
        }

        public void setAllowVisitorOverride(boolean allowVisitorOverride) {
            this.allowVisitorOverride = allowVisitorOverride;
        }

        /** 深拷贝（不共享 light/dark 引用），用于把主题安全复制到提示词、草稿与响应中。 */
        public Theme copy() {
            Theme t = new Theme();
            t.preset = preset;
            t.defaultMode = defaultMode;
            t.light = copyColors(light);
            t.dark = copyColors(dark);
            t.radius = radius;
            t.card = card;
            t.density = density;
            t.columns = columns;
            t.maxWidth = maxWidth;
            t.background = background;
            t.font = font;
            t.motion = motion;
            t.showSearch = showSearch;
            t.allowVisitorOverride = allowVisitorOverride;
            return t;
        }

        private static ThemeColors copyColors(ThemeColors src) {
            ThemeColors c = new ThemeColors();
            if (src != null) {
                c.accent = src.accent;
                c.bgTop = src.bgTop;
                c.bgBottom = src.bgBottom;
            }
            return c;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "NavThemeColors")
    public static class ThemeColors {

        private String accent;
        private String bgTop;
        private String bgBottom;

        public String getAccent() {
            return accent;
        }

        public void setAccent(String accent) {
            this.accent = accent;
        }

        public String getBgTop() {
            return bgTop;
        }

        public void setBgTop(String bgTop) {
            this.bgTop = bgTop;
        }

        public String getBgBottom() {
            return bgBottom;
        }

        public void setBgBottom(String bgBottom) {
            this.bgBottom = bgBottom;
        }
    }
}
