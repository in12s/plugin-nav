package cn.in12.nav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NavAiThemeMapperTest {

    private static NavAiRawResult raw(Object output) {
        return new NavAiRawResult(output, List.of(), 120, 80, "STOP");
    }

    private static NavConfig.Theme base() {
        NavConfig.Theme t = NavValidator.defaultTheme();
        t.setAllowVisitorOverride(false);
        return t;
    }

    @Test
    void mapsValidPartialFieldsAndKeepsOthers() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("radius", "lg");
        out.put("card", "outline");
        out.put("density", "cozy");
        out.put("columns", 4);
        out.put("maxWidth", 1280);
        out.put("light", Map.of("accent", "#BE123C"));
        out.put("dark", Map.of("accent", "#FB7185", "bgTop", "#1A1016"));

        NavAiThemeResult result = NavAiThemeMapper.map(raw(out), base());
        NavConfig.Theme t = result.theme();
        assertEquals("custom", t.getPreset(), "有改动时 preset 写 custom");
        assertEquals("lg", t.getRadius());
        assertEquals("outline", t.getCard());
        assertEquals("cozy", t.getDensity());
        assertEquals(4, t.getColumns());
        assertEquals(1280, t.getMaxWidth());
        assertEquals("#be123c", t.getLight().getAccent());
        assertEquals("system", t.getDefaultMode(), "未给出的字段保持原值");
        assertEquals("#f8fbff", t.getLight().getBgTop(), "同组未给出的颜色保持原值");
        assertEquals("#e3e9f4", t.getLight().getBgBottom());
        assertEquals("#fb7185", t.getDark().getAccent());
        assertEquals("#1a1016", t.getDark().getBgTop());
        assertEquals("#0d1016", t.getDark().getBgBottom(), "同组未给出的颜色保持原值");
        assertTrue(t.isMotion());
        assertFalse(t.isAllowVisitorOverride(), "站点策略不受 AI 影响");

        assertEquals(8, result.changes().size());
        assertTrue(result.changes().stream().anyMatch(c ->
            c.field().equals("light.accent") && c.label().equals("浅色主色")
                && c.from().equals("#3b5bfd") && c.to().equals("#be123c")));
        assertTrue(result.changes().stream().anyMatch(c ->
            c.field().equals("radius") && c.from().equals("标准圆角") && c.to().equals("大圆角")));
        assertEquals(120, result.usage().inputTokens());
        assertEquals(80, result.usage().outputTokens());
        assertEquals("STOP", result.finishReason());
    }

    @Test
    void ignoresInvalidUnknownAndInjectedFields() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("radius", "huge");
        out.put("columns", 99);
        out.put("maxWidth", "1280");
        out.put("font", "comic");
        out.put("background", "url(javascript:alert(1))");
        out.put("light", Map.of("accent", "red", "bgTop", "</style><script>alert(1)</script>", "bgBottom", "#fff"));
        out.put("dark", Map.of("accent", "#ABCDEF", "extra", "#000000"));
        out.put("preset", "neon");
        out.put("allowVisitorOverride", false);
        out.put("css", "body{display:none}");
        out.put("groups", List.of(Map.of("name", "x", "items", List.of())));

        NavAiThemeResult result = NavAiThemeMapper.map(raw(out), base());
        NavConfig.Theme t = result.theme();
        assertEquals("custom", t.getPreset(), "preset 不允许模型修改，只由后台写 custom");
        assertFalse(t.isAllowVisitorOverride(), "allowVisitorOverride 不允许模型修改");
        assertEquals("md", t.getRadius());
        assertEquals(0, t.getColumns());
        assertEquals("system", t.getFont());
        assertEquals("gradient", t.getBackground());
        assertEquals("#3b5bfd", t.getLight().getAccent());
        assertEquals("#f8fbff", t.getLight().getBgTop());
        assertEquals("#e3e9f4", t.getLight().getBgBottom(), "#fff 不是 6 位 hex，应被忽略");
        assertEquals("#abcdef", t.getDark().getAccent(), "合法颜色保留并转小写");
        assertEquals("#101319", t.getDark().getBgTop());
        assertEquals(1, result.changes().size(), "只有 dark.accent 合法生效");
        assertTrue(result.warnings().contains("AI 返回的部分字段取值不合法，已忽略并保持原值"));
        assertTrue(result.warnings().contains("AI 返回了主题样式以外的字段，已忽略"));
    }

    @Test
    void unchangedValuesProduceNoChanges() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("radius", "md");
        out.put("light", Map.of("accent", "#3B5BFD"));
        NavAiException e = assertThrows(NavAiException.class, () -> NavAiThemeMapper.map(raw(out), base()));
        assertEquals(422, e.getStatus());
        assertEquals("ai-no-change", e.getCode());
    }

    @Test
    void emptyOrNonObjectOutputIsRejected() {
        NavAiException empty = assertThrows(NavAiException.class, () -> NavAiThemeMapper.map(raw(Map.of()), base()));
        assertEquals(422, empty.getStatus());
        assertEquals("ai-no-change", empty.getCode());

        NavAiException invalid = assertThrows(NavAiException.class, () -> NavAiThemeMapper.map(raw("oops"), base()));
        assertEquals(422, invalid.getStatus());
        assertEquals("ai-invalid-output", invalid.getCode());
    }

    @Test
    void toleratesThemeWrappedOutput() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("theme", Map.of("font", "mono"));
        NavAiThemeResult result = NavAiThemeMapper.map(raw(out), base());
        assertEquals("mono", result.theme().getFont());
    }

    @Test
    void mergeOnCorrectionReportsChangesRelativeToOriginalBase() {
        Map<String, Object> first = new LinkedHashMap<>();
        first.put("radius", "lg");
        first.put("light", Map.of("accent", "#e11d48"));
        NavAiThemeResult initial = NavAiThemeMapper.map(raw(first), base());
        assertEquals(2, initial.changes().size());

        Map<String, Object> fix = new LinkedHashMap<>();
        fix.put("light", Map.of("accent", "#be123c"));
        NavAiThemeResult corrected = NavAiThemeMapper.merge(raw(fix), base(), initial.theme());
        assertEquals("lg", corrected.theme().getRadius(), "修正时未提及的字段保留上次结果");
        assertEquals("#be123c", corrected.theme().getLight().getAccent());
        NavAiThemeResult.Change accent = corrected.changes().stream()
            .filter(c -> c.field().equals("light.accent")).findFirst().orElseThrow();
        assertEquals("#3b5bfd", accent.from(), "from 仍是原始主题的值");
        assertEquals("#be123c", accent.to());
        assertEquals(2, corrected.changes().size(), "改动清单去重，不重复出现同一字段");
    }

    @Test
    void contrastIssuesAndWarnings() {
        Map<String, Object> low = new LinkedHashMap<>();
        low.put("light", Map.of("accent", "#f8fbff", "bgTop", "#f8fbff"));
        low.put("dark", Map.of("accent", "#101319", "bgTop", "#101319"));
        NavConfig.Theme bad = NavAiThemeMapper.map(raw(low), base()).theme();
        List<String> issues = NavAiThemeMapper.contrastIssues(bad);
        assertEquals(2, issues.size());
        assertTrue(issues.get(0).contains("浅色模式"));
        assertTrue(NavAiThemeMapper.needsContrastRetry(bad));
        List<String> warnings = NavAiThemeMapper.contrastWarnings(bad);
        assertEquals(2, warnings.size());
        assertTrue(warnings.get(0).contains("偏低"));

        Map<String, Object> soft = new LinkedHashMap<>();
        soft.put("light", Map.of("accent", "#808a99", "bgTop", "#f8fbff"));
        NavConfig.Theme mild = NavAiThemeMapper.map(raw(soft), base()).theme();
        List<String> mildWarnings = NavAiThemeMapper.contrastWarnings(mild);
        assertEquals(1, mildWarnings.size());
        assertTrue(mildWarnings.get(0).contains("略低"));

        assertTrue(NavAiThemeMapper.contrastIssues(NavValidator.defaultTheme()).isEmpty(), "默认主题应满足 4.5:1");
        assertTrue(NavAiThemeMapper.contrastWarnings(NavValidator.defaultTheme()).isEmpty());
        assertEquals(21.0, NavAiThemeMapper.contrastRatio("bad", "#ffffff"), 0.001);
        assertEquals(21.0, NavAiThemeMapper.contrastRatio("#000000", "#ffffff"), 0.001);
    }

    @Test
    void copyIsDeepAndNullSafe() {
        NavConfig.Theme src = base();
        NavConfig.Theme copy = NavAiThemeMapper.copy(src);
        assertNotNull(copy.getLight());
        copy.getLight().setAccent("#000000");
        copy.setRadius("none");
        assertEquals("#3b5bfd", src.getLight().getAccent(), "修改副本不影响原对象");
        assertEquals("md", src.getRadius());
        NavConfig.Theme blank = NavAiThemeMapper.copy(null);
        assertNotNull(blank, "null 复制为未归一化的空主题，由 normalizeTheme 补默认");
        assertNull(blank.getLight());
        assertNull(blank.getRadius());
        assertEquals("md", NavValidator.normalizeTheme(blank).getRadius(), "归一后补默认值");
    }

    @Test
    void mapsNewEffectFieldsAndSummaryEnvelope() {
        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("defaultMode", "dark");
        changes.put("effectBg", "laser");
        changes.put("interactive", "neon");
        changes.put("speed", "fast");
        changes.put("fxIntensity", "bold");
        changes.put("entrance", "stagger");
        changes.put("card", "glass");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("summary", "  改成深色科技风：激光扫过 + 霓虹描边，速度轻快  ");
        out.put("changes", changes);

        NavAiThemeResult result = NavAiThemeMapper.map(raw(out), base());
        NavConfig.Theme t = result.theme();
        assertEquals("dark", t.getDefaultMode());
        assertEquals("laser", t.getEffectBg());
        assertEquals("neon", t.getInteractive());
        assertEquals("fast", t.getSpeed());
        assertEquals("bold", t.getFxIntensity());
        assertEquals("stagger", t.getEntrance());
        assertEquals("glass", t.getCard());
        assertEquals("改成深色科技风：激光扫过 + 霓虹描边，速度轻快", result.summary());
        assertEquals(7, result.changes().size(), "改动清单包含效果/强度/入场/卡片");
        assertTrue(result.changes().stream().anyMatch(c ->
            c.field().equals("effectBg") && c.label().equals("背景特效")
                && c.from().equals("无") && c.to().equals("激光扫过")));
        assertTrue(result.changes().stream().anyMatch(c ->
            c.field().equals("interactive") && c.label().equals("交互样式")
                && c.from().equals("无") && c.to().equals("霓虹描边")));
        assertTrue(result.changes().stream().anyMatch(c ->
            c.field().equals("speed") && c.label().equals("动画速度")
                && c.from().equals("适中") && c.to().equals("轻快")));
        assertTrue(result.changes().stream().anyMatch(c ->
            c.field().equals("fxIntensity") && c.label().equals("效果强度")
                && c.from().equals("标准") && c.to().equals("强烈")));
        assertTrue(result.changes().stream().anyMatch(c ->
            c.field().equals("entrance") && c.label().equals("入场动效")
                && c.from().equals("无") && c.to().equals("逐项浮现")));
        assertTrue(result.changes().stream().anyMatch(c ->
            c.field().equals("card") && c.from().equals("柔和") && c.to().equals("毛玻璃")));
    }

    @Test
    void legacyFlatOutputStillWorksAndSummaryIsNotCountedUnknown() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("summary", "圆角改大一点");
        out.put("radius", "lg");
        NavAiThemeResult result = NavAiThemeMapper.map(raw(out), base());
        assertEquals("lg", result.theme().getRadius());
        assertEquals("圆角改大一点", result.summary());
        assertFalse(result.warnings().contains("AI 返回了主题样式以外的字段，已忽略"),
            "旧扁平输出中的 summary 不应计为未知字段: " + result.warnings());

        // 非法新枚举值被忽略并警告
        Map<String, Object> bad = new LinkedHashMap<>();
        bad.put("effectBg", "rainbow");
        bad.put("interactive", "explode");
        bad.put("speed", "warp");
        bad.put("fxIntensity", "max");
        bad.put("entrance", "bounce");
        bad.put("radius", "lg");
        NavAiThemeResult r2 = NavAiThemeMapper.map(raw(bad), base());
        assertEquals("none", r2.theme().getEffectBg());
        assertEquals("none", r2.theme().getInteractive());
        assertEquals("normal", r2.theme().getSpeed());
        assertEquals("normal", r2.theme().getFxIntensity());
        assertEquals("none", r2.theme().getEntrance());
        assertTrue(r2.warnings().contains("AI 返回的部分字段取值不合法，已忽略并保持原值"));
        assertEquals(1, r2.changes().size());
    }

    @Test
    void summaryIsSanitizedAndTruncatedAndFallsBackOnCorrection() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("changes", Map.of("effectBg", "laser"));
        NavAiThemeResult r = NavAiThemeMapper.map(raw(out), base());
        assertTrue(NavValidator.runeLength(r.summary()) <= NavAiThemePrompts.MAX_SUMMARY_RUNES);
        assertFalse(r.summary().contains("\n"));
        assertFalse(r.summary().contains("\u0001"));

        // 修正未给 summary 时沿用上一次
        Map<String, Object> fix = new LinkedHashMap<>();
        fix.put("interactive", "neon");
        NavAiThemeResult merged = NavAiThemeMapper.merge(raw(fix), base(), r.theme(), "上一次的说明");
        assertEquals("上一次的说明", merged.summary());

        // 非字符串 summary 忽略
        Map<String, Object> weird = new LinkedHashMap<>();
        weird.put("summary", List.of("x"));
        weird.put("radius", "sm");
        assertEquals("", NavAiThemeMapper.map(raw(weird), base()).summary());
    }

    @Test
    void styleIssuesDetectPlainResultsAndNamedEffects() {
        NavConfig.Theme b = base();

        // 只改深浅/配色 → 命中 S4
        Map<String, Object> plain = new LinkedHashMap<>();
        plain.put("defaultMode", "dark");
        plain.put("light", Map.of("accent", "#0f766e"));
        NavConfig.Theme plainTheme = NavAiThemeMapper.map(raw(plain), b).theme();
        List<String> s4 = NavAiThemeMapper.styleIssues(plainTheme, "做成科技炫酷风", b);
        assertFalse(s4.isEmpty());
        assertTrue(s4.stream().anyMatch(s -> s.contains("只改了配色或深浅模式")));

        // 完全一致的动态组合 → 无问题
        Map<String, Object> good = new LinkedHashMap<>();
        good.put("defaultMode", "dark");
        good.put("effectBg", "laser");
        good.put("interactive", "neon");
        good.put("light", Map.of("accent", "#0f766e"));
        NavConfig.Theme goodTheme = NavAiThemeMapper.map(raw(good), b).theme();
        assertTrue(NavAiThemeMapper.styleIssues(goodTheme, "做成科技炫酷风", b).isEmpty());

        // 有颜色+形状改动，但没有动态特效且 interactive=none → S1
        Map<String, Object> noFx = new LinkedHashMap<>();
        noFx.put("radius", "sm");
        noFx.put("card", "ghost");
        noFx.put("font", "mono");
        NavConfig.Theme noFxTheme = NavAiThemeMapper.map(raw(noFx), b).theme();
        List<String> s1 = NavAiThemeMapper.styleIssues(noFxTheme, "做成科技炫酷风", b);
        assertTrue(s1.stream().anyMatch(s -> s.contains("既没有启用动态背景特效")));

        // 极简/克制类表述不触发风格修正
        assertTrue(NavAiThemeMapper.styleIssues(plainTheme, "做成极简风格，不要动效", b).isEmpty());
        // 只做微调不触发
        assertTrue(NavAiThemeMapper.styleIssues(plainTheme, "保持科技风，只把主色再深一点", b).isEmpty());
        // 非风格描述不触发
        assertTrue(NavAiThemeMapper.styleIssues(plainTheme, "把圆角改成大一点", b).isEmpty());

        // 点名激光但没启用 → S3
        Map<String, Object> noLaser = new LinkedHashMap<>();
        noLaser.put("effectBg", "aurora");
        noLaser.put("interactive", "glow");
        NavConfig.Theme noLaserTheme = NavAiThemeMapper.map(raw(noLaser), b).theme();
        List<String> s3 = NavAiThemeMapper.styleIssues(noLaserTheme, "加个激光扫过效果", b);
        assertTrue(s3.stream().anyMatch(s -> s.contains("激光") && s.contains("laser")));

        // 用户要炫酷但关闭了动效 → S2
        Map<String, Object> reduced = new LinkedHashMap<>();
        reduced.put("effectBg", "laser");
        reduced.put("interactive", "neon");
        reduced.put("reduceMotion", true);
        NavConfig.Theme reducedTheme = NavAiThemeMapper.map(raw(reduced), b).theme();
        assertTrue(NavAiThemeMapper.styleIssues(reducedTheme, "做成酷炫科技风", b).stream()
            .anyMatch(s -> s.contains("减弱动态效果")));

        // 软提示：网格纹理 + 网格脉冲
        Map<String, Object> dup = new LinkedHashMap<>();
        dup.put("background", "grid");
        dup.put("effectBg", "gridpulse");
        NavConfig.Theme dupTheme = NavAiThemeMapper.map(raw(dup), b).theme();
        assertEquals(1, NavAiThemeMapper.styleWarnings(dupTheme).size());
        assertTrue(NavAiThemeMapper.styleWarnings(dupTheme).get(0).contains("网格"));
    }

}
