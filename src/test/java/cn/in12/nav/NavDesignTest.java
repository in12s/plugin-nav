package cn.in12.nav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 页面设计（settings.designs / activeDesignId）的服务端归一规则：
 * 旧数据兼容、id 生成与去重、名称/说明校验、设计主题归一、「使用中」关联校验。
 */
class NavDesignTest {

    private static NavConfig.Spec baseSpec() {
        return NavValidator.defaultSpec();
    }

    private static NavConfig.Theme theme(String radius) {
        NavConfig.Theme t = NavValidator.defaultTheme();
        t.setRadius(radius);
        return t;
    }

    private static NavConfig.Design design(String id, String name, NavConfig.Theme theme) {
        NavConfig.Design d = new NavConfig.Design();
        d.setId(id);
        d.setName(name);
        d.setTheme(theme);
        return d;
    }

    @Test
    void oldConfigWithoutDesignsGetsEmptyListAndNoActiveDesign() {
        NavConfig.Spec spec = baseSpec();
        spec.getSettings().setDesigns(null);
        spec.getSettings().setActiveDesignId("d-missing");

        NavValidator.normalize(spec);

        assertNotNull(spec.getSettings().getDesigns());
        assertTrue(spec.getSettings().getDesigns().isEmpty());
        assertNull(spec.getSettings().getActiveDesignId());
        // 旧数据仍会补全默认主题
        assertEquals("md", spec.getSettings().getTheme().getRadius());
    }

    @Test
    void designsAreNormalizedWithGeneratedIdsAndNormalizedThemes() {
        NavConfig.Spec spec = baseSpec();
        spec.getSettings().setTheme(theme("md"));

        NavConfig.Design bad = design("Bad Id!", "  我的设计  ", theme("huge"));
        bad.setDescription("  说明文字  ");
        bad.setUpdatedAt("x".repeat(41));

        NavConfig.Design dup = design("d-1", "副本", theme("lg"));
        NavConfig.Design first = design("d-1", "原始", theme("none"));

        spec.getSettings().setDesigns(new ArrayList<>(List.of(bad, first, dup)));

        NavValidator.normalize(spec);

        List<NavConfig.Design> out = spec.getSettings().getDesigns();
        assertEquals(3, out.size());

        NavConfig.Design a = out.get(0);
        assertTrue(a.getId().matches("^[a-z0-9-]{1,32}$"), a.getId());
        assertNotEquals("Bad Id!", a.getId());
        assertEquals("我的设计", a.getName());
        assertEquals("说明文字", a.getDescription());
        assertEquals("", a.getUpdatedAt());
        // 非法圆角回落默认 md
        assertEquals("md", a.getTheme().getRadius());

        // 重复 id：保留第一个，后续重新生成
        assertEquals("d-1", out.get(1).getId());
        assertEquals("none", out.get(1).getTheme().getRadius());
        assertNotNull(out.get(2).getId());
        assertTrue(out.get(2).getId().matches("^[a-z0-9-]{1,32}$"), out.get(2).getId());
        assertNotEquals("d-1", out.get(2).getId());
        assertEquals("lg", out.get(2).getTheme().getRadius());
    }

    @Test
    void designThemeColorsAreNormalizedToLowerCaseAndFallback() {
        NavConfig.Spec spec = baseSpec();
        NavConfig.Design d = design("d-colors", "色彩", theme("md"));
        NavConfig.ThemeColors light = new NavConfig.ThemeColors();
        light.setAccent("#AABBCC");
        light.setBgTop("not-a-color");
        light.setBgBottom("#DDEEFF");
        d.getTheme().setLight(light);
        spec.getSettings().setDesigns(new ArrayList<>(List.of(d)));

        NavValidator.normalize(spec);

        NavConfig.Theme t = spec.getSettings().getDesigns().get(0).getTheme();
        assertEquals("#aabbcc", t.getLight().getAccent());
        assertEquals(NavValidator.THEME_DEFAULT_BG_TOP, t.getLight().getBgTop());
        assertEquals("#ddeeff", t.getLight().getBgBottom());
    }

    @Test
    void activeDesignIdKeptOnlyWhenDesignExistsAndThemeMatches() {
        NavConfig.Spec spec = baseSpec();
        NavConfig.Theme t = theme("lg");
        spec.getSettings().setTheme(t.copy());
        spec.getSettings().setActiveDesignId("d-active");
        spec.getSettings().setDesigns(new ArrayList<>(List.of(design("d-active", "使用中", t.copy()))));

        NavValidator.normalize(spec);
        assertEquals("d-active", spec.getSettings().getActiveDesignId());

        // 设计主题与站点主题不一致（例如在主题页单独改过外观）→ 清空「使用中」关联
        spec.getSettings().getTheme().setRadius("sm");
        NavValidator.normalize(spec);
        assertNull(spec.getSettings().getActiveDesignId());

        // 指向不存在的设计 → 清空
        spec.getSettings().setActiveDesignId("d-unknown");
        NavValidator.normalize(spec);
        assertNull(spec.getSettings().getActiveDesignId());
    }

    @Test
    void invalidDesignsAreRejected() {
        // 超过 20 个
        NavConfig.Spec tooMany = baseSpec();
        List<NavConfig.Design> many = new ArrayList<>();
        for (int i = 0; i < NavValidator.MAX_DESIGNS + 1; i++) {
            many.add(design("d-" + i, "设计 " + i, theme("md")));
        }
        tooMany.getSettings().setDesigns(many);
        NavValidationException ex1 = assertThrows(NavValidationException.class, () -> NavValidator.normalize(tooMany));
        assertTrue(ex1.getMessage().contains("最多 " + NavValidator.MAX_DESIGNS + " 个"), ex1.getMessage());

        // 缺少名称
        NavConfig.Spec noName = baseSpec();
        noName.getSettings().setDesigns(new ArrayList<>(List.of(design("d-1", "   ", theme("md")))));
        NavValidationException ex2 = assertThrows(NavValidationException.class, () -> NavValidator.normalize(noName));
        assertTrue(ex2.getMessage().contains("缺少名称"), ex2.getMessage());

        // 名称过长（41 字）
        NavConfig.Spec longName = baseSpec();
        longName.getSettings().setDesigns(new ArrayList<>(List.of(design("d-1", "设".repeat(41), theme("md")))));
        NavValidationException ex3 = assertThrows(NavValidationException.class, () -> NavValidator.normalize(longName));
        assertTrue(ex3.getMessage().contains("最多 40 字"), ex3.getMessage());

        // 说明过长（121 字）
        NavConfig.Spec longDesc = baseSpec();
        NavConfig.Design d = design("d-1", "设计", theme("md"));
        d.setDescription("说".repeat(121));
        longDesc.getSettings().setDesigns(new ArrayList<>(List.of(d)));
        NavValidationException ex4 = assertThrows(NavValidationException.class, () -> NavValidator.normalize(longDesc));
        assertTrue(ex4.getMessage().contains("最多 120 字"), ex4.getMessage());

        // 空元素
        NavConfig.Spec nullEntry = baseSpec();
        List<NavConfig.Design> withNull = new ArrayList<>();
        withNull.add(null);
        nullEntry.getSettings().setDesigns(withNull);
        NavValidationException ex5 = assertThrows(NavValidationException.class, () -> NavValidator.normalize(nullEntry));
        assertTrue(ex5.getMessage().contains("第 1 个页面设计配置为空"), ex5.getMessage());
    }
}
