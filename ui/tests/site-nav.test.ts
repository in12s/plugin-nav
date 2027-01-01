import assert from "node:assert/strict";
import test from "node:test";
import {
  SITE_CONTENT_DEFAULTS,
  MAX_SITE_ITEM_NAME,
  normalizeSiteContent,
  normalizeSitePath,
  sitePathError,
  validateSpec,
  normalizeSpec,
} from "../src/utils/nav.ts";
import {
  SITE_DEFAULT_DEFS,
  addSiteCustomGroup,
  addSiteManualItem,
  applySiteGroupSort,
  clampSiteMax,
  clampSiteTitle,
  clearSiteOverride,
  copyManualItemsTo,
  findSiteOverride,
  indexSiteAdminGroups,
  isDefaultSiteKey,
  moveManualItemsTo,
  moveSiteGroup,
  removeSiteGroup,
  removeSiteManualItem,
  reorderSiteGroup,
  setManualItemsHidden,
  setSiteDefaultEnabled,
  setSiteDefaultMax,
  setSiteDefaultPath,
  setSiteDefaultTitle,
  setSiteItemOrder,
  siteDefaultEnabled,
  siteDefaultMax,
  siteDefaultPath,
  siteDefaultTitle,
  siteGroupChips,
  siteGroupOrder,
  siteItemName,
  siteItemOrder,
  siteItemOverridden,
  siteManualItems,
  siteMaxDisplay,
  siteOverrideError,
  sortSiteAutoItemsByClick,
  upsertSiteOverride,
} from "../src/utils/siteNav.ts";

function baseSpec() {
  return normalizeSpec({
    settings: {
      title: "导航",
      engines: [{ id: "e1", name: "必应", search: "https://b.test/?q=", home: "", icon: "", enabled: true }],
    },
    groups: [{ id: "g1", name: "开发", items: [{ id: "i1", name: "GitHub", url: "https://github.com" }] }],
  });
}

/* ---------------- 归一与校验 ---------------- */

test("normalizeSitePath 补斜杠并折叠多余斜杠", () => {
  assert.equal(normalizeSitePath("archives", "/x/"), "/archives/");
  assert.equal(normalizeSitePath("/archives", "/x/"), "/archives/");
  assert.equal(normalizeSitePath("//a//b//", "/x/"), "/a/b/");
  assert.equal(normalizeSitePath("  ", "/fallback/"), "/fallback/");
  assert.equal(normalizeSitePath("/", "/x/"), "/");
});

test("sitePathError 校验格式、长度与字符集", () => {
  assert.equal(sitePathError(""), "");
  assert.equal(sitePathError("/archives/"), "");
  assert.equal(sitePathError("notes/2026"), "");
  assert.equal(sitePathError("/a_b-c/"), "");
  assert.equal(sitePathError("/"), "");
  assert.match(sitePathError("/中文/"), /不合法/);
  assert.match(sitePathError("/A/"), /不合法/);
  assert.match(sitePathError("/a b/"), /不合法/);
  assert.match(sitePathError(`/${"a".repeat(50)}/`), /过长（最多 48 个字符）/);
});

test("normalizeSiteContent 补齐分组二级地址 / 自定义分组 / 顺序 / 覆盖", () => {
  const d = normalizeSiteContent(undefined);
  assert.deepEqual(d, SITE_CONTENT_DEFAULTS);
  assert.equal(d.postsPath, "/archives/");
  assert.equal(d.pagesPath, "/pages/");
  assert.equal(d.categoriesPath, "/categories/");
  assert.equal(d.tagsPath, "/tags/");
  assert.deepEqual(d.groupOrder, ["posts", "pages", "categories", "tags"]);
  assert.deepEqual(d.customGroups, []);
  assert.deepEqual(d.overrides, []);

  const n = normalizeSiteContent({
    postsPath: "archives",
    customGroups: [
      {
        id: "posts",
        title: " 专题 ",
        path: "/notes/",
        maxItems: 999,
        items: [{ id: "", name: " A ", url: " https://a.test " }, {}, { id: "x", name: "B", url: "https://b.test" }],
      },
      { id: "c2", title: "", path: "//empty//", enabled: false },
    ],
    groupOrder: ["tags", "posts", "missing", "c2", "posts"],
    overrides: [
      { url: " https://a.test ", hidden: true, title: " 改名 ", link: "https://new.test" },
      { url: "https://a.test", pinned: true },
      { url: "https://b.test" },
    ],
  });
  assert.equal(n.postsPath, "/archives/");
  assert.equal(n.customGroups.length, 2);
  const g0 = n.customGroups[0];
  assert.notEqual(g0.id, "posts", "默认键不能作为自定义分组 id");
  assert.equal(g0.title, "专题");
  assert.equal(g0.path, "/notes/");
  assert.equal(g0.maxItems, 50);
  assert.equal(g0.items.length, 3, "空名称条目保留给校验阶段提示");
  assert.equal(g0.items[0].name, "A");
  assert.ok(g0.items[0].id);
  assert.equal(g0.items[1].name, "");
  assert.ok(g0.items[1].id);
  assert.equal(g0.items[2].name, "B");
  const g1 = n.customGroups[1];
  assert.equal(g1.title, "自定义分组");
  assert.equal(g1.path, "/empty/");
  assert.equal(g1.enabled, false);
  // 顺序：只保留有效键并补齐默认与自定义（g0 的 id 被重新生成，排在补齐项之后）
  assert.deepEqual(n.groupOrder, ["tags", "posts", "c2", "pages", "categories", g0.id]);
  assert.equal(n.overrides.length, 1);
  assert.deepEqual(n.overrides[0], { url: "https://a.test", hidden: true, title: "改名", link: "https://new.test" });
});

test("validateSpec 镜像站内导航校验（路径、重复、自定义分组与条目、覆盖）", () => {
  const base = baseSpec();
  assert.equal(validateSpec(base), "");

  const withBase = (siteBaseUrl: string) => ({
    ...base,
    settings: { ...base.settings, siteContent: { ...base.settings.siteContent, siteBaseUrl } },
  });
  assert.equal(validateSpec(withBase("")), "");
  assert.equal(validateSpec(withBase("liix.cn")), "");
  assert.equal(validateSpec(withBase("https://liix.cn/blog/")), "");
  assert.match(validateSpec(withBase("ftp://liix.cn")), /博客站点地址不合法/);
  assert.match(validateSpec(withBase("javascript:alert(1)")), /博客站点地址不合法/);
  assert.match(validateSpec(withBase("https://liix.cn/a b")), /博客站点地址不合法/);
  // 站内导航关闭时也应校验已填写的地址（避免保存后残留非法值）
  const offBad = {
    ...base,
    settings: {
      ...base.settings,
      siteContent: { ...base.settings.siteContent, enabled: false, siteBaseUrl: "ftp://liix.cn" },
    },
  };
  assert.match(validateSpec(offBad), /博客站点地址不合法/);

  const badPath = { ...base, settings: { ...base.settings, siteContent: { ...base.settings.siteContent, postsPath: "/Bad Path/" } } };
  assert.match(validateSpec(badPath), /二级地址「\/Bad Path\/」不合法/);

  const longPath = {
    ...base,
    settings: { ...base.settings, siteContent: { ...base.settings.siteContent, postsPath: `/${"a".repeat(50)}/` } },
  };
  assert.match(validateSpec(longPath), /过长（最多 48 个字符）/);

  const dupPath = {
    ...base,
    settings: { ...base.settings, siteContent: { ...base.settings.siteContent, tagsPath: "/archives" } },
  };
  assert.equal(validateSpec(dupPath), "站内内容分组二级地址「/archives/」重复，请为每个分组设置不同的二级地址");

  const tooMany = {
    ...base,
    settings: {
      ...base.settings,
      siteContent: {
        ...base.settings.siteContent,
        customGroups: Array.from({ length: 13 }, (_, i) => ({
          id: `c${i}`,
          title: "组",
          path: `/p${i}/`,
          enabled: true,
          maxItems: 12,
          items: [],
        })),
      },
    },
  };
  assert.equal(validateSpec(tooMany), "站内内容自定义分组不能超过 12 个");

  const emptyPath = {
    ...base,
    settings: {
      ...base.settings,
      siteContent: {
        ...base.settings.siteContent,
        customGroups: [{ id: "c1", title: "专题", path: " ", enabled: true, maxItems: 12, items: [] }],
      },
    },
  };
  assert.equal(validateSpec(emptyPath), "站内内容分组「专题」的二级地址不能为空");

  const dupCustom = {
    ...base,
    settings: {
      ...base.settings,
      siteContent: {
        ...base.settings.siteContent,
        customGroups: [{ id: "c1", title: "专题", path: "/pages/", enabled: true, maxItems: 12, items: [] }],
      },
    },
  };
  assert.match(validateSpec(dupCustom), /二级地址「\/pages\/」重复/);

  const badMax = {
    ...base,
    settings: {
      ...base.settings,
      siteContent: {
        ...base.settings.siteContent,
        customGroups: [{ id: "c1", title: "专题", path: "/n/", enabled: true, maxItems: 60, items: [] }],
      },
    },
  };
  assert.equal(validateSpec(badMax), "站内内容分组最多显示条数需在 1~50 之间");

  const badManual = {
    ...base,
    settings: {
      ...base.settings,
      siteContent: {
        ...base.settings.siteContent,
        customGroups: [
          { id: "c1", title: "专题", path: "/n/", enabled: true, maxItems: 12, items: [{ id: "i1", name: "A", url: "ftp://x" }] },
        ],
      },
    },
  };
  assert.match(validateSpec(badManual), /手动条目「A」的链接不合法/);

  const noManualName = {
    ...base,
    settings: {
      ...base.settings,
      siteContent: {
        ...base.settings.siteContent,
        customGroups: [
          { id: "c1", title: "专题", path: "/n/", enabled: true, maxItems: 12, items: [{ id: "i1", name: " ", url: "https://a.test" }] },
        ],
      },
    },
  };
  assert.equal(validateSpec(noManualName), "站内内容分组「专题」中有手动条目缺少名称");

  const badOvTitle = {
    ...base,
    settings: {
      ...base.settings,
      siteContent: {
        ...base.settings.siteContent,
        overrides: [{ url: "https://a.test", title: "x".repeat(MAX_SITE_ITEM_NAME + 1) }],
      },
    },
  };
  assert.match(validateSpec(badOvTitle), /站内内容条目名称「x+」过长（最多 24 字）/);

  const badOvLink = {
    ...base,
    settings: {
      ...base.settings,
      siteContent: {
        ...base.settings.siteContent,
        overrides: [{ url: "https://a.test", title: "改名", link: "not-a-url" }],
      },
    },
  };
  assert.match(validateSpec(badOvLink), /站内内容条目「改名」的链接不合法/);

  const tooManyOv = {
    ...base,
    settings: {
      ...base.settings,
      siteContent: {
        ...base.settings.siteContent,
        overrides: Array.from({ length: 201 }, (_, i) => ({ url: `https://a.test/${i}`, pinned: true })),
      },
    },
  };
  assert.equal(validateSpec(tooManyOv), "站内内容条目覆盖设置不能超过 200 条");

  // 关闭站内导航后不做站内校验
  const off = {
    ...base,
    settings: { ...base.settings, siteContent: { ...base.settings.siteContent, enabled: false, postsPath: "bad path" } },
  };
  assert.equal(validateSpec(off), "");
});

/* ---------------- 默认分组字段读写 ---------------- */

test("默认分组字段读写与展示顺序", () => {
  const sc = normalizeSiteContent(undefined);
  assert.deepEqual(SITE_DEFAULT_DEFS.map((d) => d.key), ["posts", "pages", "categories", "tags"]);
  assert.equal(isDefaultSiteKey("posts"), true);
  assert.equal(isDefaultSiteKey("custom1"), false);

  for (const d of SITE_DEFAULT_DEFS) {
    assert.equal(siteDefaultEnabled(sc, d.key), true);
    assert.equal(siteDefaultTitle(sc, d.key), d.defaultTitle);
    assert.equal(siteDefaultPath(sc, d.key), d.defaultPath);
    assert.ok(siteDefaultMax(sc, d.key) > 0);
  }
  setSiteDefaultEnabled(sc, "pages", false);
  assert.equal(sc.pagesEnabled, false);
  setSiteDefaultTitle(sc, "tags", "标签");
  assert.equal(sc.tagsTitle, "标签");
  setSiteDefaultMax(sc, "posts", 30);
  assert.equal(sc.maxPosts, 30);
  setSiteDefaultPath(sc, "posts", "/blog/");
  assert.equal(sc.postsPath, "/blog/");
  assert.equal(clampSiteTitle("x".repeat(30)).length, 20);
  assert.equal(siteMaxDisplay(0), "");
  assert.equal(siteMaxDisplay(15), "15");
  assert.equal(clampSiteMax(999), 50);
  assert.equal(clampSiteMax(-1), 0);
});

test("自定义分组增删改、排序与胶囊", () => {
  const sc = normalizeSiteContent(undefined);
  const g = addSiteCustomGroup(sc, "专题合集");
  assert.equal(g.title, "专题合集");
  assert.equal(g.path, "");
  assert.deepEqual(siteGroupOrder(sc), ["posts", "pages", "categories", "tags", g.id]);

  const chips = siteGroupChips(sc);
  assert.equal(chips.length, 5);
  assert.equal(chips[4].kind, "custom");
  assert.equal(chips[4].title, "专题合集");
  assert.equal(chips[4].max, 12);
  assert.equal(chips[0].custom, null);

  // 移动
  assert.equal(moveSiteGroup(sc, "tags", -1), true);
  assert.deepEqual(siteGroupOrder(sc), ["posts", "pages", "tags", "categories", g.id]);
  assert.equal(moveSiteGroup(sc, "posts", 1), true);
  assert.deepEqual(siteGroupOrder(sc), ["pages", "posts", "tags", "categories", g.id]);
  assert.equal(moveSiteGroup(sc, "pages", -1), false);
  // 拖拽：把 tags 移到 posts 之前
  assert.equal(reorderSiteGroup(sc, "tags", "posts", false), true);
  assert.deepEqual(siteGroupOrder(sc), ["pages", "tags", "posts", "categories", g.id]);
  assert.equal(reorderSiteGroup(sc, "tags", "tags", false), false);
  // 删除默认分组不允许；删自定义分组同时清理顺序
  assert.equal(removeSiteGroup(sc, "posts"), false);
  assert.equal(removeSiteGroup(sc, g.id), true);
  assert.deepEqual(siteGroupOrder(sc), ["pages", "tags", "posts", "categories"]);
  assert.equal(siteGroupChips(sc).length, 4);
});

/* ---------------- 覆盖与手动条目 ---------------- */

test("overrides 增改删与空值清理", () => {
  const sc = normalizeSiteContent(undefined);
  upsertSiteOverride(sc, "https://a.test/1", { hidden: true });
  assert.deepEqual(findSiteOverride(sc, "https://a.test/1"), { url: "https://a.test/1", hidden: true });
  upsertSiteOverride(sc, "https://a.test/1", { pinned: true, title: " 新名字 ", link: " https://b.test " });
  assert.deepEqual(sc.overrides[0], {
    url: "https://a.test/1",
    hidden: true,
    pinned: true,
    title: "新名字",
    link: "https://b.test",
  });
  upsertSiteOverride(sc, "https://a.test/1", { hidden: false, pinned: false, title: "", link: "" });
  assert.deepEqual(sc.overrides[0], { url: "https://a.test/1", pinned: false }, "pinned:false 为显式取消置顶（三态），需保留");
  upsertSiteOverride(sc, "https://a.test/1", { pinned: null });
  assert.equal(sc.overrides.length, 0, "全部清空后应移除覆盖项");
  upsertSiteOverride(sc, "  ", { hidden: true });
  assert.equal(sc.overrides.length, 0);
  upsertSiteOverride(sc, "https://c.test", { title: "x".repeat(40) });
  assert.equal(sc.overrides[0].title?.length, MAX_SITE_ITEM_NAME);
  clearSiteOverride(sc, "https://c.test");
  assert.equal(sc.overrides.length, 0);
});

test("手动条目增删与校验辅助", () => {
  const sc = normalizeSiteContent(undefined);
  const g = addSiteCustomGroup(sc, "专题");
  const it = addSiteManualItem(g);
  assert.ok(it.id);
  assert.equal(siteManualItems(g).length, 1);
  assert.equal(removeSiteManualItem(g, it.id), true);
  assert.equal(removeSiteManualItem(g, "nope"), false);
  assert.equal(siteManualItems(g).length, 0);

  assert.match(siteOverrideError("x".repeat(25), "", "https://a.test"), /过长（最多 24 字）/);
  assert.match(siteOverrideError("改名", "ftp://a.test", "https://a.test"), /站内内容条目「改名」的链接不合法/);
  assert.equal(siteOverrideError("正常", "https://a.test", "https://a.test"), "");
  assert.equal(siteOverrideError("正常", "", "https://a.test"), "");
});

test("后台条目视图索引与展示名", () => {
  const map = indexSiteAdminGroups([
    {
      key: "posts",
      kind: "posts",
      title: "最新文章",
      path: "/archives/",
      enabled: true,
      max: 12,
      auto: [
        { name: "原始", url: "https://a.test", hidden: false, pinned: false, title: null, link: null },
        { name: "原名", url: "https://b.test", hidden: true, pinned: true, title: "新名", link: "https://c.test" },
      ],
      manual: [],
    },
  ]);
  assert.equal(map.posts.auto.length, 2);
  assert.equal(siteItemOverridden(map.posts.auto[0]), false);
  assert.equal(siteItemOverridden(map.posts.auto[1]), true);
  assert.equal(siteItemName(map.posts.auto[0]), "原始");
  assert.equal(siteItemName(map.posts.auto[1]), "新名");
  assert.equal(siteItemName({ name: "", url: "https://x.test", hidden: false, pinned: false, title: null, link: null }), "https://x.test");
  assert.deepEqual(indexSiteAdminGroups(null), {});
});

/* ---------------- 点击顺序排序 / 批量操作 ---------------- */

test("applySiteGroupSort 按点击顺序把选中分组排到最前，其余保持原顺序", () => {
  const sc = normalizeSiteContent(undefined);
  assert.equal(applySiteGroupSort(sc, ["tags"]), 0, "少于 2 个不生效");
  assert.equal(applySiteGroupSort(sc, ["tags", "ghost", "tags", "pages"]), 2, "忽略不存在 / 重复的键");
  assert.deepEqual(siteGroupOrder(sc), ["tags", "pages", "posts", "categories"]);
});

test("itemOrders 清洗：只保留存在的分组键，url 去空白 / 去空 / 去重并限长", () => {
  const d = normalizeSiteContent(undefined);
  assert.deepEqual(d.itemOrders, {});

  const n = normalizeSiteContent({
    customGroups: [{ id: "c1", title: "笔记", path: "/notes/", items: [] }],
    itemOrders: {
      " posts ": [" /archives/p2 ", "", "/archives/p2", "/archives/p1"],
      ghost: ["/archives/p1"],
      c1: Array.from({ length: 60 }, (_, i) => `/notes/n${i}`),
      pages: [],
    },
  });
  assert.deepEqual(Object.keys(n.itemOrders || {}).sort(), ["c1", "posts"]);
  assert.deepEqual(n.itemOrders?.posts, ["/archives/p2", "/archives/p1"]);
  assert.equal(n.itemOrders?.c1.length, 50, "单组最多记录 50 条");
  assert.equal(n.itemOrders?.pages, undefined, "空数组不记录");
});

test("setSiteItemOrder / siteItemOrder 读写与清理", () => {
  const sc = normalizeSiteContent(undefined);
  assert.deepEqual(siteItemOrder(sc, "posts"), []);
  setSiteItemOrder(sc, "posts", [" /archives/p1 ", "/archives/p1", "", "m:abc"]);
  assert.deepEqual(siteItemOrder(sc, "posts"), ["/archives/p1", "m:abc"]);
  setSiteItemOrder(sc, "posts", []);
  assert.deepEqual(siteItemOrder(sc, "posts"), []);
  assert.deepEqual(sc.itemOrders, {}, "清空后移除该分组记录");
});

test("sortSiteAutoItemsByClick 按点击顺序排列选中的自动条目", () => {
  const auto = [
    { name: "a", url: "/a", hidden: false, pinned: false, title: null, link: null },
    { name: "b", url: "/b", hidden: false, pinned: false, title: null, link: null },
    { name: "c", url: "/c", hidden: false, pinned: false, title: null, link: null },
  ];
  assert.deepEqual(sortSiteAutoItemsByClick(auto, ["/c"]).map((it) => it.url), ["/a", "/b", "/c"], "少于 2 个不生效");
  assert.deepEqual(sortSiteAutoItemsByClick(auto, ["/c", "/gone", "/a"]).map((it) => it.url), ["/c", "/a", "/b"]);
});

test("手动条目批量隐藏 / 复制 / 移动", () => {
  const sc = normalizeSiteContent(undefined);
  const g1 = addSiteCustomGroup(sc, "笔记");
  const g2 = addSiteCustomGroup(sc, "归档");
  const a = addSiteManualItem(g1);
  a.name = "手记";
  a.url = "https://a.test";
  const b = addSiteManualItem(g1);
  b.name = "文档";
  b.url = "https://b.test";

  assert.equal(setManualItemsHidden(g1, [a.id], true), 1);
  assert.equal(a.hidden, true);
  assert.equal(setManualItemsHidden(g1, [a.id], false), 1);
  assert.equal("hidden" in a, false, "取消隐藏时删除字段");

  assert.equal(copyManualItemsTo(g2, [a, b]), 2);
  assert.equal(siteManualItems(g2).length, 2);
  assert.equal(siteManualItems(g2)[0].name, "手记 副本");
  assert.notEqual(siteManualItems(g2)[0].id, a.id);

  assert.equal(moveManualItemsTo(g1, g2, [b.id]), 1);
  assert.deepEqual(siteManualItems(g1).map((it) => it.name), ["手记"]);
  assert.deepEqual(siteManualItems(g2).map((it) => it.id).includes(b.id), true);
  assert.equal(moveManualItemsTo(g1, g2, ["nope"]), 0);
});

test("手动条目 hidden 字段归一与校验", () => {
  const n = normalizeSiteContent({
    customGroups: [
      {
        id: "c1",
        title: "笔记",
        path: "/notes/",
        items: [
          { id: "i1", name: "隐藏", url: "https://a.test", hidden: true },
          { id: "i2", name: "显示", url: "https://b.test" },
        ],
      },
    ],
  });
  assert.deepEqual(n.customGroups[0].items[0], { id: "i1", name: "隐藏", url: "https://a.test", hidden: true });
  assert.deepEqual(n.customGroups[0].items[1], { id: "i2", name: "显示", url: "https://b.test" });
});
