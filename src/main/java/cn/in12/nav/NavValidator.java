package cn.in12.nav;

import java.net.URI;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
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
    static final int MAX_DESIGNS = 20;
    static final int MAX_DESIGN_NAME_RUNES = 40;
    static final int MAX_DESIGN_DESC_RUNES = 120;
    /** 站内内容自定义分组上限与条目覆盖上限。 */
    static final int MAX_SITE_CUSTOM_GROUPS = 12;
    static final int MAX_SITE_OVERRIDES = 200;
    /** 单个分组自定义条目顺序最多记录的 url 数量。 */
    static final int MAX_SITE_ITEM_ORDER = 50;
    static final int MAX_SITE_BASE_URL = 300;
    private static final Pattern SITE_HOST_RE = Pattern.compile("^[a-z0-9._\\-\\[\\]:]+$");
    /**
     * 内置皮肤白名单。皮肤只声明「用哪套内置表现」，前台由 nav.html 内置的静态 CSS 与固定脚本渲染，
     * 不接受任何外部 CSS / JavaScript 片段（历史上的 customCss / customJs 字段已彻底移除）。
     */
    static final Set<String> THEME_SKINS = Set.of(
        "none", "liquid-glass", "forest-ink", "aurora-night", "dawn-blush", "minimal-mono", "star-tech");
    /** 旧版 6 套预制模板的 preset id，用于把历史配置迁移到等价的内置皮肤。 */
    private static final Set<String> LEGACY_SKIN_PRESETS = Set.of(
        "liquid-glass", "forest-ink", "aurora-night", "dawn-blush", "minimal-mono", "star-tech");
    public static final String THEME_DEFAULT_SKIN = "none";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern HEX_COLOR = Pattern.compile("^#[0-9a-fA-F]{6}$");
    /** 主题模板 id 只记录来源，格式限定为小写字母/数字/连字符，最长 32。 */
    private static final Pattern THEME_PRESET = Pattern.compile("^[a-z0-9-]{1,32}$");
    /** 页面设计 id 格式（小写字母/数字/连字符，最长 32）。 */
    private static final Pattern DESIGN_ID = Pattern.compile("^[a-z0-9-]{1,32}$");

    // 主题默认值（晨雾蓝）
    public static final String THEME_DEFAULT_PRESET = "mist";
    public static final String THEME_DEFAULT_MODE = "system";
    public static final String THEME_DEFAULT_ACCENT = "#3b5bfd";
    public static final String THEME_DEFAULT_BG_TOP = "#f8fbff";
    public static final String THEME_DEFAULT_BG_BOTTOM = "#e3e9f4";
    public static final String THEME_DEFAULT_ACCENT_DARK = "#8496ff";
    public static final String THEME_DEFAULT_BG_TOP_DARK = "#101319";
    public static final String THEME_DEFAULT_BG_BOTTOM_DARK = "#0d1016";
    public static final String THEME_DEFAULT_RADIUS = "md";
    public static final String THEME_DEFAULT_CARD = "soft";
    public static final String THEME_DEFAULT_DENSITY = "normal";
    public static final String THEME_DEFAULT_BACKGROUND = "gradient";
    public static final String THEME_DEFAULT_FONT = "system";
    public static final int THEME_DEFAULT_COLUMNS = 0;
    public static final int THEME_DEFAULT_MAX_WIDTH = 1120;
    public static final String THEME_DEFAULT_EFFECT_BG = "none";
    public static final String THEME_DEFAULT_INTERACTIVE = "none";
    public static final String THEME_DEFAULT_SPEED = "normal";
    public static final String THEME_DEFAULT_FX_INTENSITY = "normal";
    public static final String THEME_DEFAULT_ENTRANCE = "none";

    private static final Set<String> THEME_MODES = Set.of("system", "light", "dark");
    private static final Set<String> THEME_RADII = Set.of("none", "sm", "md", "lg");
    private static final Set<String> THEME_CARDS = Set.of("soft", "outline", "solid", "ghost", "glass");
    private static final Set<String> THEME_DENSITIES = Set.of("compact", "normal", "cozy");
    private static final Set<String> THEME_BACKGROUNDS = Set.of("gradient", "plain", "grid", "dots");
    private static final Set<String> THEME_FONTS = Set.of("system", "serif", "round", "mono");
    private static final Set<Integer> THEME_COLUMNS = Set.of(0, 4, 5, 6);
    private static final Set<Integer> THEME_MAX_WIDTHS = Set.of(960, 1120, 1280, 1440);
    private static final Set<String> THEME_EFFECT_BGS = Set.of(
        "none", "mesh", "bokeh", "vignette", "flow", "blobs", "aurora", "particles",
        "laser", "gridpulse", "scan", "meteor");
    private static final Set<String> THEME_INTERACTIVES = Set.of(
        "none", "lift", "spotlight", "glow", "sheen", "borderflow", "tilt", "neon");
    private static final Set<String> THEME_SPEEDS = Set.of("slow", "normal", "fast");
    private static final Set<String> THEME_FX_INTENSITIES = Set.of("subtle", "normal", "bold");
    private static final Set<String> THEME_ENTRANCES = Set.of("none", "fade", "rise", "stagger");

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
        // 主题：旧配置没有 theme 时补全默认；非法值一律回落默认，不因主题阻断保存
        settings.setTheme(normalizeTheme(settings.getTheme()));
        normalizeDesigns(settings);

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
     * 主题归一：空对象补全为默认主题；颜色必须是 #rrggbb，枚举与数值越界一律回落默认值。
     * 这里不抛异常，保证旧配置、手工改过的 YAML 或过期前端提交都能安全保存。
     */
    public static NavConfig.Theme normalizeTheme(NavConfig.Theme t) {
        if (t == null) {
            t = new NavConfig.Theme();
        }
        String preset = trim(t.getPreset()).toLowerCase();
        t.setPreset(THEME_PRESET.matcher(preset).matches() ? preset : THEME_DEFAULT_PRESET);
        t.setDefaultMode(oneOf(t.getDefaultMode(), THEME_MODES, THEME_DEFAULT_MODE));
        t.setLight(normalizeThemeColors(t.getLight(), THEME_DEFAULT_ACCENT, THEME_DEFAULT_BG_TOP, THEME_DEFAULT_BG_BOTTOM));
        t.setDark(normalizeThemeColors(t.getDark(), THEME_DEFAULT_ACCENT_DARK, THEME_DEFAULT_BG_TOP_DARK, THEME_DEFAULT_BG_BOTTOM_DARK));
        t.setRadius(oneOf(t.getRadius(), THEME_RADII, THEME_DEFAULT_RADIUS));
        t.setCard(oneOf(t.getCard(), THEME_CARDS, THEME_DEFAULT_CARD));
        t.setDensity(oneOf(t.getDensity(), THEME_DENSITIES, THEME_DEFAULT_DENSITY));
        t.setColumns(THEME_COLUMNS.contains(t.getColumns()) ? t.getColumns() : THEME_DEFAULT_COLUMNS);
        t.setMaxWidth(THEME_MAX_WIDTHS.contains(t.getMaxWidth()) ? t.getMaxWidth() : THEME_DEFAULT_MAX_WIDTH);
        t.setBackground(oneOf(t.getBackground(), THEME_BACKGROUNDS, THEME_DEFAULT_BACKGROUND));
        t.setFont(oneOf(t.getFont(), THEME_FONTS, THEME_DEFAULT_FONT));
        t.setEffectBg(oneOf(t.getEffectBg(), THEME_EFFECT_BGS, THEME_DEFAULT_EFFECT_BG));
        t.setInteractive(oneOf(t.getInteractive(), THEME_INTERACTIVES, THEME_DEFAULT_INTERACTIVE));
        t.setSpeed(oneOf(t.getSpeed(), THEME_SPEEDS, THEME_DEFAULT_SPEED));
        t.setFxIntensity(oneOf(t.getFxIntensity(), THEME_FX_INTENSITIES, THEME_DEFAULT_FX_INTENSITY));
        t.setEntrance(oneOf(t.getEntrance(), THEME_ENTRANCES, THEME_DEFAULT_ENTRANCE));
        // 内置皮肤：只接受白名单标识；历史设计若只带旧模板 preset（未显式写 skin），迁移到同名皮肤
        String skin = trim(t.getSkin()).toLowerCase(Locale.ROOT);
        if (!THEME_SKINS.contains(skin)) {
            skin = LEGACY_SKIN_PRESETS.contains(t.getPreset()) ? t.getPreset() : THEME_DEFAULT_SKIN;
        }
        t.setSkin(skin);
        return t;
    }

    /** 返回一份默认主题（与前台默认晨雾蓝一致）。 */
    public static NavConfig.Theme defaultTheme() {
        return normalizeTheme(new NavConfig.Theme());
    }

    /**
     * 页面设计列表归一：补齐空列表、生成非法/重复 id、归一各设计的主题；
     * 仅当 activeDesignId 指向存在的设计且该设计主题与当前主题一致时保留，否则清空。
     */
    static void normalizeDesigns(NavConfig.Settings settings) {
        List<NavConfig.Design> src = settings.getDesigns();
        if (src == null) {
            src = new ArrayList<>();
        }
        if (src.size() > MAX_DESIGNS) {
            throw new NavValidationException("页面设计最多 " + MAX_DESIGNS + " 个");
        }
        List<NavConfig.Design> out = new ArrayList<>(src.size());
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < src.size(); i++) {
            NavConfig.Design d = src.get(i);
            if (d == null) {
                throw new NavValidationException("第 " + (i + 1) + " 个页面设计配置为空");
            }
            String id = trim(d.getId()).toLowerCase(Locale.ROOT);
            if (!DESIGN_ID.matcher(id).matches() || seen.contains(id)) {
                do {
                    id = "d-" + newId();
                } while (seen.contains(id));
            }
            d.setId(id);
            seen.add(id);

            String name = trim(d.getName());
            if (name.isEmpty()) {
                throw new NavValidationException("第 " + (i + 1) + " 个页面设计缺少名称");
            }
            if (runeLength(name) > MAX_DESIGN_NAME_RUNES) {
                throw new NavValidationException("页面设计「" + name + "」名称过长（最多 " + MAX_DESIGN_NAME_RUNES + " 字）");
            }
            d.setName(name);

            String desc = trim(d.getDescription());
            if (runeLength(desc) > MAX_DESIGN_DESC_RUNES) {
                throw new NavValidationException("页面设计「" + name + "」说明过长（最多 " + MAX_DESIGN_DESC_RUNES + " 字）");
            }
            d.setDescription(desc);

            d.setTheme(normalizeTheme(d.getTheme()));

            String updatedAt = trim(d.getUpdatedAt());
            d.setUpdatedAt(updatedAt.length() > 40 ? "" : updatedAt);
            out.add(d);
        }
        settings.setDesigns(out);

        String active = trim(settings.getActiveDesignId());
        NavConfig.Design activeDesign = null;
        for (NavConfig.Design d : out) {
            if (d.getId().equals(active)) {
                activeDesign = d;
                break;
            }
        }
        boolean keep = activeDesign != null && sameTheme(activeDesign.getTheme(), settings.getTheme());
        settings.setActiveDesignId(keep ? active : null);
    }

    /** 比较两份已归一主题是否完全一致（用于判断「使用中」的页面设计是否仍与站点主题一致）。 */
    static boolean sameTheme(NavConfig.Theme a, NavConfig.Theme b) {
        if (a == null || b == null) {
            return a == b;
        }
        return Objects.equals(a.getPreset(), b.getPreset())
            && Objects.equals(a.getDefaultMode(), b.getDefaultMode())
            && sameColors(a.getLight(), b.getLight())
            && sameColors(a.getDark(), b.getDark())
            && Objects.equals(a.getRadius(), b.getRadius())
            && Objects.equals(a.getCard(), b.getCard())
            && Objects.equals(a.getDensity(), b.getDensity())
            && a.getColumns() == b.getColumns()
            && a.getMaxWidth() == b.getMaxWidth()
            && Objects.equals(a.getBackground(), b.getBackground())
            && Objects.equals(a.getFont(), b.getFont())
            && a.isMotion() == b.isMotion()
            && a.isReduceMotion() == b.isReduceMotion()
            && a.isShowSearch() == b.isShowSearch()
            && Objects.equals(a.getEffectBg(), b.getEffectBg())
            && Objects.equals(a.getInteractive(), b.getInteractive())
            && Objects.equals(a.getSpeed(), b.getSpeed())
            && a.isAllowVisitorOverride() == b.isAllowVisitorOverride()
            && Objects.equals(a.getSkin(), b.getSkin());
    }

    private static boolean sameColors(NavConfig.ThemeColors a, NavConfig.ThemeColors b) {
        if (a == null || b == null) {
            return a == b;
        }
        return Objects.equals(a.getAccent(), b.getAccent())
            && Objects.equals(a.getBgTop(), b.getBgTop())
            && Objects.equals(a.getBgBottom(), b.getBgBottom());
    }

    private static NavConfig.ThemeColors normalizeThemeColors(NavConfig.ThemeColors c, String accent, String bgTop, String bgBottom) {
        if (c == null) {
            c = new NavConfig.ThemeColors();
        }
        c.setAccent(themeColor(c.getAccent(), accent));
        c.setBgTop(themeColor(c.getBgTop(), bgTop));
        c.setBgBottom(themeColor(c.getBgBottom(), bgBottom));
        return c;
    }

    private static String themeColor(String v, String fallback) {
        String t = trim(v);
        return isHexColor(t) ? t.toLowerCase() : fallback;
    }

    private static String oneOf(String v, Set<String> allowed, String fallback) {
        String t = trim(v);
        return allowed.contains(t) ? t : fallback;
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
        c.setSiteBaseUrl(siteBaseUrl(c.getSiteBaseUrl()));
        c.setPostsPath(sitePath(c.getPostsPath(), "/archives/"));
        c.setPagesPath(sitePath(c.getPagesPath(), "/pages/"));
        c.setCategoriesPath(sitePath(c.getCategoriesPath(), "/categories/"));
        c.setTagsPath(sitePath(c.getTagsPath(), "/tags/"));

        // 自定义分组：补齐 id、校验标题 / 二级地址 / 条数 / 手动条目
        List<NavConfig.CustomGroup> groups = new ArrayList<>();
        Set<String> seenIds = new LinkedHashSet<>();
        Set<String> seenPaths = new LinkedHashSet<>();
        seenPaths.add(c.getPostsPath());
        seenPaths.add(c.getPagesPath());
        seenPaths.add(c.getCategoriesPath());
        seenPaths.add(c.getTagsPath());
        int customCount = 0;
        List<NavConfig.CustomGroup> rawGroups = c.getCustomGroups() == null ? List.of() : c.getCustomGroups();
        for (NavConfig.CustomGroup g : rawGroups) {
            if (g == null) {
                continue;
            }
            if (++customCount > MAX_SITE_CUSTOM_GROUPS) {
                throw new NavValidationException("站内内容自定义分组不能超过 " + MAX_SITE_CUSTOM_GROUPS + " 个");
            }
            String gid = trim(g.getId());
            if (gid.isEmpty() || gid.length() > 40 || "posts".equals(gid) || "pages".equals(gid)
                || "categories".equals(gid) || "tags".equals(gid) || seenIds.contains(gid)) {
                gid = newId();
            }
            g.setId(gid);
            seenIds.add(gid);
            String title = siteTitle(g.getTitle(), "自定义分组");
            g.setTitle(title);
            String path = sitePath(g.getPath(), null);
            if (path == null) {
                throw new NavValidationException("站内内容分组「" + title + "」的二级地址不能为空");
            }
            if (!seenPaths.add(path)) {
                throw new NavValidationException("站内内容分组二级地址「" + path + "」重复，请为每个分组设置不同的二级地址");
            }
            g.setPath(path);
            g.setEnabled(g.getEnabled() == null || g.getEnabled());
            int max = g.getMaxItems() == null ? 12 : g.getMaxItems();
            if (max == 0) {
                max = 12;
            }
            if (max < 1 || max > 50) {
                throw new NavValidationException("站内内容分组最多显示条数需在 1~50 之间");
            }
            g.setMaxItems(max);
            List<NavConfig.CustomItem> items = new ArrayList<>();
            Set<String> seenItemIds = new LinkedHashSet<>();
            List<NavConfig.CustomItem> rawItems = g.getItems() == null ? List.of() : g.getItems();
            for (NavConfig.CustomItem it : rawItems) {
                if (it == null) {
                    continue;
                }
                if (items.size() >= 50) {
                    throw new NavValidationException("站内内容分组「" + title + "」手动条目不能超过 50 个");
                }
                String name = trim(it.getName());
                if (name.isEmpty()) {
                    throw new NavValidationException("站内内容分组「" + title + "」中有手动条目缺少名称");
                }
                if (runeLength(name) > 24) {
                    throw new NavValidationException("站内内容分组「" + title + "」手动条目名称「" + name + "」过长（最多 24 字）");
                }
                String url = trim(it.getUrl());
                if (!validUrl(url)) {
                    throw new NavValidationException("站内内容分组「" + title + "」手动条目「" + name + "」的链接不合法（需以 http:// 或 https:// 开头）");
                }
                String iid = trim(it.getId());
                if (iid.isEmpty() || iid.length() > 40 || seenItemIds.contains(iid)) {
                    iid = newId();
                }
                it.setId(iid);
                it.setName(name);
                it.setUrl(url);
                it.setHidden(it.getHidden() != null && it.getHidden() ? Boolean.TRUE : null);
                seenItemIds.add(iid);
                items.add(it);
            }
            g.setItems(items);
            groups.add(g);
        }
        c.setCustomGroups(groups);

        // 分组排序：只保留存在的分组键（默认 posts/pages/categories/tags 与自定义分组 id），并补齐缺失项
        List<String> order = new ArrayList<>();
        Set<String> validKeys = new LinkedHashSet<>(List.of("posts", "pages", "categories", "tags"));
        for (NavConfig.CustomGroup g : groups) {
            validKeys.add(g.getId());
        }
        List<String> rawOrder = c.getGroupOrder() == null || c.getGroupOrder().isEmpty()
            ? List.of("posts", "pages", "categories", "tags")
            : c.getGroupOrder();
        for (String k : rawOrder) {
            String key = trim(k);
            if (validKeys.contains(key) && !order.contains(key)) {
                order.add(key);
            }
        }
        for (String k : List.of("posts", "pages", "categories", "tags")) {
            if (!order.contains(k)) {
                order.add(k);
            }
        }
        for (NavConfig.CustomGroup g : groups) {
            if (!order.contains(g.getId())) {
                order.add(g.getId());
            }
        }
        c.setGroupOrder(order);

        // 条目覆盖：隐藏 / 置顶 / 改名 / 改链接
        List<NavConfig.Override> overrides = new ArrayList<>();
        Set<String> seenOvUrls = new LinkedHashSet<>();
        List<NavConfig.Override> rawOverrides = c.getOverrides() == null ? List.of() : c.getOverrides();
        for (NavConfig.Override ov : rawOverrides) {
            if (ov == null) {
                continue;
            }
            if (overrides.size() >= MAX_SITE_OVERRIDES) {
                throw new NavValidationException("站内内容条目覆盖设置不能超过 " + MAX_SITE_OVERRIDES + " 条");
            }
            String url = trim(ov.getUrl());
            if (url.isEmpty() || url.length() > 2048 || !seenOvUrls.add(url)) {
                continue;
            }
            ov.setUrl(url);
            String title = trim(ov.getTitle());
            if (runeLength(title) > 24) {
                throw new NavValidationException("站内内容条目名称「" + title + "」过长（最多 24 字）");
            }
            ov.setTitle(title.isEmpty() ? null : title);
            String link = trim(ov.getLink());
            if (!link.isEmpty() && !validUrl(link)) {
                throw new NavValidationException("站内内容条目「" + (title.isEmpty() ? url : title) + "」的链接不合法（需以 http:// 或 https:// 开头）");
            }
            ov.setLink(link.isEmpty() ? null : link);
            boolean hidden = ov.getHidden() != null && ov.getHidden();
            // 置顶保留三态：true 置顶、false 显式取消内容自带置顶、null 跟随内容
            Boolean pinned = ov.getPinned();
            ov.setHidden(hidden ? Boolean.TRUE : null);
            ov.setPinned(pinned);
            if (hidden || pinned != null || ov.getTitle() != null || ov.getLink() != null) {
                overrides.add(ov);
            }
        }
        c.setOverrides(overrides);

        // 分组内条目自定义顺序：只保留存在的分组键，url 去空白 / 去空 / 去重，单组最多 50 条；全部为空时置 null
        Map<String, List<String>> itemOrders = new LinkedHashMap<>();
        if (c.getItemOrders() != null) {
            for (Map.Entry<String, List<String>> e : c.getItemOrders().entrySet()) {
                String key = trim(e.getKey());
                if (!validKeys.contains(key) || e.getValue() == null) {
                    continue;
                }
                List<String> urls = new ArrayList<>();
                for (String raw : e.getValue()) {
                    String u = trim(raw);
                    if (u.isEmpty() || u.length() > 2048 || urls.contains(u)) {
                        continue;
                    }
                    if (urls.size() >= MAX_SITE_ITEM_ORDER) {
                        break;
                    }
                    urls.add(u);
                }
                if (!urls.isEmpty()) {
                    itemOrders.put(key, urls);
                }
            }
        }
        c.setItemOrders(itemOrders.isEmpty() ? null : itemOrders);
        return c;
    }

    /**
     * 站内分组二级地址（URL 路径前缀）：空值返回 fallback（可为 null 表示必填）；
     * 统一为以小斜杠开头、以斜杠结尾的形式；只允许字母、数字、-、_ 与 /，最长 48 字符。
     */
    static String sitePath(String v, String fallback) {
        String raw = trim(v);
        if (raw.isEmpty()) {
            return fallback;
        }
        String p = raw;
        if (!p.startsWith("/")) {
            p = "/" + p;
        }
        if (!p.endsWith("/")) {
            p = p + "/";
        }
        p = p.replaceAll("/{2,}", "/");
        int len = p.length();
        if (len > 48) {
            throw new NavValidationException("站内内容分组二级地址「" + raw + "」过长（最多 48 个字符）");
        }
        if (!p.matches("^/[a-z0-9_-]+(/[a-z0-9_-]+)*/$") && !p.equals("/")) {
            throw new NavValidationException("站内内容分组二级地址「" + raw + "」不合法，只能包含小写字母、数字、- 与 _，并以 / 开头和结尾");
        }
        return p;
    }

    /**
     * 博客站点地址（站内内容链接的基址）：留空返回空串（使用导航站主域名兜底）；
     * 非空时只接受 http/https 域名，统一整理为 {@code scheme://host[:port]}（小写、去路径 / 查询 / 末尾斜杠、去默认端口）。
     */
    static String siteBaseUrl(String v) {
        String raw = trim(v);
        if (raw.isEmpty()) {
            return "";
        }
        if (raw.length() > MAX_SITE_BASE_URL) {
            throw new NavValidationException("博客站点地址过长（最多 " + MAX_SITE_BASE_URL + " 个字符）");
        }
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isWhitespace(c) || Character.isISOControl(c) || "\"'<>\\`".indexOf(c) >= 0) {
                throw new NavValidationException("博客站点地址不合法（仅支持 http:// 或 https:// 域名，例如 https://liix.cn）");
            }
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        String scheme;
        String rest;
        if (lower.startsWith("http://")) {
            scheme = "http";
            rest = raw.substring(7);
        } else if (lower.startsWith("https://")) {
            scheme = "https";
            rest = raw.substring(8);
        } else {
            if (raw.contains("://")) {
                throw new NavValidationException(SITE_BASE_URL_ERROR);
            }
            scheme = "https";
            rest = raw;
        }
        // 只取 authority（主机[:端口]），忽略路径 / 查询 / 片段
        int cut = -1;
        for (char c : new char[] {'/', '?', '#'}) {
            int idx = rest.indexOf(c);
            if (idx >= 0 && (cut < 0 || idx < cut)) {
                cut = idx;
            }
        }
        String authority = cut >= 0 ? rest.substring(0, cut) : rest;
        if (authority.isEmpty() || authority.indexOf('@') >= 0) {
            throw new NavValidationException(authority.indexOf('@') >= 0
                ? "博客站点地址不合法（不能包含用户名或密码）" : SITE_BASE_URL_ERROR);
        }
        String host;
        int port = -1;
        if (authority.startsWith("[")) {
            int end = authority.indexOf(']');
            if (end < 0) {
                throw new NavValidationException(SITE_BASE_URL_ERROR);
            }
            host = authority.substring(0, end + 1);
            String after = authority.substring(end + 1);
            if (!after.isEmpty()) {
                if (!after.startsWith(":")) {
                    throw new NavValidationException(SITE_BASE_URL_ERROR);
                }
                port = parsePortStrict(after.substring(1));
            }
        } else {
            int colon = authority.lastIndexOf(':');
            if (colon >= 0) {
                if (authority.indexOf(':') != colon) {
                    throw new NavValidationException(SITE_BASE_URL_ERROR);
                }
                host = authority.substring(0, colon);
                port = parsePortStrict(authority.substring(colon + 1));
            } else {
                host = authority;
            }
        }
        host = host.toLowerCase(Locale.ROOT);
        if (!SITE_HOST_RE.matcher(host).matches() || host.startsWith(".") || host.startsWith("-")
            || host.endsWith(".") || host.endsWith("-")) {
            throw new NavValidationException(SITE_BASE_URL_ERROR);
        }
        boolean defaultPort = port < 0
            || ("http".equals(scheme) && port == 80)
            || ("https".equals(scheme) && port == 443);
        return scheme + "://" + host + (defaultPort ? "" : ":" + port);
    }

    private static final String SITE_BASE_URL_ERROR = "博客站点地址不合法（仅支持 http:// 或 https:// 域名，例如 https://liix.cn）";

    /** 严格解析端口：只允许 1~65535 的纯数字，其它一律视为非法地址（返回 -2 交由调用方抛错）。 */
    private static int parsePortStrict(String raw) {
        if (raw == null || raw.isEmpty() || raw.length() > 5 || !raw.chars().allMatch(Character::isDigit)) {
            throw new NavValidationException(SITE_BASE_URL_ERROR);
        }
        int p = Integer.parseInt(raw);
        if (p < 1 || p > 65535) {
            throw new NavValidationException(SITE_BASE_URL_ERROR);
        }
        return p;
    }

    /**
     * 默认博客站点基址：由导航站访问地址推导，只保留主域名（例如 nav.liix.cn → liix.cn），
     * 保留显式非默认端口；IP、localhost 原样保留。host 为空时返回空串。
     */
    static String defaultSiteBase(String scheme, String hostHeader) {
        String s = trim(scheme).toLowerCase(Locale.ROOT);
        if (!"http".equals(s) && !"https".equals(s)) {
            s = "https";
        }
        String h = trim(hostHeader);
        if (h.isEmpty()) {
            return "";
        }
        int at = h.lastIndexOf('@');
        if (at >= 0) {
            h = h.substring(at + 1);
        }
        String host = h;
        int port = -1;
        if (host.startsWith("[")) {
            int end = host.indexOf(']');
            if (end > 0 && end + 1 < host.length() && host.charAt(end + 1) == ':') {
                port = parsePort(host.substring(end + 2));
            }
            if (end > 0) {
                host = host.substring(0, end + 1);
            }
        } else {
            int colon = host.lastIndexOf(':');
            if (colon > 0 && host.indexOf(':') == colon) {
                port = parsePort(host.substring(colon + 1));
                host = host.substring(0, colon);
            }
        }
        host = host.toLowerCase(Locale.ROOT);
        if (!SITE_HOST_RE.matcher(host).matches()) {
            return "";
        }
        String main = mainDomain(host);
        boolean defaultPort = port < 0
            || ("http".equals(s) && port == 80)
            || ("https".equals(s) && port == 443);
        return s + "://" + main + (defaultPort ? "" : ":" + port);
    }

    private static int parsePort(String raw) {
        try {
            int p = Integer.parseInt(raw);
            return p > 0 && p <= 65535 ? p : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** 常见二级公共后缀：这些后缀下需要保留三段（例如 liix.com.cn / example.co.jp）。 */
    private static final Set<String> SECOND_LEVEL_SUFFIXES = Set.of(
        "com.cn", "net.cn", "org.cn", "gov.cn", "edu.cn", "ac.cn",
        "com.hk", "net.hk", "org.hk", "edu.hk", "gov.hk",
        "com.tw", "net.tw", "org.tw", "edu.tw", "gov.tw",
        "com.mo", "net.mo", "org.mo", "edu.mo", "gov.mo",
        "co.jp", "ne.jp", "or.jp", "ac.jp", "go.jp",
        "co.uk", "org.uk", "ac.uk", "gov.uk",
        "com.au", "net.au", "org.au", "edu.au", "gov.au",
        "co.kr", "or.kr", "ac.kr", "go.kr",
        "com.sg", "net.sg", "org.sg", "edu.sg", "gov.sg",
        "com.br", "net.br", "org.br", "com.mx", "com.tr", "com.ru", "com.ua", "co.in", "co.nz", "co.za", "co.id"
    );

    /**
     * 取主机名的主域名：IPv4 / IPv6 / localhost 原样返回；一般域名保留后两段（nav.liix.cn → liix.cn），
     * 命中常见二级公共后缀时保留后三段（blog.liix.com.cn → liix.com.cn）。
     */
    static String mainDomain(String host) {
        String h = trim(host).toLowerCase(Locale.ROOT);
        if (h.isEmpty() || h.startsWith("[") || h.contains(":") || h.equals("localhost")) {
            return h;
        }
        String[] parts = h.split("\\.");
        if (parts.length <= 2) {
            return h;
        }
        // 纯 IPv4：各段均为数字
        boolean ipv4 = parts.length == 4 && java.util.Arrays.stream(parts).allMatch(p -> p.matches("\\d{1,3}"));
        if (ipv4) {
            return h;
        }
        if (parts.length >= 3) {
            String lastTwo = parts[parts.length - 2] + "." + parts[parts.length - 1];
            if (SECOND_LEVEL_SUFFIXES.contains(lastTwo)) {
                return parts[parts.length - 3] + "." + lastTwo;
            }
        }
        return parts[parts.length - 2] + "." + parts[parts.length - 1];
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
