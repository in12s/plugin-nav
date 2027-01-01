package cn.in12.nav;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
    public static final String GROUP = "cn.in12";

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
        /** 是否允许未单独设置图标时，按搜索引擎域名向第三方服务 favicon.im 请求图标（与站点图标开关相互独立，默认关闭）。 */
        private boolean engineFaviconEnabled;
        private List<Engine> engines = new ArrayList<>();
        /** 站内内容聚合：把 Halo 中已发布且公开的文章、独立页面、分类与标签追加为导航分组。 */
        private SiteContent siteContent = new SiteContent();
        /** 主题外观（配色、形状、布局、背景、字体、动效、访客覆盖策略）；为空时按默认主题渲染。 */
        private Theme theme;
        /** 页面设计列表：每个设计保存一套主题样式，可在后台「页面设计」中管理、启用。 */
        private List<Design> designs = new ArrayList<>();
        /** 当前启用的页面设计 id；仅当该设计存在且其主题与当前主题一致时保留。 */
        private String activeDesignId;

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

        public boolean isEngineFaviconEnabled() {
            return engineFaviconEnabled;
        }

        public void setEngineFaviconEnabled(boolean engineFaviconEnabled) {
            this.engineFaviconEnabled = engineFaviconEnabled;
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

        public List<Design> getDesigns() {
            return designs;
        }

        public void setDesigns(List<Design> designs) {
            this.designs = designs;
        }

        public String getActiveDesignId() {
            return activeDesignId;
        }

        public void setActiveDesignId(String activeDesignId) {
            this.activeDesignId = activeDesignId;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "NavDesign")
    public static class Design {

        /** 设计 id（小写字母/数字/连字符，最长 32），保存后由服务端保证唯一。 */
        private String id;
        /** 设计名称（最多 40 字）。 */
        private String name;
        /** 设计说明（最多 120 字）。 */
        private String description;
        /** 该设计保存的主题样式。 */
        private Theme theme;
        /** 最后保存时间（ISO 8601 字符串，仅作展示）。 */
        private String updatedAt;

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

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }

        public Theme getTheme() {
            return theme;
        }

        public void setTheme(Theme theme) {
            this.theme = theme;
        }

        public String getUpdatedAt() {
            return updatedAt;
        }

        public void setUpdatedAt(String updatedAt) {
            this.updatedAt = updatedAt;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "NavSiteContent")
    public static class SiteContent {

        private boolean enabled = true;
        /**
         * 博客站点地址（站内内容链接的基址，如 https://liix.cn）；留空时默认使用导航站主域名
         * （如 nav.liix.cn 只保留 liix.cn），再拼接文章 / 页面 / 分类 / 标签的路径。
         */
        private String siteBaseUrl = "";
        private boolean postsEnabled = true;
        private int maxPosts = 12;
        private String postsTitle = "最新文章";
        /** 最新文章分组的二级地址（URL 路径前缀，以 / 开头并以 / 结尾，例如 /archives/）。 */
        private String postsPath = "/archives/";
        private boolean pagesEnabled = true;
        private int maxPages = 12;
        private String pagesTitle = "独立页面";
        private String pagesPath = "/pages/";
        private boolean categoriesEnabled = true;
        private int maxCategories = 12;
        private String categoriesTitle = "内容分类";
        private String categoriesPath = "/categories/";
        private boolean tagsEnabled = true;
        private int maxTags = 20;
        private String tagsTitle = "内容标签";
        private String tagsPath = "/tags/";
        /** 自定义分组：按二级地址（URL 路径前缀）聚合站内内容，并可手动添加条目。 */
        private List<CustomGroup> customGroups = new ArrayList<>();
        /** 分组在前台的排列顺序：默认分组用 posts / pages / categories / tags，自定义分组用其 id；不在列表中的默认分组视为已删除。 */
        private List<String> groupOrder;
        /** 自动聚合条目的覆盖设置：隐藏、置顶、改名、改链接（只影响导航显示，不改动 Halo 原内容）。 */
        private List<Override> overrides = new ArrayList<>();
        /** 各分组自动聚合条目的自定义顺序：键为分组键（posts/pages/categories/tags 或自定义分组 id），值为条目 url 的有序列表；未列出的条目按默认排序排在后面。 */
        private Map<String, List<String>> itemOrders;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getSiteBaseUrl() {
            return siteBaseUrl;
        }

        public void setSiteBaseUrl(String siteBaseUrl) {
            this.siteBaseUrl = siteBaseUrl;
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

        public String getPostsPath() {
            return postsPath;
        }

        public void setPostsPath(String postsPath) {
            this.postsPath = postsPath;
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

        public String getPagesPath() {
            return pagesPath;
        }

        public void setPagesPath(String pagesPath) {
            this.pagesPath = pagesPath;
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

        public String getCategoriesPath() {
            return categoriesPath;
        }

        public void setCategoriesPath(String categoriesPath) {
            this.categoriesPath = categoriesPath;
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

        public String getTagsPath() {
            return tagsPath;
        }

        public void setTagsPath(String tagsPath) {
            this.tagsPath = tagsPath;
        }

        public List<CustomGroup> getCustomGroups() {
            return customGroups;
        }

        public void setCustomGroups(List<CustomGroup> customGroups) {
            this.customGroups = customGroups;
        }

        public List<String> getGroupOrder() {
            return groupOrder;
        }

        public void setGroupOrder(List<String> groupOrder) {
            this.groupOrder = groupOrder;
        }

        public List<Override> getOverrides() {
            return overrides;
        }

        public void setOverrides(List<Override> overrides) {
            this.overrides = overrides;
        }

        public Map<String, List<String>> getItemOrders() {
            return itemOrders;
        }

        public void setItemOrders(Map<String, List<String>> itemOrders) {
            this.itemOrders = itemOrders;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "NavSiteCustomGroup")
    public static class CustomGroup {

        /** 分组 id（8 位十六进制，保存后由服务端保证唯一）。 */
        private String id;
        /** 分组标题（最多 20 字）。 */
        private String title;
        /** 二级地址（URL 路径前缀，以 / 开头，例如 /notes/）。 */
        private String path;
        /** 是否在前台显示，默认显示。 */
        private Boolean enabled;
        /** 最多显示条数（1~50，默认 12）。 */
        private Integer maxItems;
        /** 手动添加的条目（显示在自动聚合条目之前）。 */
        private List<CustomItem> items = new ArrayList<>();

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }

        public Boolean getEnabled() {
            return enabled;
        }

        public void setEnabled(Boolean enabled) {
            this.enabled = enabled;
        }

        public Integer getMaxItems() {
            return maxItems;
        }

        public void setMaxItems(Integer maxItems) {
            this.maxItems = maxItems;
        }

        public List<CustomItem> getItems() {
            return items;
        }

        public void setItems(List<CustomItem> items) {
            this.items = items;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "NavSiteCustomItem")
    public static class CustomItem {

        private String id;
        private String name;
        private String url;
        /** 是否在前台隐藏（禁用）该手动条目；缺省/空视为显示。 */
        private Boolean hidden;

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

        public Boolean getHidden() {
            return hidden;
        }

        public void setHidden(Boolean hidden) {
            this.hidden = hidden;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "NavSiteOverride")
    public static class Override {

        /** 条目原始链接（自动聚合解析出的 URL），作为覆盖的键。 */
        private String url;
        /** 是否隐藏该条目。 */
        private Boolean hidden;
        /** 是否置顶（排到分组最前）；三态：true 置顶、false 显式取消内容自带置顶、null/缺省跟随内容。 */
        private Boolean pinned;
        /** 覆盖名称；为空不覆盖。 */
        private String title;
        /** 覆盖链接；为空不覆盖。 */
        private String link;

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public Boolean getHidden() {
            return hidden;
        }

        public void setHidden(Boolean hidden) {
            this.hidden = hidden;
        }

        public Boolean getPinned() {
            return pinned;
        }

        public void setPinned(Boolean pinned) {
            this.pinned = pinned;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getLink() {
            return link;
        }

        public void setLink(String link) {
            this.link = link;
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
        /** 卡片样式：soft / outline / solid / ghost / glass（毛玻璃）。 */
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
        /** 是否减弱动态效果：保留基础色彩/透明度过渡，但停用背景特效动画、悬停位移与图标跳动等大幅动态（与系统「减少动态效果」语义一致）。 */
        private boolean reduceMotion;
        /** 是否显示搜索框。 */
        private boolean showSearch = true;
        /** 背景特效：none / 静态（mesh 弥散、bokeh 光斑、vignette 暗角聚光）/ 动态（flow 流动渐变、blobs 漂浮光斑、aurora 极光、particles 粒子、laser 激光扫过、gridpulse 网格脉冲、scan 扫描线、meteor 流星）。 */
        private String effectBg = "none";
        /** 交互样式：none / lift（图标起伏）/ spotlight（指针高亮）/ glow（悬停发光）/ sheen（悬停扫光）/ borderflow（流光描边）/ tilt（3D 倾斜）/ neon（霓虹描边）。 */
        private String interactive = "none";
        /** 动画速度：slow / normal / fast。 */
        private String speed = "normal";
        /** 效果强度：subtle（克制）/ normal（标准）/ bold（强烈）。 */
        private String fxIntensity = "normal";
        /** 入场动效：none / fade（淡入）/ rise（上浮）/ stagger（卡片逐项浮现）。 */
        private String entrance = "none";
        /** 是否允许访客用右上角调色板在本机覆盖配色（保留字段兼容旧配置；现已改为始终按本机保存，不再输出到页面）。 */
        private boolean allowVisitorOverride = true;
        /**
         * 内置皮肤标识（服务端白名单）：none / liquid-glass / forest-ink / aurora-night / dawn-blush / minimal-mono / star-tech。
         * 每套皮肤的表现由 nav.html 内置的静态 CSS 与固定脚本按该标识声明式生成，不接受任何外部 CSS 或脚本片段。
         */
        private String skin;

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

        public boolean isReduceMotion() {
            return reduceMotion;
        }

        public void setReduceMotion(boolean reduceMotion) {
            this.reduceMotion = reduceMotion;
        }

        public boolean isShowSearch() {
            return showSearch;
        }

        public void setShowSearch(boolean showSearch) {
            this.showSearch = showSearch;
        }

        public String getEffectBg() {
            return effectBg;
        }

        public void setEffectBg(String effectBg) {
            this.effectBg = effectBg;
        }

        public String getInteractive() {
            return interactive;
        }

        public void setInteractive(String interactive) {
            this.interactive = interactive;
        }

        public String getSpeed() {
            return speed;
        }

        public void setSpeed(String speed) {
            this.speed = speed;
        }

        public String getFxIntensity() {
            return fxIntensity;
        }

        public void setFxIntensity(String fxIntensity) {
            this.fxIntensity = fxIntensity;
        }

        public String getEntrance() {
            return entrance;
        }

        public void setEntrance(String entrance) {
            this.entrance = entrance;
        }

        public boolean isAllowVisitorOverride() {
            return allowVisitorOverride;
        }

        public void setAllowVisitorOverride(boolean allowVisitorOverride) {
            this.allowVisitorOverride = allowVisitorOverride;
        }

        public String getSkin() {
            return skin;
        }

        public void setSkin(String skin) {
            this.skin = skin;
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
            t.reduceMotion = reduceMotion;
            t.showSearch = showSearch;
            t.effectBg = effectBg;
            t.interactive = interactive;
            t.speed = speed;
            t.fxIntensity = fxIntensity;
            t.entrance = entrance;
            t.allowVisitorOverride = allowVisitorOverride;
            t.skin = skin;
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
