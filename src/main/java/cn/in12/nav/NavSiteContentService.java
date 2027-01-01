package cn.in12.nav;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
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
 * <p>分组完全由 {@link NavConfig.SiteContent} 配置决定：四个默认分组（文章 / 页面 / 分类 / 标签）可改标题、
 * 二级地址（URL 路径前缀）与最多显示条数，也可被删除；用户可新增自定义分组，按二级地址前缀聚合匹配的
 * 站内内容，并可手动添加条目；所有自动聚合条目都可以通过 {@code overrides} 隐藏、置顶、改名或改链接。</p>
 *
 * <p>只读取公开内容：文章/单页要求带 {@code content.halo.run/published=true} 标签、
 * 不在回收站、{@code spec.visible} 为空或 {@code PUBLIC}；分类/标签跳过已删除对象。</p>
 */
@Service
public class NavSiteContentService {

    private static final String KIND_POSTS = "posts";
    private static final String KIND_PAGES = "pages";
    private static final String KIND_CATEGORIES = "categories";
    private static final String KIND_TAGS = "tags";

    /**
     * 聚合结果的缓存时间（秒）：/nav 前台渲染与后台「站内条目」编辑都会读取文章/页面/分类/标签，
     * 短暂缓存可避免每次打开预览都做 4 次全量 listAll；保存导航配置时立即失效。
     */
    static final long CACHE_TTL_SECONDS = 15;

    private final ReactiveExtensionClient client;
    private final long cacheTtlNanos;
    /** 缓存最近一次聚合结果；key 为承载全部内容类型的空标记（内容读取与 SiteContent 配置无关）。 */
    private volatile CachedContent cache;

    @org.springframework.beans.factory.annotation.Autowired
    public NavSiteContentService(ReactiveExtensionClient client, NavConfigService configService) {
        this.client = client;
        this.cacheTtlNanos = CACHE_TTL_SECONDS * 1_000_000_000L;
        if (configService != null) {
            configService.onSaved(this::invalidateCache);
        }
    }


    /** 仅供测试：可注入缓存 TTL（纳秒，0 表示不缓存）。 */
    NavSiteContentService(ReactiveExtensionClient client, long cacheTtlNanos) {
        this.client = client;
        this.cacheTtlNanos = Math.max(0, cacheTtlNanos);
    }

    private record CachedContent(Content content, long expiresAtNanos) {}

    /** 立即清除聚合缓存：保存导航配置或站内内容变化后调用，下一次读取重新聚合。 */
    public void invalidateCache() {
        cache = null;
    }

    /** 导航页上的一条站内内容入口。 */
    public record ItemView(String name, String url) {}

    /** 导航页上的一个站内内容分组；key 为分组标识（posts/pages/categories/tags 或自定义分组 id）。 */
    public record GroupView(String key, String title, List<ItemView> items) {
        public GroupView(String title, List<ItemView> items) {
            this("", title, items);
        }
    }

    /**
     * 后台「站内导航条目」编辑用的条目视图：url 为原始链接（覆盖设置的键），title/link 为覆盖值（可为 null）。
     * pinned 为应用覆盖后的实际置顶状态；contentPinned 为内容自带置顶（用于前端区分「取消置顶」的三态覆盖）。
     * token 为该条目在 itemOrders 中的排序键：自动条目为 url，手动条目为 {@code m:<id>}。
     */
    public record AdminItem(
        String name,
        String url,
        boolean hidden,
        boolean pinned,
        String title,
        String link,
        boolean contentPinned,
        String token
    ) {
        public AdminItem(String name, String url, boolean hidden, boolean pinned, String title, String link) {
            this(name, url, hidden, pinned, title, link, pinned, null);
        }

        public AdminItem(String name, String url, boolean hidden, boolean pinned, String title, String link,
            boolean contentPinned) {
            this(name, url, hidden, pinned, title, link, contentPinned, null);
        }

        /** 排序键：优先取 token，没有时回退 url。 */
        public String sortKey() {
            return token != null && !token.isEmpty() ? token : url;
        }
    }

    /** 后台「站内导航条目」编辑用的分组视图（包含被隐藏的条目，便于重新显示）。 */
    public record AdminGroup(
        String key,
        String kind,
        String title,
        String path,
        boolean enabled,
        int max,
        List<AdminItem> auto,
        List<AdminItem> manual
    ) {}

    private record Entry(String title, String url, String path, boolean pinned) {}

    private record Content(List<Entry> posts, List<Entry> pages, List<Entry> categories, List<Entry> tags) {}

    /** 读取配置要求的站内内容分组；出错时返回空列表，不影响外部站点导航的正常渲染。 */
    public Mono<List<GroupView>> load(NavConfig.SiteContent cfg) {
        return load(cfg, "");
    }

    /**
     * 读取配置要求的站内内容分组，并把自动聚合条目的链接拼接到博客站点基址上：
     * 优先使用配置中的 {@code siteBaseUrl}，留空时使用 {@code fallbackBase}（由请求地址推导的导航站主域名）。
     * 基址为空时保持原始链接（相对路径）。覆盖与排序仍以条目原链接（{@link AdminItem#url()}）为键。
     */
    public Mono<List<GroupView>> load(NavConfig.SiteContent cfg, String fallbackBase) {
        if (cfg == null || !cfg.isEnabled()) {
            return Mono.just(List.of());
        }
        String base = resolveBase(cfg, fallbackBase);
        return loadContent(cfg)
            .map(content -> {
                List<GroupView> groups = new ArrayList<>();
                for (AdminGroup g : buildGroups(cfg, content)) {
                    if (!g.enabled()) {
                        continue;
                    }
                    // 合并手动条目与自动条目，按 itemOrders 的自定义顺序排列（未记录的保持默认顺序）
                    Set<String> manualTokens = new HashSet<>();
                    for (AdminItem it : g.manual()) {
                        manualTokens.add(it.sortKey());
                    }
                    List<AdminItem> combined = new ArrayList<>();
                    combined.addAll(g.manual());
                    combined.addAll(g.auto());
                    List<AdminItem> ordered = sortByItemOrder(combined, itemOrderOf(cfg, g.key()));
                    List<ItemView> items = new ArrayList<>();
                    for (AdminItem it : ordered) {
                        // 手动条目 hidden=true 时在前台隐藏（禁用），后台 inspect 仍返回以便重新启用
                        if (it.hidden()) {
                            continue;
                        }
                        // 自动条目可应用覆盖链接；手动条目始终使用其原始链接
                        boolean manual = manualTokens.contains(it.sortKey());
                        String url;
                        if (manual || it.link() == null || it.link().isEmpty()) {
                            url = manual ? it.url() : joinBase(base, it.url());
                        } else {
                            url = it.link();
                        }
                        items.add(new ItemView(it.name(), url));
                    }
                    if (items.size() > g.max()) {
                        items = new ArrayList<>(items.subList(0, g.max()));
                    }
                    if (!items.isEmpty()) {
                        groups.add(new GroupView(g.key(), g.title(), items));
                    }
                }
                return groups;
            })
            .onErrorResume(e -> Mono.just(List.of()))
            .defaultIfEmpty(List.of());
    }

    /** 后台编辑用：返回当前配置下每个分组聚合出的全部条目（含被隐藏的），不截断条数。 */
    public Mono<List<AdminGroup>> inspect(NavConfig.SiteContent cfg) {
        NavConfig.SiteContent c = cfg == null ? new NavConfig.SiteContent() : cfg;
        return loadContent(c)
            .map(content -> buildGroups(c, content))
            .onErrorResume(e -> Mono.just(List.of()));
    }

    /** 站内链接基址：配置的博客站点地址优先，留空时回退请求推导出的导航站主域名；均为空时返回空串（保持相对链接）。 */
    static String resolveBase(NavConfig.SiteContent cfg, String fallbackBase) {
        if (cfg != null) {
            String configured = NavValidator.trim(cfg.getSiteBaseUrl());
            if (!configured.isEmpty()) {
                try {
                    return NavValidator.siteBaseUrl(configured);
                } catch (NavValidationException e) {
                    // 旧数据中的非法值不阻断渲染，回退默认基址
                }
            }
        }
        return NavValidator.trim(fallbackBase);
    }

    /**
     * 把站内自动条目的路径拼接到基址上：基址为空时原样返回（相对路径）；
     * 基址非空时取条目路径（去主机与查询串）拼为绝对地址，例如 https://liix.cn + /archives/hello。
     */
    static String joinBase(String base, String url) {
        String b = NavValidator.trim(base);
        if (b.isEmpty()) {
            return url;
        }
        String u = NavValidator.trim(url);
        String lower = u.toLowerCase(java.util.Locale.ROOT);
        // 已经是绝对地址的条目（内容自带永久链接）保持原样，只重写相对路径
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return url;
        }
        String path = pathOf(url);
        if (path.isEmpty()) {
            return b;
        }
        while (b.endsWith("/")) {
            b = b.substring(0, b.length() - 1);
        }
        return b + (path.startsWith("/") ? path : "/" + path);
    }

    /* ---------------- 分组构建 ---------------- */

    private List<AdminGroup> buildGroups(NavConfig.SiteContent cfg, Content content) {
        Map<String, NavConfig.Override> ovs = new HashMap<>();
        if (cfg.getOverrides() != null) {
            for (NavConfig.Override ov : cfg.getOverrides()) {
                if (ov != null && ov.getUrl() != null && !ov.getUrl().isBlank()) {
                    ovs.put(ov.getUrl().trim(), ov);
                }
            }
        }
        List<AdminGroup> out = new ArrayList<>();
        for (String key : effectiveOrder(cfg)) {
            AdminGroup g = switch (key) {
                case KIND_POSTS -> defaultGroup(
                    KIND_POSTS, cfg.getPostsTitle(), cfg.getPostsPath(), cfg.isPostsEnabled(),
                    cfg.getMaxPosts(), content.posts(), ovs);
                case KIND_PAGES -> defaultGroup(
                    KIND_PAGES, cfg.getPagesTitle(), cfg.getPagesPath(), cfg.isPagesEnabled(),
                    cfg.getMaxPages(), content.pages(), ovs);
                case KIND_CATEGORIES -> defaultGroup(
                    KIND_CATEGORIES, cfg.getCategoriesTitle(), cfg.getCategoriesPath(),
                    cfg.isCategoriesEnabled(), cfg.getMaxCategories(), content.categories(), ovs);
                case KIND_TAGS -> defaultGroup(
                    KIND_TAGS, cfg.getTagsTitle(), cfg.getTagsPath(), cfg.isTagsEnabled(),
                    cfg.getMaxTags(), content.tags(), ovs);
                default -> {
                    NavConfig.CustomGroup cg = findCustom(cfg, key);
                    yield cg == null ? null : customGroup(cg, content, ovs);
                }
            };
            if (g != null) {
                out.add(applyItemOrder(g, itemOrderOf(cfg, key)));
            }
        }
        return out;
    }

    /** 读取某分组的自定义条目顺序（排序 token 列表），没有配置返回空列表。 */
    private static List<String> itemOrderOf(NavConfig.SiteContent cfg, String key) {
        if (cfg.getItemOrders() == null || key == null) {
            return List.of();
        }
        List<String> list = cfg.getItemOrders().get(key);
        return list == null ? List.of() : list;
    }

    /**
     * 应用分组内条目的自定义顺序：顺序列表中出现的条目按列表先后排在最前，未列出的条目保持默认顺序排在后面。
     * 自动条目与手动条目一起参与排序（手动条目排序 token 为 m:&lt;id&gt;，自动条目为 url）。
     * 一旦存在自定义顺序，即以自定义顺序为准（置顶仅影响未列出的条目）；
     * load（前台）与 inspect（后台）共用同一视图，保证前后台顺序一致。
     */
    private static AdminGroup applyItemOrder(AdminGroup g, List<String> order) {
        if (order == null || order.isEmpty() || (g.auto().isEmpty() && g.manual().isEmpty())) {
            return g;
        }
        List<AdminItem> combined = new ArrayList<>();
        combined.addAll(g.manual());
        combined.addAll(g.auto());
        List<AdminItem> sorted = sortByItemOrder(combined, order);
        List<AdminItem> auto = new ArrayList<>();
        List<AdminItem> manual = new ArrayList<>();
        for (AdminItem it : sorted) {
            if (it.token() != null && it.token().startsWith(MANUAL_TOKEN_PREFIX)) {
                manual.add(it);
            } else {
                auto.add(it);
            }
        }
        return new AdminGroup(g.key(), g.kind(), g.title(), g.path(), g.enabled(), g.max(), auto, manual);
    }

    private static final String MANUAL_TOKEN_PREFIX = "m:";

    /**
     * 按 itemOrders 列表稳定排序：列出 token 的按列表顺序在前，未列出的保持原顺序在后。
     */
    private static List<AdminItem> sortByItemOrder(List<AdminItem> items, List<String> order) {
        if (order == null || order.isEmpty() || items.isEmpty()) {
            return new ArrayList<>(items);
        }
        Map<String, Integer> rank = new HashMap<>();
        int idx = 0;
        for (String raw : order) {
            String key = NavValidator.trim(raw);
            if (key.isEmpty() || rank.containsKey(key)) {
                continue;
            }
            rank.put(key, idx++);
        }
        if (rank.isEmpty()) {
            return new ArrayList<>(items);
        }
        List<AdminItem> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparingInt(it -> rank.getOrDefault(NavValidator.trim(it.sortKey()), Integer.MAX_VALUE)));
        return sorted;
    }

    /** 分组顺序：未配置（null）时按默认四组 + 自定义分组；否则严格按配置顺序（支持删除默认分组）。 */
    static List<String> effectiveOrder(NavConfig.SiteContent cfg) {
        List<String> out = new ArrayList<>();
        if (cfg.getGroupOrder() == null) {
            out.add(KIND_POSTS);
            out.add(KIND_PAGES);
            out.add(KIND_CATEGORIES);
            out.add(KIND_TAGS);
        } else {
            for (String k : cfg.getGroupOrder()) {
                if (k != null && !k.isBlank() && !out.contains(k.trim())) {
                    out.add(k.trim());
                }
            }
        }
        if (cfg.getCustomGroups() != null) {
            for (NavConfig.CustomGroup g : cfg.getCustomGroups()) {
                if (g != null && g.getId() != null && !g.getId().isBlank() && !out.contains(g.getId())) {
                    out.add(g.getId());
                }
            }
        }
        return out;
    }

    private static NavConfig.CustomGroup findCustom(NavConfig.SiteContent cfg, String id) {
        if (cfg.getCustomGroups() == null) {
            return null;
        }
        for (NavConfig.CustomGroup g : cfg.getCustomGroups()) {
            if (g != null && id.equals(g.getId())) {
                return g;
            }
        }
        return null;
    }

    private AdminGroup defaultGroup(
        String kind, String title, String path, boolean enabled, int max, List<Entry> entries,
        Map<String, NavConfig.Override> ovs
    ) {
        List<AdminItem> pinned = new ArrayList<>();
        List<AdminItem> rest = new ArrayList<>();
        for (Entry e : entries) {
            AdminItem it = withOverride(e, ovs, e.pinned());
            (it.pinned() ? pinned : rest).add(it);
        }
        pinned.addAll(rest);
        return new AdminGroup(kind, kind, safeTitle(title), safePath(path, defaultPath(kind)), enabled, max, pinned, List.of());
    }

    private AdminGroup customGroup(NavConfig.CustomGroup g, Content content, Map<String, NavConfig.Override> ovs) {
        String path = safePath(g.getPath(), "/");
        List<AdminItem> pinned = new ArrayList<>();
        List<AdminItem> rest = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (List<Entry> list : List.of(content.posts(), content.pages(), content.categories(), content.tags())) {
            for (Entry e : list) {
                if (e.path() == null || !e.path().startsWith(path)) {
                    continue;
                }
                if (!seen.add(e.url())) {
                    continue;
                }
                AdminItem it = withOverride(e, ovs, e.pinned());
                (it.pinned() ? pinned : rest).add(it);
            }
        }
        pinned.addAll(rest);
        List<AdminItem> manual = new ArrayList<>();
        if (g.getItems() != null) {
            for (NavConfig.CustomItem it : g.getItems()) {
                if (it != null && it.getName() != null && it.getUrl() != null) {
                    boolean hidden = Boolean.TRUE.equals(it.getHidden());
                    manual.add(new AdminItem(shortName(it.getName()), it.getUrl(), hidden, false, null, null, false,
                        MANUAL_TOKEN_PREFIX + it.getId()));
                }
            }
        }
        int max = g.getMaxItems() == null ? 12 : g.getMaxItems();
        boolean enabled = g.getEnabled() == null || g.getEnabled();
        return new AdminGroup(g.getId(), "custom", safeTitle(g.getTitle()), path, enabled, max, pinned, manual);
    }

    private static AdminItem withOverride(Entry e, Map<String, NavConfig.Override> ovs, boolean pinnedByContent) {
        NavConfig.Override ov = ovs.get(e.url());
        boolean hidden = ov != null && Boolean.TRUE.equals(ov.getHidden());
        // 置顶为三态：null/未设置 → 跟随内容自带置顶；true → 置顶；false → 显式取消内容自带置顶
        boolean pinned = ov != null && ov.getPinned() != null ? ov.getPinned() : pinnedByContent;
        String title = ov == null ? "" : NavValidator.trim(ov.getTitle());
        String link = ov == null ? "" : NavValidator.trim(ov.getLink());
        String name = title.isEmpty() ? e.title() : title;
        return new AdminItem(name, e.url(), hidden, pinned, title.isEmpty() ? null : title, link.isEmpty() ? null : link,
            pinnedByContent);
    }

    private static String defaultPath(String kind) {
        return switch (kind) {
            case KIND_POSTS -> "/archives/";
            case KIND_PAGES -> "/pages/";
            case KIND_CATEGORIES -> "/categories/";
            default -> "/tags/";
        };
    }

    private static String safeTitle(String v) {
        String t = NavValidator.trim(v);
        return t.isEmpty() ? "未命名分组" : t;
    }

    private static String safePath(String v, String fallback) {
        String p = NavValidator.trim(v);
        if (p.isEmpty()) {
            return fallback;
        }
        if (!p.startsWith("/")) {
            p = "/" + p;
        }
        if (!p.endsWith("/")) {
            p = p + "/";
        }
        return p;
    }

    /* ---------------- 内容读取 ---------------- */

    private Mono<Content> loadContent(NavConfig.SiteContent cfg) {
        CachedContent hit = cache;
        long now = System.nanoTime();
        if (hit != null && cacheTtlNanos > 0 && now < hit.expiresAtNanos()) {
            return Mono.just(hit.content());
        }
        return Mono.zip(
                posts(safePath(cfg.getPostsPath(), defaultPath(KIND_POSTS))),
                pages(safePath(cfg.getPagesPath(), defaultPath(KIND_PAGES))),
                categories(safePath(cfg.getCategoriesPath(), defaultPath(KIND_CATEGORIES))),
                tags(safePath(cfg.getTagsPath(), defaultPath(KIND_TAGS))))
            .map(t -> new Content(t.getT1(), t.getT2(), t.getT3(), t.getT4()))
            .doOnNext(content -> {
                if (cacheTtlNanos > 0) {
                    cache = new CachedContent(content, System.nanoTime() + cacheTtlNanos);
                }
            });
    }

    private Mono<List<Entry>> posts(String prefix) {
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
                        ? Instant.EPOCH
                        : p.getSpec().getPublishTime(),
                    Comparator.reverseOrder()))
            .map(p -> {
                String url = navLink(p.getStatus() == null ? null : p.getStatus().getPermalink(),
                    prefix, p.getMetadata().getName());
                return new Entry(shortName(p.getSpec().getTitle()), url, pathOf(url),
                    Boolean.TRUE.equals(p.getSpec().getPinned()));
            })
            .collectList();
    }

    private Mono<List<Entry>> pages(String prefix) {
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
                    ? Instant.EPOCH
                    : p.getSpec().getPublishTime(),
                Comparator.reverseOrder()))
            .map(p -> {
                String url = navLink(p.getStatus() == null ? null : p.getStatus().getPermalink(),
                    prefix, p.getMetadata().getName());
                return new Entry(shortName(p.getSpec().getTitle()), url, pathOf(url), false);
            })
            .collectList();
    }

    private Mono<List<Entry>> categories(String prefix) {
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
            .map(c -> {
                String url = navLink(c.getStatus() == null ? null : c.getStatus().getPermalink(),
                    prefix, c.getMetadata().getName());
                return new Entry(shortName(c.getSpec().getDisplayName()), url, pathOf(url), false);
            })
            .collectList();
    }

    private Mono<List<Entry>> tags(String prefix) {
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
            .map(t -> {
                String url = navLink(t.getStatus() == null ? null : t.getStatus().getPermalink(),
                    prefix, t.getMetadata().getName());
                return new Entry(shortName(t.getSpec().getDisplayName()), url, pathOf(url), false);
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

    /** 取链接的路径部分，用于按二级地址（URL 路径前缀）匹配。 */
    static String pathOf(String url) {
        String u = NavValidator.trim(url);
        if (u.isEmpty()) {
            return "";
        }
        if (u.startsWith("http://") || u.startsWith("https://")) {
            try {
                String p = java.net.URI.create(u).getPath();
                return p == null ? "" : p;
            } catch (Exception e) {
                return u;
            }
        }
        return u.startsWith("/") ? u : "/" + u;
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
