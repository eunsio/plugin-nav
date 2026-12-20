package io.github.eunsio.nav;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Sort;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.content.Category;
import run.halo.app.core.extension.content.Post;
import run.halo.app.core.extension.content.SinglePage;
import run.halo.app.core.extension.content.Tag;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * 站内内容聚合：把当前 Halo 站点已发布且公开的文章、独立页面、分类与标签读取出来，
 * 交给 {@link NavRender} 渲染成导航分组，让导航页同时成为「本站内容入口」。
 *
 * <p>只读取公开内容：文章/单页要求带 {@code content.halo.run/published=true} 标签、
 * 不在回收站、{@code spec.visible} 为空或 {@code PUBLIC}；分类/标签跳过已删除对象。</p>
 */
@Service
public class NavSiteContentService {

    private final ReactiveExtensionClient client;

    public NavSiteContentService(ReactiveExtensionClient client) {
        this.client = client;
    }

    /** 导航页上的一条站内内容入口。 */
    public record ItemView(String name, String url) {}

    /** 导航页上的一个站内内容分组。 */
    public record GroupView(String title, List<ItemView> items) {}

    /** 读取配置要求的站内内容分组；出错时返回空列表，不影响外部站点导航的正常渲染。 */
    public Mono<List<GroupView>> load(NavConfig.SiteContent cfg) {
        if (cfg == null || !cfg.isEnabled()) {
            return Mono.just(List.of());
        }
        List<Mono<GroupView>> parts = new ArrayList<>();
        if (cfg.isPostsEnabled() && cfg.getMaxPosts() > 0) {
            parts.add(posts(cfg.getMaxPosts()).map(items -> group(cfg.getPostsTitle(), "最新文章", items)));
        }
        if (cfg.isPagesEnabled() && cfg.getMaxPages() > 0) {
            parts.add(pages(cfg.getMaxPages()).map(items -> group(cfg.getPagesTitle(), "独立页面", items)));
        }
        if (cfg.isCategoriesEnabled() && cfg.getMaxCategories() > 0) {
            parts.add(categories(cfg.getMaxCategories())
                .map(items -> group(cfg.getCategoriesTitle(), "内容分类", items)));
        }
        if (cfg.isTagsEnabled() && cfg.getMaxTags() > 0) {
            parts.add(tags(cfg.getMaxTags()).map(items -> group(cfg.getTagsTitle(), "内容标签", items)));
        }
        if (parts.isEmpty()) {
            return Mono.just(List.of());
        }
        return Mono.zip(parts, results -> {
                List<GroupView> groups = new ArrayList<>(results.length);
                for (Object result : results) {
                    GroupView g = (GroupView) result;
                    if (g != null && !g.items().isEmpty()) {
                        groups.add(g);
                    }
                }
                return groups;
            })
            .onErrorResume(e -> Mono.just(List.of()))
            .defaultIfEmpty(List.of());
    }

    private static GroupView group(String title, String fallback, List<ItemView> items) {
        String name = NavValidator.trim(title);
        return new GroupView(name.isEmpty() ? fallback : name, items);
    }

    private Mono<List<ItemView>> posts(int max) {
        return client
            .listAll(Post.class, publishedSelector(), Sort.unsorted())
            .filter(p -> {
                Post.PostSpec spec = p.getSpec();
                return spec != null
                    && !Post.isRecycled(p.getMetadata())
                    && Post.isPublic(spec)
                    && !Boolean.TRUE.equals(spec.getDeleted())
                    && spec.getTitle() != null
                    && !spec.getTitle().isBlank();
            })
            .sort(Comparator
                .comparing((Post p) -> Boolean.TRUE.equals(p.getSpec().getPinned()) ? 0 : 1)
                .thenComparing(
                    p -> p.getSpec().getPublishTime() == null
                        ? java.time.Instant.EPOCH
                        : p.getSpec().getPublishTime(),
                    Comparator.reverseOrder()))
            .take(max)
            .map(p -> {
                String url = navLink(p.getStatus() == null ? null : p.getStatus().getPermalink(),
                    "/archives/", p.getMetadata().getName());
                return new ItemView(shortName(p.getSpec().getTitle()), url);
            })
            .collectList();
    }

    private Mono<List<ItemView>> pages(int max) {
        return client
            .listAll(SinglePage.class, publishedSelector(), Sort.unsorted())
            .filter(p -> {
                SinglePage.SinglePageSpec spec = p.getSpec();
                return spec != null
                    && !Boolean.TRUE.equals(spec.getDeleted())
                    && (spec.getVisible() == null || spec.getVisible() == Post.VisibleEnum.PUBLIC)
                    && spec.getTitle() != null
                    && !spec.getTitle().isBlank();
            })
            .sort(Comparator.comparing(
                p -> p.getSpec().getPublishTime() == null
                    ? java.time.Instant.EPOCH
                    : p.getSpec().getPublishTime(),
                Comparator.reverseOrder()))
            .take(max)
            .map(p -> {
                String url = navLink(p.getStatus() == null ? null : p.getStatus().getPermalink(),
                    "/pages/", p.getMetadata().getName());
                return new ItemView(shortName(p.getSpec().getTitle()), url);
            })
            .collectList();
    }

    private Mono<List<ItemView>> categories(int max) {
        return client
            .listAll(Category.class, new ListOptions(), Sort.unsorted())
            .filter(c -> {
                Category.CategorySpec spec = c.getSpec();
                return spec != null
                    && c.getMetadata() != null
                    && c.getMetadata().getDeletionTimestamp() == null
                    && !spec.isHideFromList()
                    && spec.getDisplayName() != null
                    && !spec.getDisplayName().isBlank();
            })
            .sort(Comparator.comparing(
                c -> c.getSpec().getPriority() == null ? Integer.MAX_VALUE : c.getSpec().getPriority(),
                Comparator.naturalOrder()))
            .take(max)
            .map(c -> {
                String url = navLink(c.getStatus() == null ? null : c.getStatus().getPermalink(),
                    "/categories/", c.getMetadata().getName());
                return new ItemView(shortName(c.getSpec().getDisplayName()), url);
            })
            .collectList();
    }

    private Mono<List<ItemView>> tags(int max) {
        return client
            .listAll(Tag.class, new ListOptions(), Sort.unsorted())
            .filter(t -> {
                Tag.TagSpec spec = t.getSpec();
                return spec != null
                    && t.getMetadata() != null
                    && t.getMetadata().getDeletionTimestamp() == null
                    && spec.getDisplayName() != null
                    && !spec.getDisplayName().isBlank();
            })
            .sort(Comparator
                .comparing((Tag t) -> {
                    Integer n = t.getStatus() == null ? null : t.getStatus().getPostCount();
                    return n == null ? Integer.MAX_VALUE : n;
                }, Comparator.reverseOrder())
                .thenComparing(t -> t.getMetadata().getName()))
            .take(max)
            .map(t -> {
                String url = navLink(t.getStatus() == null ? null : t.getStatus().getPermalink(),
                    "/tags/", t.getMetadata().getName());
                return new ItemView(shortName(t.getSpec().getDisplayName()), url);
            })
            .collectList();
    }

    private static ListOptions publishedSelector() {
        return ListOptions
            .builder()
            .labelSelector()
            .eq(Post.PUBLISHED_LABEL, "true")
            .end()
            .build();
    }

    private static String navLink(String permalink, String prefix, String name) {
        String link = NavValidator.trim(permalink);
        if (!link.isEmpty()) {
            return link;
        }
        return prefix + (name == null ? "" : name);
    }

    /** 站内标题可能很长，导航卡片上最多显示 24 个字符。 */
    static String shortName(String title) {
        String t = NavValidator.trim(title);
        if (NavValidator.runeLength(t) <= 24) {
            return t;
        }
        return NavValidator.firstRunes(t, 23) + "…";
    }
}
