package cn.in12.nav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
        // 默认 Logo 不写死根绝对路径：由页内脚本按当前访问路径推导，兼容子路径部署与反向代理域名
        assertFalse(html.contains("src=\"/nav/logo.png\""), "默认 Logo 不应写死根绝对路径");
        assertTrue(html.contains("id=\"brandLogo\""), "应输出 Logo 图片节点");
        assertTrue(html.contains("navDefaultLogo"), "页面应内置按访问路径推导默认 Logo 的脚本");
        assertFalse(html.contains("data:image/png;base64,"), "默认页面不应内联 base64 Logo");
        assertTrue(html.contains("<div class=\"clock\" id=\"clock\">"), "默认显示时钟");
    }

    @Test
    void faviconServiceIsOffByDefaultAndRespectsExplicitIcons() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        NavConfig.Item item = spec.getGroups().get(0).getItems().get(0);
        item.setIconHost("github.com");
        NavConfig.Engine engine = spec.getSettings().getEngines().get(0);
        engine.setHome("https://cn.bing.com");

        assertFalse(spec.getSettings().isFaviconEnabled(), "预置配置默认关闭站点第三方 favicon");
        assertFalse(spec.getSettings().isEngineFaviconEnabled(), "预置配置默认关闭搜索引擎第三方 favicon");
        String off = render.renderPage(spec);
        assertFalse(off.contains("favicon.im"), "关闭时页面不应出现第三方 favicon 地址");

        // 显式设置的图标不受开关影响
        item.setIcon("https://cdn.example.com/gh.png");
        engine.setIcon("https://cdn.example.com/bing.png");
        String explicit = render.renderPage(spec);
        assertTrue(explicit.contains("https://cdn.example.com/gh.png"));
        assertTrue(explicit.contains("https://cdn.example.com/bing.png"));
        assertFalse(explicit.contains("favicon.im"));

        // 只开启「获取站点图标」：站点图标出现，搜索引擎图标不请求
        spec.getSettings().setFaviconEnabled(true);
        item.setIcon("");
        engine.setIcon("");
        String sitesOnly = render.renderPage(spec);
        assertTrue(sitesOnly.contains("https://favicon.im/github.com?size=64"));
        assertFalse(sitesOnly.contains("https://favicon.im/cn.bing.com?size=64"));

        // 只开启「获取搜索引擎图标」：搜索引擎图标出现，站点图标不请求
        spec.getSettings().setFaviconEnabled(false);
        spec.getSettings().setEngineFaviconEnabled(true);
        String enginesOnly = render.renderPage(spec);
        assertFalse(enginesOnly.contains("https://favicon.im/github.com?size=64"));
        assertTrue(enginesOnly.contains("https://favicon.im/cn.bing.com?size=64"));

        // 两个开关都开启：各自获取对应图标
        spec.getSettings().setFaviconEnabled(true);
        String both = render.renderPage(spec);
        assertTrue(both.contains("https://favicon.im/github.com?size=64"));
        assertTrue(both.contains("https://favicon.im/cn.bing.com?size=64"));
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

    @Test
    void rendersWhitelistedSkinAndDesignDataWithoutAnyScriptChannel() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        NavConfig.Theme t = NavValidator.defaultTheme();
        t.setSkin("star-tech");
        spec.getSettings().setTheme(t);

        NavConfig.Design d = new NavConfig.Design();
        d.setId("d-demo");
        d.setName("演示</script>设计");
        d.setDescription("说明");
        d.setTheme(NavValidator.defaultTheme());
        spec.getSettings().setDesigns(new ArrayList<>(List.of(d)));

        String html = render.renderPage(spec);
        assertFalse(html.contains("__NAV_"), "仍有未替换的占位符");
        // 公开页面不再存在任何由配置拼接的样式/脚本块
        assertFalse(html.contains("nav-custom-css"));
        assertFalse(html.contains("nav-custom-js"));
        assertFalse(html.contains("__NAV_CUSTOM"));
        assertFalse(html.contains("customCss"));
        assertFalse(html.contains("customJs"));
        // 内置皮肤只输出白名单标识，静态样式与固定脚本写在模板自身
        assertTrue(html.contains("data-skin=\"star-tech\""), "应输出 data-skin 标识");
        assertTrue(html.contains("html[data-skin=\"star-tech\"]"), "模板应内置 star-tech 静态样式");
        assertTrue(html.contains("id=\"navDesignData\""));
        assertTrue(html.contains("d-demo"));
        assertTrue(html.contains("\\u003c/script>"), "JSON 中的 < 需转义为 \\u003c");
        assertFalse(html.contains("</script>设计"));
    }

    @Test
    void skinIsWhitelistedMigratedFromLegacyPresetAndCompared() {
        // 非法皮肤一律回落默认 none
        NavConfig.Theme bad = NavValidator.defaultTheme();
        bad.setSkin("<script>alert(1)</script>");
        assertEquals("none", NavValidator.normalizeTheme(bad).getSkin());

        // 合法皮肤大小写与空白归一
        NavConfig.Theme ok = NavValidator.defaultTheme();
        ok.setSkin("  STAR-TECH  ");
        assertEquals("star-tech", NavValidator.normalizeTheme(ok).getSkin());

        // 旧设计只带模板 preset（未写 skin）→ 迁移到同名皮肤；非模板 preset 不迁移
        NavConfig.Theme legacy = new NavConfig.Theme();
        legacy.setPreset("liquid-glass");
        assertEquals("liquid-glass", NavValidator.normalizeTheme(legacy).getSkin());

        NavConfig.Theme mist = new NavConfig.Theme();
        mist.setPreset("mist");
        assertEquals("none", NavValidator.normalizeTheme(mist).getSkin());

        // 显式 skin 优先于 preset
        NavConfig.Theme explicit = new NavConfig.Theme();
        explicit.setPreset("mist");
        explicit.setSkin("aurora-night");
        assertEquals("aurora-night", NavValidator.normalizeTheme(explicit).getSkin());

        // 皮肤不同则不再视为同一主题（「使用中」关联会清除）
        NavConfig.Spec spec = NavValidator.defaultSpec();
        NavConfig.Theme base = NavValidator.defaultTheme();
        base.setSkin("forest-ink");
        spec.getSettings().setTheme(base.copy());
        spec.getSettings().setActiveDesignId("d-skin");
        NavConfig.Design d = new NavConfig.Design();
        d.setId("d-skin");
        d.setName("皮肤");
        d.setTheme(base.copy());
        spec.getSettings().setDesigns(new ArrayList<>(List.of(d)));
        NavValidator.normalize(spec);
        assertEquals("d-skin", spec.getSettings().getActiveDesignId());
        spec.getSettings().getTheme().setSkin("dawn-blush");
        NavValidator.normalize(spec);
        assertEquals(null, spec.getSettings().getActiveDesignId());
    }

    @Test
    void legacyCustomCodeFieldsAreDroppedOnSave() throws Exception {
        // 模拟旧客户端仍在 settings.theme 里提交 customCss / customJs：宽容反序列化后不保留、不落库、不进入页面
        ObjectMapper mapper = new ObjectMapper();
        ObjectNode root = (ObjectNode) mapper.readTree(mapper.writeValueAsString(NavValidator.defaultSpec()));
        ObjectNode settings = (ObjectNode) root.get("settings");
        ObjectNode theme;
        if (settings.get("theme") instanceof ObjectNode t) {
            theme = t;
        } else {
            theme = settings.putObject("theme");
        }
        theme.put("customCss", ".secret-css-token{display:none}");
        theme.put("customJs", "window.__secret_js_token__=1");
        theme.put("skin", "star-tech");
        ObjectMapper lenient = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        NavConfig.Spec spec = lenient.treeToValue(root, NavConfig.Spec.class);
        NavValidator.normalize(spec);

        String saved = mapper.writeValueAsString(spec);
        assertFalse(saved.contains("customCss"));
        assertFalse(saved.contains("customJs"));
        assertFalse(saved.contains("secret-css-token"));
        assertFalse(saved.contains("secret_js_token"));

        String html = render.renderPage(spec);
        assertFalse(html.contains("secret-css-token"), "CSS 不应进入页面");
        assertFalse(html.contains("secret_js_token"), "JS 不应进入页面");
        assertFalse(html.contains("nav-custom-css"));
        assertFalse(html.contains("nav-custom-js"));
        assertTrue(html.contains("data-skin=\"star-tech\""), "只保留白名单内的皮肤标识");
    }

    @Test
    void defaultLogoIsDerivedFromPagePathAndCustomLogoIsKept() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        assertEquals("", NavRender.logoAttr(spec.getSettings()), "默认 Logo 不写死 src，由页内脚本按访问路径推导");
        assertEquals("data:,", NavRender.faviconHref(spec.getSettings()), "默认图标先占位，随后由脚本同步");
        assertTrue(NavRender.builtinLogoPng().length < 30_000, "内置页面 Logo 应保持轻量");

        spec.getSettings().setLogo("https://example.com/my-logo.png");
        assertEquals(" src=\"https://example.com/my-logo.png\"", NavRender.logoAttr(spec.getSettings()));
        assertEquals("https://example.com/my-logo.png", NavRender.faviconHref(spec.getSettings()));
        String html = render.renderPage(spec);
        assertTrue(html.contains("id=\"brandLogo\" src=\"https://example.com/my-logo.png\""));
        assertTrue(html.contains("id=\"favicon\" href=\"https://example.com/my-logo.png\""));
        assertTrue(NavRender.defaultLogoData().startsWith("data:image/png;base64,"));
    }
}
