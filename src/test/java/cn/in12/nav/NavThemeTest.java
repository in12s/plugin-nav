package cn.in12.nav;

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
        // body 背景兜底色随深浅切换：浅色取 light.bgTop，深色块内覆盖为 dark.bgBottom
        assertTrue(css.contains("--bg-fallback:#fafafa;"), css);
        assertTrue(css.contains("[data-theme=\"dark\"]{\n  --accent:#aabbcc;\n  --accent-soft:color-mix(in srgb, #aabbcc 14%, transparent);\n  --bg-fallback:#000000;"), css);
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
        t.setCard("bubble");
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
        assertEquals("", NavRender.themeAttrs(s), "访客覆盖开关已移除，不再输出 data-allow-override");

        t.setAllowVisitorOverride(true);
        t.setDefaultMode("dark");
        assertEquals(" data-default-mode=\"dark\"", NavRender.themeAttrs(s));

        t.setMotion(false);
        t.setShowSearch(false);
        t.setAllowVisitorOverride(false);
        t.setDefaultMode("light");
        assertEquals(
            " data-motion=\"off\" data-search=\"off\" data-default-mode=\"light\"",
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
        assertTrue(html.contains("<html lang=\"zh-CN\" data-theme=\"light\" data-motion=\"off\" data-search=\"off\">"), html.substring(0, 400));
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

    @Test
    void effectFieldsNormalizeAndEmitAttrs() {
        NavConfig.Settings s = new NavConfig.Settings();
        NavConfig.Theme t = new NavConfig.Theme();
        s.setTheme(t);
        // 默认不输出效果属性
        assertEquals("", NavRender.themeAttrs(s), "默认主题不应输出效果属性");
        NavConfig.Theme d = NavValidator.normalizeTheme(t);
        assertEquals("none", d.getEffectBg());
        assertEquals("none", d.getInteractive());
        assertEquals("normal", d.getSpeed());

        // 非法值一律回落默认
        t.setEffectBg("rainbow");
        t.setInteractive("explode");
        t.setSpeed("warp");
        NavValidator.normalizeTheme(t);
        assertEquals("none", t.getEffectBg());
        assertEquals("none", t.getInteractive());
        assertEquals("normal", t.getSpeed());
        assertEquals("", NavRender.themeAttrs(s));

        // 合法值输出到 html 属性
        t.setEffectBg("aurora");
        t.setInteractive("spotlight");
        t.setSpeed("fast");
        assertEquals(
            " data-effect-bg=\"aurora\" data-interactive=\"spotlight\" data-speed=\"fast\"",
            NavRender.themeAttrs(s));

        // 与主题一致性比较及深拷贝都需要带上这些字段
        NavConfig.Theme copy = t.copy();
        assertEquals("aurora", copy.getEffectBg());
        assertEquals("spotlight", copy.getInteractive());
        assertEquals("fast", copy.getSpeed());
        assertEquals("normal", copy.getFxIntensity());
        assertEquals("none", copy.getEntrance());
    }

    @Test
    void newEffectEnumsIntensityEntranceGlassNormalizeAndEmitAttrs() {
        NavConfig.Settings s = new NavConfig.Settings();
        NavConfig.Theme t = new NavConfig.Theme();
        s.setTheme(t);

        // 新枚举全部合法且输出到 html 属性
        for (String fx : new String[] {"laser", "gridpulse", "scan", "meteor", "vignette"}) {
            t.setEffectBg(fx);
            assertEquals(fx, NavValidator.normalizeTheme(t).getEffectBg());
        }
        for (String it : new String[] {"sheen", "borderflow", "tilt", "neon"}) {
            t.setInteractive(it);
            assertEquals(it, NavValidator.normalizeTheme(t).getInteractive());
        }
        t.setEffectBg("laser");
        t.setInteractive("neon");
        t.setSpeed("fast");
        t.setFxIntensity("bold");
        t.setEntrance("stagger");
        t.setCard("glass");
        assertEquals(
            " data-effect-bg=\"laser\" data-interactive=\"neon\" data-speed=\"fast\""
                + " data-fx-intensity=\"bold\" data-entrance=\"stagger\" data-card=\"glass\"",
            NavRender.themeAttrs(s));

        // 非法值回落默认且不输出属性
        t.setFxIntensity("max");
        t.setEntrance("bounce");
        NavValidator.normalizeTheme(t);
        assertEquals("normal", t.getFxIntensity());
        assertEquals("none", t.getEntrance());
        assertFalse(NavRender.themeAttrs(s).contains("data-fx-intensity"));
        assertFalse(NavRender.themeAttrs(s).contains("data-entrance"));

        // 玻璃卡片输出低透明底、亮白描边、多层内高光、指针镜面高光与悬停变量；不使用 backdrop-filter（避免嵌套背景模糊拖慢显卡）
        String css = NavRender.themeCSS(s);
        assertTrue(css.contains("--card-bg:color-mix(in srgb, var(--surface) 28%, transparent);"), css);
        assertTrue(css.contains("--card-bd:color-mix(in srgb, #ffffff 55%, transparent);"), css);
        assertTrue(css.contains("--card-blur:none;"), css);
        assertFalse(css.contains("backdrop-filter"), css);
        assertTrue(css.contains("--card-shadow:inset 0 1px 1px rgba(255,255,255,.62)"), css);
        assertTrue(css.contains("--card-shadow:inset 0 1px 1px rgba(255,255,255,.62), inset 0 -1px 1px rgba(255,255,255,.18)"), css);
        assertTrue(css.contains("--card-gloss:linear-gradient(135deg, rgba(255,255,255,.42) 0%, rgba(255,255,255,.1) 26%, rgba(255,255,255,0) 55%, rgba(255,255,255,.14) 100%);"), css);
        assertTrue(css.contains("--card-hover-bg:color-mix(in srgb, var(--accent) 14%, color-mix(in srgb, var(--surface) 40%, transparent));"), css);
        assertTrue(css.contains("--card-hover-bd:color-mix(in srgb, var(--accent) 32%, #ffffff);"), css);
        assertTrue(css.contains("--card-hover-shadow:inset 0 1px 1px rgba(255,255,255,.72)"), css);
        // 默认卡片输出 none 与常规悬停变量
        String def = NavRender.themeCSS(new NavConfig.Settings());
        assertTrue(def.contains("--card-blur:none;"), def);
        assertTrue(def.contains("--card-shadow:none;"), def);
        assertTrue(def.contains("--card-gloss:none;"), def);
        assertTrue(def.contains("--card-hover-bg:color-mix(in srgb, var(--accent) 9%, var(--surface));"), def);
        assertTrue(def.contains("--card-hover-shadow:var(--hover);"), def);
    }

    @Test
    void customScriptIsWrappedAndSkippedInPreviewFrames() {
        NavConfig.Settings s = new NavConfig.Settings();
        NavConfig.Theme t = new NavConfig.Theme();
        t.setCustomJs("window.__navTest = 1;");
        s.setTheme(t);
        String html = NavRender.customScriptHtml(NavValidator.normalizeTheme(t));
        assertTrue(html.contains("window.self!==window.top"), "预览 iframe 内不执行自定义脚本");
        assertTrue(html.contains("'use strict'"), "脚本以严格模式包裹");
        assertTrue(html.contains("try{"), "脚本以 try/catch 隔离错误");
        assertTrue(html.contains("window.__navTest = 1;"), "脚本正文保留");
        // 空脚本不输出
        assertEquals("", NavRender.customScriptHtml(NavValidator.defaultTheme()));
    }

    @Test
    void reduceMotionDefaultsOffAndEmitsAttrWhenEnabled() {
        NavConfig.Settings s = new NavConfig.Settings();
        NavConfig.Theme t = new NavConfig.Theme();
        s.setTheme(t);
        assertFalse(t.isReduceMotion(), "减弱动态效果默认关闭");
        assertEquals("", NavRender.themeAttrs(s), "默认不输出 data-reduce-motion");

        t.setReduceMotion(true);
        assertEquals(" data-reduce-motion=\"on\"", NavRender.themeAttrs(s));

        // 与「启用动效」互不影响，可同时输出
        t.setMotion(false);
        assertEquals(" data-motion=\"off\" data-reduce-motion=\"on\"", NavRender.themeAttrs(s));

        // 规范化保留该字段（与 motion 一致，不因 preset 缺失而丢失）
        NavValidator.normalizeTheme(t);
        assertTrue(t.isReduceMotion());
        assertFalse(t.isMotion());

        // 深拷贝带上新字段
        NavConfig.Theme copy = t.copy();
        assertTrue(copy.isReduceMotion());
        copy.setReduceMotion(false);
        assertTrue(t.isReduceMotion(), "copy 与原对象相互独立");

        // 页面渲染时输出到 <html> 属性
        NavConfig.Spec spec = NavValidator.defaultSpec();
        NavConfig.Theme rt = new NavConfig.Theme();
        rt.setReduceMotion(true);
        spec.getSettings().setTheme(rt);
        String html = render.renderPage(spec);
        assertTrue(html.contains("<html lang=\"zh-CN\" data-theme=\"light\" data-reduce-motion=\"on\">"), html.substring(0, 400));
    }

    private static NavConfig.ThemeColors colors(String accent, String bgTop, String bgBottom) {
        NavConfig.ThemeColors c = new NavConfig.ThemeColors();
        c.setAccent(accent);
        c.setBgTop(bgTop);
        c.setBgBottom(bgBottom);
        return c;
    }
}
