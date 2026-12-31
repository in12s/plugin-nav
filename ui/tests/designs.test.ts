import assert from "node:assert/strict";
import test from "node:test";
import {
  BLANK_TEMPLATE_ID,
  DESIGN_ID_RE,
  DESIGN_TEMPLATES,
  MAX_DESIGNS,
  MAX_DESIGN_DESC,
  MAX_DESIGN_NAME,
  blankTemplate,
  cloneDesign,
  copyDesignName,
  designStarters,
  newDesignId,
  normalizeActiveDesignId,
  normalizeDesigns,
  relativeTime,
  starterById,
  themeFingerprint,
  validateDesignMeta,
} from "../src/utils/designs.ts";
import { defaultTheme, matchingPresetId, normalizeTheme } from "../src/utils/theme.ts";
import { normalizeSpec, syncSpecInPlace, validateSpec } from "../src/utils/nav.ts";
import type { NavSpec } from "../src/types/nav.ts";
import type { NavDesign, NavTheme } from "../src/types/nav.ts";

const appearanceFields: Array<keyof NavTheme> = [
  "defaultMode",
  "light",
  "dark",
  "radius",
  "card",
  "density",
  "columns",
  "maxWidth",
  "background",
  "font",
  "motion",
  "reduceMotion",
  "showSearch",
  "effectBg",
  "interactive",
  "speed",
  "fxIntensity",
  "entrance",
];

test("预制模板：6 个风格差异明显的模板 + 空白设计，覆盖全部背景/字体/卡片/圆角", () => {
  assert.equal(DESIGN_TEMPLATES.length, 6);
  const ids = new Set(DESIGN_TEMPLATES.map((t) => t.id));
  const names = new Set(DESIGN_TEMPLATES.map((t) => t.name));
  assert.equal(ids.size, 6);
  assert.equal(names.size, 6);
  // 6 套预制起点模板（名称与配色气质各不相同）
  assert.deepEqual(
    DESIGN_TEMPLATES.map((t) => t.name),
    ["液态玻璃", "森林墨绿", "极光夜色", "晨光渐变", "极简黑白", "星点科技"]
  );
  assert.equal(starterById("liquid-glass")?.theme.light.accent, "#0058d0");
  assert.equal(starterById("aurora-night")?.theme.dark.accent, "#8b7cff");
  assert.equal(starterById("star-tech")?.theme.dark.accent, "#22d3ee");

  for (const t of DESIGN_TEMPLATES) {
    assert.match(t.id, DESIGN_ID_RE);
    assert.ok(t.name.length > 0 && t.name.length <= 6);
    assert.ok(t.description.length > 4);
    // 模板主题本身必须已是合法归一值
    assert.equal(themeFingerprint(t.theme), themeFingerprint(normalizeTheme(t.theme)));
    assert.equal(t.theme.allowVisitorOverride, true);
  }

  const themes = DESIGN_TEMPLATES.map((t) => t.theme);
  assert.deepEqual(new Set(themes.map((t) => t.background)), new Set(["gradient", "plain", "grid", "dots"]));
  assert.deepEqual(new Set(themes.map((t) => t.font)), new Set(["system", "serif", "round", "mono"]));
  assert.deepEqual(new Set(themes.map((t) => t.card)), new Set(["soft", "outline", "solid", "ghost", "glass"]));
  assert.deepEqual(new Set(themes.map((t) => t.radius)), new Set(["none", "sm", "md", "lg"]));
  assert.deepEqual(new Set(themes.map((t) => t.defaultMode)), new Set(["system", "light", "dark"]));
  assert.deepEqual(new Set(themes.map((t) => t.density)), new Set(["compact", "normal", "cozy"]));
  assert.deepEqual(new Set(themes.map((t) => t.columns)), new Set([4, 5, 6]));
  assert.deepEqual(new Set(themes.map((t) => t.maxWidth)), new Set([960, 1120, 1280, 1440]));
  // 6 套模板自带效果：覆盖静态 / 动态背景特效与不同交互 / 动画速度
  assert.ok(themes.filter((t) => ["mesh", "bokeh", "vignette"].includes(t.effectBg)).length >= 1);
  assert.ok(themes.filter((t) => ["flow", "blobs", "aurora", "particles", "laser"].includes(t.effectBg)).length >= 3);
  assert.ok(themes.some((t) => t.effectBg === "laser"), "星点科技模板展示激光扫过");
  assert.ok(themes.some((t) => t.card === "glass"), "液态玻璃模板使用毛玻璃卡片");
  assert.deepEqual(new Set(themes.map((t) => t.interactive)), new Set(["none", "lift", "glow", "sheen"]));
  assert.deepEqual(new Set(themes.map((t) => t.speed)), new Set(["slow", "normal", "fast"]));

  // 任意两个模板至少在 4 个外观字段上不同
  for (let i = 0; i < themes.length; i++) {
    for (let j = i + 1; j < themes.length; j++) {
      let diff = 0;
      for (const key of appearanceFields) {
        if (JSON.stringify(themes[i][key]) !== JSON.stringify(themes[j][key])) diff += 1;
      }
      assert.ok(diff >= 4, `模板 ${DESIGN_TEMPLATES[i].id} 与 ${DESIGN_TEMPLATES[j].id} 仅 ${diff} 个字段不同`);
    }
  }
});

test("空白设计、起点查询与返回副本互不影响", () => {
  const blank = blankTemplate();
  assert.equal(blank.id, BLANK_TEMPLATE_ID);
  assert.equal(blank.name, "空白设计");
  assert.deepEqual(blank.theme, defaultTheme());

  const starters = designStarters();
  assert.equal(starters.length, 7);
  assert.equal(starters[6].id, "blank");

  const star = starterById("star-tech");
  assert.ok(star);
  assert.equal(star?.name, "星点科技");
  assert.deepEqual(star?.theme, starterById("star-tech")?.theme);
  // 修改取回的模板不应污染后续取用
  if (star) star.theme.light.accent = "#000000";
  assert.notEqual(starterById("star-tech")?.theme.light.accent, "#000000");

  assert.equal(starterById("blank")?.id, "blank");
  assert.equal(starterById("nope"), null);
  assert.equal(starterById(""), null);
  assert.equal(starterById(undefined), null);
});

test("newDesignId 与 DESIGN_ID_RE 匹配且不重复", () => {
  const ids = new Set<string>();
  for (let i = 0; i < 50; i++) {
    const id = newDesignId();
    assert.match(id, DESIGN_ID_RE);
    ids.add(id);
  }
  assert.equal(ids.size, 50);
});

test("normalizeDesigns：容错、去重、截断、主题归一与最多 20 个", () => {
  assert.deepEqual(normalizeDesigns(null), []);
  assert.deepEqual(normalizeDesigns("bad"), []);

  const raw = [
    {
      id: "Bad Id!",
      name: "  我的设计  ",
      description: "  说明  ",
      theme: { radius: "huge", light: { accent: "#AABBCC" }, motion: false },
      updatedAt: "2026-12-24T10:00:00.000Z",
    },
    { id: "d-1", name: "", description: "x".repeat(MAX_DESIGN_DESC + 5), theme: null },
    { id: "d-1", name: "设".repeat(MAX_DESIGN_NAME + 10), theme: { columns: 99 } },
    null,
    "oops",
  ];
  const out = normalizeDesigns(raw);
  assert.equal(out.length, 3);
  assert.match(out[0].id, DESIGN_ID_RE);
  assert.equal(out[0].name, "我的设计");
  assert.equal(out[0].description, "说明");
  assert.equal(out[0].theme.radius, "md");
  assert.equal(out[0].theme.light.accent, "#aabbcc");
  assert.equal(out[0].theme.motion, false);

  assert.equal(out[1].id, "d-1");
  assert.equal(out[1].name, "未命名设计");
  assert.equal(out[1].description.length, MAX_DESIGN_DESC);
  assert.deepEqual(out[1].theme, defaultTheme());

  assert.notEqual(out[2].id, "d-1");
  assert.match(out[2].id, DESIGN_ID_RE);
  assert.equal(Array.from(out[2].name).length, MAX_DESIGN_NAME);
  assert.equal(out[2].theme.columns, 0);

  const many = Array.from({ length: MAX_DESIGNS + 3 }, (_, i) => ({ id: `d-${i}`, name: `设计 ${i}`, theme: defaultTheme() }));
  assert.equal(normalizeDesigns(many).length, MAX_DESIGNS);
  // 已有的合法 id 保留原值
  assert.equal(normalizeDesigns(many)[MAX_DESIGNS - 1].id, `d-${MAX_DESIGNS - 1}`);
});

test("normalizeActiveDesignId：仅当设计存在且主题一致时保留", () => {
  const theme: NavTheme = { ...defaultTheme(), radius: "lg" };
  const designs: NavDesign[] = [
    { id: "d-a", name: "A", description: "", theme, updatedAt: "" },
    { id: "d-b", name: "B", description: "", theme: defaultTheme(), updatedAt: "" },
  ];
  assert.equal(normalizeActiveDesignId("d-a", designs, theme), "d-a");
  assert.equal(normalizeActiveDesignId("d-b", designs, theme), "");
  assert.equal(normalizeActiveDesignId("d-x", designs, theme), "");
  assert.equal(normalizeActiveDesignId("", designs, theme), "");
  assert.equal(normalizeActiveDesignId(null, designs, theme), "");
  // 对比时忽略未归一差异
  assert.equal(normalizeActiveDesignId("d-b", designs, { ...defaultTheme(), light: { ...defaultTheme().light } }), "d-b");
});

test("validateDesignMeta 与 copyDesignName", () => {
  assert.equal(validateDesignMeta("  设计  ", ""), "");
  assert.equal(validateDesignMeta("   ", ""), "请填写设计名称");
  assert.ok(validateDesignMeta("设".repeat(MAX_DESIGN_NAME + 1), "").includes("最多 40 字"));
  assert.ok(validateDesignMeta("设计", "说".repeat(MAX_DESIGN_DESC + 1)).includes("最多 120 字"));
  assert.equal(validateDesignMeta("设计", "说".repeat(MAX_DESIGN_DESC)), "");

  assert.equal(copyDesignName("暖木阅读"), "暖木阅读 副本");
  assert.equal(copyDesignName("   "), "未命名设计 副本");
  const long = copyDesignName("设".repeat(40));
  assert.equal(Array.from(long).length, MAX_DESIGN_NAME);
  assert.ok(long.endsWith(" 副本"));
});

test("预制模板绑定内置皮肤标识（不含任何 CSS / JavaScript 源码）", () => {
  const skins = new Set(DESIGN_TEMPLATES.map((t) => t.theme.skin));
  assert.deepEqual(
    skins,
    new Set(["liquid-glass", "forest-ink", "aurora-night", "dawn-blush", "minimal-mono", "star-tech"]),
    "6 套模板各绑定一个内置皮肤，互不相同"
  );
  for (const t of DESIGN_TEMPLATES) {
    // 模板主题必须已是合法归一值（皮肤在白名单内、无自定义代码字段）
    assert.equal(themeFingerprint(t.theme), themeFingerprint(normalizeTheme(t.theme)));
    assert.equal(t.theme.skin, t.id, `模板 ${t.id} 的皮肤应等于模板 id`);
    const raw = t.theme as unknown as Record<string, unknown>;
    assert.equal(raw.customCss, undefined, "模板不应携带 CSS 源码");
    assert.equal(raw.customJs, undefined, "模板不应携带 JS 源码");
  }
  // 空白设计不绑定皮肤
  assert.equal(blankTemplate().theme.skin, "none");
  // starterById 返回的副本保留皮肤与主题
  assert.equal(starterById("liquid-glass")?.theme.skin, "liquid-glass");
  assert.equal(starterById("liquid-glass")?.theme.card, "glass");
  assert.equal(starterById("star-tech")?.theme.skin, "star-tech");
  assert.equal(starterById("star-tech")?.theme.font, "mono");
});

test("内置皮肤：归一只认白名单，旧模板 preset 迁移到同名皮肤", () => {
  // 非法值 / 任意代码样字符串一律回落 none
  for (const bad of ["<script>alert(1)</script>", "none\" onload=\"x", "custom", "  ", null, undefined, 123]) {
    assert.equal(normalizeTheme({ skin: bad as never }).skin, "none", `非法皮肤应回落 none: ${String(bad)}`);
  }
  // 合法皮肤保留
  assert.equal(normalizeTheme({ skin: "forest-ink" }).skin, "forest-ink");
  assert.equal(normalizeTheme({ skin: " STAR-TECH " }).skin, "star-tech");
  // 历史设计：只带旧模板 preset 的配置迁移到同名皮肤；非模板 preset 仍为 none
  assert.equal(normalizeTheme({ preset: "liquid-glass" }).skin, "liquid-glass");
  assert.equal(normalizeTheme({ preset: "mist" }).skin, "none");
  assert.equal(normalizeTheme({ preset: "custom" }).skin, "none");
  // 显式 skin 优先于 preset 迁移
  assert.equal(normalizeTheme({ preset: "liquid-glass", skin: "minimal-mono" }).skin, "minimal-mono");
  // 历史配置里残留的 customCss / customJs 字段不再进入归一结果
  const legacy = normalizeTheme({ customCss: ".a{color:red}", customJs: "window.x=1" } as never) as unknown as Record<string, unknown>;
  assert.equal(legacy.customCss, undefined);
  assert.equal(legacy.customJs, undefined);
});

test("cloneDesign 深拷贝：修改副本不影响原设计", () => {
  const original: NavDesign = {
    id: "d-1",
    name: "原设计",
    description: "说明",
    theme: defaultTheme(),
    updatedAt: "2026-12-24T10:00:00.000Z",
  };
  const copy = cloneDesign(original);
  copy.name = "副本";
  copy.theme.light.accent = "#000000";
  copy.theme.radius = "lg";
  assert.equal(original.name, "原设计");
  assert.equal(original.theme.light.accent, defaultTheme().light.accent);
  assert.equal(original.theme.radius, defaultTheme().radius);
});

test("relativeTime：刚刚 / 分钟 / 小时 / 天 / 日期与非法值", () => {
  const now = new Date("2026-12-24T12:00:00Z").getTime();
  assert.equal(relativeTime(new Date(now - 20_000).toISOString(), now), "刚刚");
  assert.equal(relativeTime(new Date(now - 5 * 60_000).toISOString(), now), "5 分钟前");
  assert.equal(relativeTime(new Date(now - 3 * 3600_000).toISOString(), now), "3 小时前");
  assert.equal(relativeTime(new Date(now - 2 * 86400_000).toISOString(), now), "2 天前");
  assert.match(relativeTime(new Date(now - 10 * 86400_000).toISOString(), now), /^\d{4}-\d{2}-\d{2}$/);
  assert.equal(relativeTime(""), "");
  assert.equal(relativeTime("not-a-date"), "");
});

test("normalizeSpec / syncSpecInPlace / validateSpec 支持页面设计字段", () => {
  const theme = { ...defaultTheme(), radius: "lg" as const };
  const raw = {
    settings: {
      title: "导航",
      engines: [{ id: "bing", name: "必应", search: "https://www.bing.com/search?q=", home: "", icon: "", enabled: true }],
      theme,
      activeDesignId: "d-a",
      designs: [
        { id: "d-a", name: "设计 A", description: "说明", theme, updatedAt: "2026-12-24T10:00:00Z" },
        { id: "d-b", name: "设计 B", description: "", theme: { radius: "huge" }, updatedAt: "" },
      ],
    },
    groups: [{ id: "g1", name: "开发", items: [{ id: "i1", name: "X", url: "https://x.test" }] }],
  };
  const spec = normalizeSpec(raw as never);
  assert.equal(spec.settings.designs.length, 2);
  assert.equal(spec.settings.designs[0].id, "d-a");
  assert.equal(spec.settings.designs[1].theme.radius, "md");
  assert.equal(spec.settings.activeDesignId, "d-a");

  // 主题与「使用中」的设计不一致时清空关联
  const mismatch = normalizeSpec({ ...raw, settings: { ...raw.settings, theme: { ...theme, radius: "sm" } } } as never);
  assert.equal((mismatch.settings as { activeDesignId: string }).activeDesignId, "");
  assert.equal(normalizeSpec({ settings: {}, groups: [] } as never).settings.designs.length, 0);

  // syncSpecInPlace 同步设计与 activeDesignId
  const target = normalizeSpec(raw as never);
  const next = normalizeSpec(raw as never);
  next.settings.activeDesignId = "d-b";
  next.settings.designs[1].name = "改名";
  syncSpecInPlace(target, next);
  assert.equal(target.settings.activeDesignId, "d-b");
  assert.equal(target.settings.designs[1].name, "改名");

  // validateSpec 校验页面设计名称/标识重复/数量
  assert.equal(validateSpec(spec), "");
  const badName = normalizeSpec(raw as never);
  badName.settings.designs[0].name = "  ";
  assert.ok(validateSpec(badName).includes("请填写设计名称"));
  const dup = normalizeSpec(raw as never);
  dup.settings.designs[1].id = dup.settings.designs[0].id;
  assert.ok(validateSpec(dup).includes("标识重复"));
  const tooMany = normalizeSpec(raw as never);
  tooMany.settings.designs = Array.from({ length: MAX_DESIGNS + 1 }, (_, i) => ({
    id: `d-${i}`,
    name: `设计 ${i}`,
    description: "",
    theme: defaultTheme(),
    updatedAt: "",
  }));
  assert.ok(validateSpec(tooMany).includes(`最多 ${MAX_DESIGNS} 个`));
});
