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
}
