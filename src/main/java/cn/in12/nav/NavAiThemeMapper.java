package cn.in12.nav;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.springframework.http.HttpStatus;

/**
 * 把模型返回的主题样式 JSON「宽容合并」到当前主题：
 * 只接受 {@link NavConfig.Theme} 的白名单字段，非法值/未知字段（含任何 CSS/脚本/站点数据）一律忽略并记警告；
 * 模型没给出的字段保持原值（局部合并），改动清单在合并完成后相对基准主题逐项比对得到。
 * 同时计算配色对比度问题、风格丰富度问题（用于自动修正一次）与软提示。纯数据逻辑，不依赖 AI Foundation 类型，便于单元测试。
 */
final class NavAiThemeMapper {

    /** 允许模型修改的字段（不含 preset / allowVisitorOverride / customCss / customJs：前者是来源与站点策略，后两者是管理员手写代码）。 */
    private static final Set<String> KNOWN_FIELDS = Set.of(
        "defaultMode", "light", "dark", "radius", "card", "density",
        "columns", "maxWidth", "background", "font", "motion", "reduceMotion", "showSearch",
        "effectBg", "interactive", "speed", "fxIntensity", "entrance");

    private static final Set<String> MODES = Set.of("system", "light", "dark");
    private static final Set<String> RADII = Set.of("none", "sm", "md", "lg");
    private static final Set<String> CARDS = Set.of("soft", "outline", "solid", "ghost", "glass");
    private static final Set<String> DENSITIES = Set.of("compact", "normal", "cozy");
    private static final Set<String> BACKGROUNDS = Set.of("gradient", "plain", "grid", "dots");
    private static final Set<String> FONTS = Set.of("system", "serif", "round", "mono");
    private static final Set<Integer> COLUMNS = Set.of(0, 4, 5, 6);
    private static final Set<Integer> MAX_WIDTHS = Set.of(960, 1120, 1280, 1440);
    private static final Set<String> COLOR_KEYS = Set.of("accent", "bgTop", "bgBottom");
    private static final Set<String> EFFECT_BGS = Set.of(
        "none", "mesh", "bokeh", "vignette", "flow", "blobs", "aurora", "particles",
        "laser", "gridpulse", "scan", "meteor");
    private static final Set<String> INTERACTIVES = Set.of(
        "none", "lift", "spotlight", "glow", "sheen", "borderflow", "tilt", "neon");
    private static final Set<String> SPEEDS = Set.of("slow", "normal", "fast");
    private static final Set<String> FX_INTENSITIES = Set.of("subtle", "normal", "bold");
    private static final Set<String> ENTRANCES = Set.of("none", "fade", "rise", "stagger");
    /** 动态背景特效（风格校验时计入「有动效」）。 */
    private static final Set<String> DYNAMIC_BGS = Set.of(
        "flow", "blobs", "aurora", "particles", "laser", "gridpulse", "scan", "meteor");

    /** 建议达到的对比度（自动修正一次的目标）与最低可接受对比度。 */
    static final double CONTRAST_TARGET = 4.5;
    static final double CONTRAST_MIN = 3.0;

    /** 改动清单的字段顺序（与主题页控件顺序一致）。 */
    private static final String[] CHANGE_FIELDS = {
        "light.accent", "light.bgTop", "light.bgBottom",
        "dark.accent", "dark.bgTop", "dark.bgBottom",
        "defaultMode", "background", "effectBg", "interactive", "speed", "fxIntensity", "entrance",
        "radius", "card", "density", "columns", "maxWidth", "font", "motion", "reduceMotion", "showSearch"
    };

    /* ---------------- 风格丰富度关键词 ---------------- */
    private static final List<String> AURA_WORDS = List.of(
        "科技", "炫酷", "酷炫", "赛博", "未来", "科幻", "霓虹", "激光", "扫光", "扫过", "流光", "闪烁", "梦幻",
        "仙气", "极光", "星空", "宇宙", "流星", "粒子", "灵动", "动感", "活泼", "高级感", "质感", "玻璃", "液态",
        "机甲", "暗黑", "氛围", "炫", "酷", "tech", "cyber", "neon", "laser", "futuristic", "aurora", "meteor",
        "particles", "glass", "glow", "dreamy");
    private static final List<String> CALM_WORDS = List.of(
        "极简", "简约", "素雅", "纯净", "安静", "克制", "性冷淡", "不要动画", "不要动效", "无动效", "关闭动效", "素净",
        "minimal", "plain", "calm");
    private static final List<String> NARROW_WORDS = List.of(
        "只改", "只调", "只要", "仅改", "仅调", "不要改", "不变", "微调", "稍微", "再深", "再亮", "再暗", "再淡",
        "加深", "调深", "调亮", "去掉", "删掉", "移除");

    /** 用户点名的具体效果词 → 对应应启用的字段（未启用则在风格修正中提示）。 */
    private record NamedEffect(String name, List<String> words, Predicate<NavConfig.Theme> satisfied) {}

    private static final List<NamedEffect> NAMED_EFFECTS = List.of(
        new NamedEffect("激光扫过（effectBg=laser）", List.of("激光", "laser"),
            t -> "laser".equals(t.getEffectBg())),
        new NamedEffect("扫描线（effectBg=scan 或 gridpulse）", List.of("扫描线", "扫描", "scan"),
            t -> "scan".equals(t.getEffectBg()) || "gridpulse".equals(t.getEffectBg())),
        new NamedEffect("流星（effectBg=meteor）", List.of("流星", "meteor"),
            t -> "meteor".equals(t.getEffectBg())),
        new NamedEffect("极光（effectBg=aurora）", List.of("极光", "aurora"),
            t -> "aurora".equals(t.getEffectBg())),
        new NamedEffect("粒子（effectBg=particles）", List.of("粒子", "particle"),
            t -> "particles".equals(t.getEffectBg())),
        new NamedEffect("扫光（interactive=sheen）", List.of("扫光", "sheen"),
            t -> "sheen".equals(t.getInteractive())),
        new NamedEffect("流光描边（interactive=borderflow）", List.of("流光描边", "边框流光", "borderflow"),
            t -> "borderflow".equals(t.getInteractive())),
        new NamedEffect("3D 倾斜（interactive=tilt）", List.of("倾斜", "3d", "tilt"),
            t -> "tilt".equals(t.getInteractive())),
        new NamedEffect("霓虹描边（interactive=neon）", List.of("霓虹描边", "neon"),
            t -> "neon".equals(t.getInteractive())),
        new NamedEffect("毛玻璃卡片（card=glass）", List.of("毛玻璃", "玻璃卡片", "玻璃拟态"),
            t -> "glass".equals(t.getCard())),
        new NamedEffect("逐项浮现/入场动效（entrance）", List.of("逐项浮现", "错落", "进场", "入场", "stagger"),
            t -> "fade".equals(t.getEntrance()) || "rise".equals(t.getEntrance()) || "stagger".equals(t.getEntrance()))
    );

    private NavAiThemeMapper() {}

    /** 首次生成：以 base 为合并基准，返回合并后的完整主题与相对 base 的改动。 */
    static NavAiThemeResult map(NavAiRawResult raw, NavConfig.Theme base) {
        return merge(raw, base, base, "");
    }

    /**
     * 把模型输出合并到 current（合并起点），改动清单相对 base 计算（修正时 current 是上一次结果）。
     */
    static NavAiThemeResult merge(NavAiRawResult raw, NavConfig.Theme base, NavConfig.Theme current) {
        return merge(raw, base, current, "");
    }

    /**
     * 同上，fallbackSummary 为上一次结果的一句话说明：本次修正未返回 summary 时沿用。
     */
    static NavAiThemeResult merge(NavAiRawResult raw, NavConfig.Theme base, NavConfig.Theme current, String fallbackSummary) {
        List<String> warnings = collectWarnings(raw);
        String finishReason = finishReason(raw);

        Parsed parsed = parseOutput(raw.output());
        if (parsed == null) {
            throw new NavAiException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "ai-invalid-output",
                "模型没有返回可用的主题样式，请重试；若持续失败请调整描述或更换模型");
        }
        Map<?, ?> map = parsed.fields();

        NavConfig.Theme baseTheme = NavValidator.normalizeTheme(copy(base));
        NavConfig.Theme theme = NavValidator.normalizeTheme(copy(current));
        int invalid = 0;
        int unknown = 0;

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = entry.getKey() == null ? "" : String.valueOf(entry.getKey());
            Object value = entry.getValue();
            if (!KNOWN_FIELDS.contains(key)) {
                unknown++;
                continue;
            }
            switch (key) {
                case "light", "dark" -> invalid += mergeColors(
                    "light".equals(key) ? theme.getLight() : theme.getDark(), value);
                case "defaultMode" -> invalid += mergeEnum(theme.getDefaultMode(), value, MODES, theme::setDefaultMode);
                case "radius" -> invalid += mergeEnum(theme.getRadius(), value, RADII, theme::setRadius);
                case "card" -> invalid += mergeEnum(theme.getCard(), value, CARDS, theme::setCard);
                case "density" -> invalid += mergeEnum(theme.getDensity(), value, DENSITIES, theme::setDensity);
                case "background" -> invalid += mergeEnum(theme.getBackground(), value, BACKGROUNDS, theme::setBackground);
                case "font" -> invalid += mergeEnum(theme.getFont(), value, FONTS, theme::setFont);
                case "columns" -> invalid += mergeInt(theme.getColumns(), value, COLUMNS, theme::setColumns);
                case "maxWidth" -> invalid += mergeInt(theme.getMaxWidth(), value, MAX_WIDTHS, theme::setMaxWidth);
                case "motion" -> invalid += mergeBool(theme.isMotion(), value, theme::setMotion);
                case "reduceMotion" -> invalid += mergeBool(theme.isReduceMotion(), value, theme::setReduceMotion);
                case "showSearch" -> invalid += mergeBool(theme.isShowSearch(), value, theme::setShowSearch);
                case "effectBg" -> invalid += mergeEnum(theme.getEffectBg(), value, EFFECT_BGS, theme::setEffectBg);
                case "interactive" -> invalid += mergeEnum(theme.getInteractive(), value, INTERACTIVES, theme::setInteractive);
                case "speed" -> invalid += mergeEnum(theme.getSpeed(), value, SPEEDS, theme::setSpeed);
                case "fxIntensity" -> invalid += mergeEnum(theme.getFxIntensity(), value, FX_INTENSITIES, theme::setFxIntensity);
                case "entrance" -> invalid += mergeEnum(theme.getEntrance(), value, ENTRANCES, theme::setEntrance);
                default -> unknown++;
            }
        }

        if (invalid > 0) {
            addWarning(warnings, "AI 返回的部分字段取值不合法，已忽略并保持原值");
        }
        if (unknown > 0) {
            addWarning(warnings, "AI 返回了主题样式以外的字段，已忽略");
        }
        List<NavAiThemeResult.Change> changes = diff(baseTheme, theme);
        if (changes.isEmpty()) {
            throw new NavAiException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "ai-no-change",
                "AI 没有调整任何主题样式，请换一种更具体的描述（例如指定颜色、圆角或布局）后重试");
        }
        // 只要样式有改动就标记为自定义主题；视觉上若仍与某套模板一致，后台会按实际字段高亮模板
        theme.setPreset("custom");

        NavAiThemeResult.Usage usage = new NavAiThemeResult.Usage(
            Math.max(0, raw.inputTokens()), Math.max(0, raw.outputTokens()));
        String summary = parsed.summary();
        if (summary.isEmpty()) {
            summary = cleanSummary(fallbackSummary);
        }
        return new NavAiThemeResult(copy(theme), List.copyOf(changes), List.copyOf(warnings), usage, finishReason, summary);
    }

    /* ---------------- 输出抽取 ---------------- */

    private record Parsed(Map<?, ?> fields, String summary) {}

    /**
     * 兼容三种形态：
     * 1) {@code {"summary":"...","changes":{...}}}（新协议）；
     * 2) {@code {"theme":{...}}}（根对象只有 theme 包裹）；
     * 3) 旧扁平输出 {@code {"radius":"lg",...}}（去掉 summary 外壳字段后按字段处理）。
     */
    private static Parsed parseOutput(Object output) {
        if (!(output instanceof Map<?, ?> map)) {
            return null;
        }
        String summary = cleanSummary(stringOf(map.get("summary")));
        Object changesVal = map.get("changes");
        if (changesVal instanceof Map<?, ?> changes) {
            return new Parsed(changes, summary);
        }
        boolean rootHasKnown = false;
        for (Object key : map.keySet()) {
            if (key != null && KNOWN_FIELDS.contains(String.valueOf(key))) {
                rootHasKnown = true;
                break;
            }
        }
        if (!rootHasKnown && map.get("theme") instanceof Map<?, ?> theme) {
            return new Parsed(theme, summary);
        }
        Map<String, Object> flat = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : map.entrySet()) {
            String key = e.getKey() == null ? "" : String.valueOf(e.getKey());
            if ("summary".equals(key)) {
                continue;
            }
            flat.put(key, e.getValue());
        }
        return new Parsed(flat, summary);
    }

    private static String stringOf(Object v) {
        return v instanceof String s ? s : "";
    }

    private static String cleanSummary(String raw) {
        return NavAiMapper.cleanText(raw, NavAiThemePrompts.MAX_SUMMARY_RUNES);
    }

    /* ---------------- 字段合并 ---------------- */

    @FunctionalInterface
    private interface Setter<T> {
        void set(T value);
    }

    /** 合并 light/dark 颜色：非对象、未知键、非 #rrggbb 一律忽略并计入非法数。 */
    private static int mergeColors(NavConfig.ThemeColors target, Object value) {
        if (!(value instanceof Map<?, ?> colors)) {
            return 1;
        }
        int invalid = 0;
        for (Map.Entry<?, ?> entry : colors.entrySet()) {
            String key = entry.getKey() == null ? "" : String.valueOf(entry.getKey());
            if (!COLOR_KEYS.contains(key)) {
                invalid++;
                continue;
            }
            String color = entry.getValue() == null ? "" : String.valueOf(entry.getValue()).trim().toLowerCase(Locale.ROOT);
            if (!NavValidator.isHexColor(color)) {
                invalid++;
                continue;
            }
            switch (key) {
                case "accent" -> target.setAccent(color);
                case "bgTop" -> target.setBgTop(color);
                default -> target.setBgBottom(color);
            }
        }
        return invalid;
    }

    private static int mergeEnum(String oldValue, Object raw, Set<String> allowed, Setter<String> setter) {
        if (raw == null) {
            return 0;
        }
        String v = String.valueOf(raw).trim();
        if (!allowed.contains(v)) {
            return 1;
        }
        if (!v.equals(oldValue)) {
            setter.set(v);
        }
        return 0;
    }

    private static int mergeInt(int oldValue, Object raw, Set<Integer> allowed, Setter<Integer> setter) {
        if (raw == null) {
            return 0;
        }
        if (!(raw instanceof Number number)) {
            return 1;
        }
        double d = number.doubleValue();
        if (d != Math.rint(d) || d < Integer.MIN_VALUE || d > Integer.MAX_VALUE) {
            return 1;
        }
        int v = (int) d;
        if (!allowed.contains(v)) {
            return 1;
        }
        if (v != oldValue) {
            setter.set(v);
        }
        return 0;
    }

    private static int mergeBool(boolean oldValue, Object raw, Setter<Boolean> setter) {
        if (raw == null) {
            return 0;
        }
        if (!(raw instanceof Boolean b)) {
            return 1;
        }
        if (b != oldValue) {
            setter.set(b);
        }
        return 0;
    }

    /* ---------------- 改动清单 ---------------- */

    private static List<NavAiThemeResult.Change> diff(NavConfig.Theme base, NavConfig.Theme next) {
        List<NavAiThemeResult.Change> changes = new ArrayList<>();
        for (String field : CHANGE_FIELDS) {
            String before = rawValue(base, field);
            String after = rawValue(next, field);
            if (before.equals(after)) {
                continue;
            }
            changes.add(new NavAiThemeResult.Change(field, label(field), display(field, before), display(field, after)));
        }
        return changes;
    }

    private static String rawValue(NavConfig.Theme t, String field) {
        return switch (field) {
            case "light.accent" -> t.getLight().getAccent();
            case "light.bgTop" -> t.getLight().getBgTop();
            case "light.bgBottom" -> t.getLight().getBgBottom();
            case "dark.accent" -> t.getDark().getAccent();
            case "dark.bgTop" -> t.getDark().getBgTop();
            case "dark.bgBottom" -> t.getDark().getBgBottom();
            case "defaultMode" -> t.getDefaultMode();
            case "radius" -> t.getRadius();
            case "card" -> t.getCard();
            case "density" -> t.getDensity();
            case "columns" -> String.valueOf(t.getColumns());
            case "maxWidth" -> String.valueOf(t.getMaxWidth());
            case "background" -> t.getBackground();
            case "font" -> t.getFont();
            case "motion" -> String.valueOf(t.isMotion());
            case "reduceMotion" -> String.valueOf(t.isReduceMotion());
            case "showSearch" -> String.valueOf(t.isShowSearch());
            case "effectBg" -> t.getEffectBg();
            case "interactive" -> t.getInteractive();
            case "speed" -> t.getSpeed();
            case "fxIntensity" -> t.getFxIntensity();
            case "entrance" -> t.getEntrance();
            default -> "";
        };
    }

    static String label(String field) {
        return switch (field) {
            case "light.accent" -> "浅色主色";
            case "light.bgTop" -> "浅色背景起始色";
            case "light.bgBottom" -> "浅色背景结束色";
            case "dark.accent" -> "深色主色";
            case "dark.bgTop" -> "深色背景起始色";
            case "dark.bgBottom" -> "深色背景结束色";
            case "defaultMode" -> "默认深浅";
            case "radius" -> "圆角";
            case "card" -> "卡片样式";
            case "density" -> "密度";
            case "columns" -> "宽屏列数";
            case "maxWidth" -> "最大宽度";
            case "background" -> "背景";
            case "font" -> "字体";
            case "motion" -> "动效";
            case "reduceMotion" -> "减弱动态效果";
            case "showSearch" -> "搜索框";
            case "effectBg" -> "背景特效";
            case "interactive" -> "交互样式";
            case "speed" -> "动画速度";
            case "fxIntensity" -> "效果强度";
            case "entrance" -> "入场动效";
            default -> field;
        };
    }

    /** 展示文案：枚举转中文，颜色与数字原样。 */
    static String display(String field, String value) {
        if (field == null || value == null) {
            return "";
        }
        return switch (field + ":" + value) {
            case "radius:none" -> "直角";
            case "radius:sm" -> "小圆角";
            case "radius:md" -> "标准圆角";
            case "radius:lg" -> "大圆角";
            case "card:soft" -> "柔和";
            case "card:outline" -> "描边";
            case "card:solid" -> "实底";
            case "card:ghost" -> "无底";
            case "card:glass" -> "毛玻璃";
            case "density:compact" -> "紧凑";
            case "density:normal" -> "标准";
            case "density:cozy" -> "宽松";
            case "background:gradient" -> "渐变";
            case "background:plain" -> "纯色";
            case "background:grid" -> "网格";
            case "background:dots" -> "点阵";
            case "font:system" -> "默认字体";
            case "font:serif" -> "衬线";
            case "font:round" -> "圆体";
            case "font:mono" -> "等宽";
            case "defaultMode:system" -> "跟随系统";
            case "defaultMode:light" -> "浅色";
            case "defaultMode:dark" -> "深色";
            case "columns:0" -> "自动（5 列）";
            case "columns:4" -> "4 列";
            case "columns:5" -> "5 列";
            case "columns:6" -> "6 列";
            case "maxWidth:960" -> "960px";
            case "maxWidth:1120" -> "1120px";
            case "maxWidth:1280" -> "1280px";
            case "maxWidth:1440" -> "1440px";
            case "motion:true" -> "开启";
            case "motion:false" -> "关闭";
            case "reduceMotion:true" -> "开启";
            case "reduceMotion:false" -> "关闭";
            case "showSearch:true" -> "开启";
            case "showSearch:false" -> "关闭";
            case "effectBg:none" -> "无";
            case "effectBg:mesh" -> "弥散光晕";
            case "effectBg:bokeh" -> "光斑";
            case "effectBg:vignette" -> "暗角聚光";
            case "effectBg:flow" -> "流动渐变";
            case "effectBg:blobs" -> "漂浮光斑";
            case "effectBg:aurora" -> "极光";
            case "effectBg:particles" -> "粒子";
            case "effectBg:laser" -> "激光扫过";
            case "effectBg:gridpulse" -> "网格脉冲";
            case "effectBg:scan" -> "扫描线";
            case "effectBg:meteor" -> "流星";
            case "interactive:none" -> "无";
            case "interactive:lift" -> "图标起伏";
            case "interactive:spotlight" -> "指针高亮";
            case "interactive:glow" -> "悬停发光";
            case "interactive:sheen" -> "悬停扫光";
            case "interactive:borderflow" -> "流光描边";
            case "interactive:tilt" -> "3D 倾斜";
            case "interactive:neon" -> "霓虹描边";
            case "speed:slow" -> "舒缓";
            case "speed:normal" -> "适中";
            case "speed:fast" -> "轻快";
            case "fxIntensity:subtle" -> "克制";
            case "fxIntensity:normal" -> "标准";
            case "fxIntensity:bold" -> "强烈";
            case "entrance:none" -> "无";
            case "entrance:fade" -> "淡入";
            case "entrance:rise" -> "上浮";
            case "entrance:stagger" -> "逐项浮现";
            default -> value;
        };
    }

    /* ---------------- 对比度 ---------------- */

    /** 需要自动修正一次的问题列表（任一模式主色与背景对比度低于 4.5:1）。 */
    static List<String> contrastIssues(NavConfig.Theme theme) {
        List<String> issues = new ArrayList<>();
        if (theme == null || theme.getLight() == null || theme.getDark() == null) {
            return issues;
        }
        addContrastIssue(issues, "浅色模式", theme.getLight().getAccent(), theme.getLight().getBgTop());
        addContrastIssue(issues, "深色模式", theme.getDark().getAccent(), theme.getDark().getBgTop());
        return issues;
    }

    private static void addContrastIssue(List<String> issues, String mode, String accent, String bg) {
        double ratio = contrastRatio(accent, bg);
        if (ratio < CONTRAST_TARGET) {
            issues.add(String.format(Locale.ROOT, "%s下主色 %s 与背景起始色 %s 的对比度为 %.2f:1，低于 %.1f:1",
                mode, accent, bg, ratio, CONTRAST_TARGET));
        }
    }

    static boolean needsContrastRetry(NavConfig.Theme theme) {
        return !contrastIssues(theme).isEmpty();
    }

    /** 最终结果中的对比度软提示（仍低于 3:1 用「偏低」，3:1~4.5:1 用「略低」）。 */
    static List<String> contrastWarnings(NavConfig.Theme theme) {
        List<String> out = new ArrayList<>();
        if (theme == null || theme.getLight() == null || theme.getDark() == null) {
            return out;
        }
        addContrastWarning(out, "浅色模式", theme.getLight().getAccent(), theme.getLight().getBgTop());
        addContrastWarning(out, "深色模式", theme.getDark().getAccent(), theme.getDark().getBgTop());
        return out;
    }

    private static void addContrastWarning(List<String> out, String mode, String accent, String bg) {
        double ratio = contrastRatio(accent, bg);
        if (ratio < CONTRAST_MIN) {
            out.add(String.format(Locale.ROOT,
                "%s下主色与背景的对比度偏低（%.2f:1，建议不低于 %.1f:1），链接与强调文字可能不易辨认",
                mode, ratio, CONTRAST_TARGET));
        } else if (ratio < CONTRAST_TARGET) {
            out.add(String.format(Locale.ROOT,
                "%s下主色与背景的对比度略低（%.2f:1，建议不低于 %.1f:1）",
                mode, ratio, CONTRAST_TARGET));
        }
    }

    /** WCAG 2.x 相对亮度对比度；任一颜色非法时返回 21（视为无风险）。 */
    static double contrastRatio(String a, String b) {
        if (!NavValidator.isHexColor(a) || !NavValidator.isHexColor(b)) {
            return 21.0;
        }
        double la = luminance(a);
        double lb = luminance(b);
        double hi = Math.max(la, lb);
        double lo = Math.min(la, lb);
        return (hi + 0.05) / (lo + 0.05);
    }

    private static double luminance(String hex) {
        int n = Integer.parseInt(hex.substring(1), 16);
        double r = channel((n >> 16) & 255);
        double g = channel((n >> 8) & 255);
        double b = channel(n & 255);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double channel(int v) {
        double s = v / 255.0;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }

    /* ---------------- 风格丰富度校验（参考通用 AI 设计助手的纠错思路） ---------------- */

    private static boolean containsAny(String text, List<String> words) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String w : words) {
            if (lower.contains(w)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 生成后风格校验：用户描述的是「风格/氛围」但结果明显过于普通、与点名效果不符、或关掉了动效时，给出需自动修正的问题列表。
     * 命中「极简/安静」或「只改/微调」类描述时不做风格要求，避免过度打扰。
     */
    static List<String> styleIssues(NavConfig.Theme next, String prompt, NavConfig.Theme base) {
        List<String> issues = new ArrayList<>();
        if (next == null || prompt == null || prompt.isBlank()) {
            return issues;
        }
        if (containsAny(prompt, CALM_WORDS) || containsAny(prompt, NARROW_WORDS)) {
            return issues;
        }
        if (!containsAny(prompt, AURA_WORDS)) {
            return issues;
        }
        boolean hasDynamicBg = next.getEffectBg() != null && DYNAMIC_BGS.contains(next.getEffectBg());
        boolean noInteractive = "none".equals(next.getInteractive());
        boolean onlyColors = onlyColorsOrModeChanged(base, next);
        if (onlyColors) {
            issues.add("本次只改了配色或深浅模式，背景特效、交互样式、强度/速度、形状与字体等组合完全没有变化，样式仍然普通");
        } else {
            if (!hasDynamicBg && noInteractive) {
                issues.add("用户想要更有氛围感的风格，但当前结果既没有启用动态背景特效（effectBg），也没有交互样式（interactive），看起来仍然很普通");
            }
            for (NamedEffect rule : NAMED_EFFECTS) {
                if (containsAny(prompt, rule.words()) && !rule.satisfied().test(next)) {
                    issues.add("用户提到了「" + rule.words().get(0) + "」，但结果没有启用对应的" + rule.name());
                }
            }
        }
        if (next.isReduceMotion() || !next.isMotion()) {
            issues.add("用户想要炫酷/动感的效果，但结果关闭了动效（motion=false）或开启了减弱动态效果（reduceMotion=true），动效无法呈现");
        }
        return issues;
    }

    private static boolean onlyColorsOrModeChanged(NavConfig.Theme base, NavConfig.Theme next) {
        if (base == null) {
            return false;
        }
        NavConfig.Theme b = NavValidator.normalizeTheme(copy(base));
        boolean any = false;
        for (String field : CHANGE_FIELDS) {
            if (rawValue(b, field).equals(rawValue(next, field))) {
                continue;
            }
            any = true;
            boolean colorOrMode = field.startsWith("light.") || field.startsWith("dark.") || "defaultMode".equals(field);
            if (!colorOrMode) {
                return false;
            }
        }
        return any;
    }

    /** 非阻断软提示（不触发修正）：例如背景纹理与背景特效风格重复。 */
    static List<String> styleWarnings(NavConfig.Theme theme) {
        List<String> out = new ArrayList<>();
        if (theme == null) {
            return out;
        }
        if ("grid".equals(theme.getBackground()) && "gridpulse".equals(theme.getEffectBg())) {
            out.add("背景纹理已是网格，再叠加网格脉冲可能显得杂乱；可把背景改为纯色/渐变或改用激光扫过");
        }
        if ("dots".equals(theme.getBackground()) && "particles".equals(theme.getEffectBg())) {
            out.add("背景纹理已是点阵，再叠加粒子特效视觉上可能重复；可把背景改为纯色/渐变或改用流星/极光");
        }
        return out;
    }

    /* ---------------- 基础工具 ---------------- */

    private static List<String> collectWarnings(NavAiRawResult raw) {
        List<String> warnings = new ArrayList<>();
        if (raw.warnings() != null) {
            for (String w : raw.warnings()) {
                addWarning(warnings, w);
            }
        }
        return warnings;
    }

    private static String finishReason(NavAiRawResult raw) {
        return raw.finishReason() == null || raw.finishReason().isBlank() ? "UNKNOWN" : raw.finishReason();
    }

    static void addWarning(List<String> warnings, String warning) {
        if (warning != null && !warning.isBlank() && !warnings.contains(warning)) {
            warnings.add(warning);
        }
    }

    /** 深拷贝主题（不共享引用），未归一化。 */
    static NavConfig.Theme copy(NavConfig.Theme src) {
        return src == null ? new NavConfig.Theme() : src.copy();
    }
}
