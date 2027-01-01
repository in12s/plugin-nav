package cn.in12.nav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import run.halo.app.core.extension.content.Category;
import run.halo.app.core.extension.content.Post;
import run.halo.app.core.extension.content.SinglePage;
import run.halo.app.core.extension.content.Tag;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * 站内内容聚合：配置归一/校验、分组构建（默认/自定义/覆盖/顺序/条数）与后台 inspect 视图。
 */
class NavSiteContentTest {

    /* ---------------- 配置归一与校验 ---------------- */

    @Test
    void normalizeSiteContentFillsDefaultsAndNormalizesPaths() {
        NavConfig.SiteContent raw = new NavConfig.SiteContent();
        raw.setPostsPath(" archives//2026 ");
        raw.setPagesPath("pages");
        raw.setCategoriesPath("/categories");
        raw.setTagsPath("");
        raw.setPostsTitle("  ");
        raw.setMaxTags(0);

        NavConfig.SiteContent c = NavValidator.normalizeSiteContent(raw);
        assertEquals("/archives/2026/", c.getPostsPath());
        assertEquals("/pages/", c.getPagesPath());
        assertEquals("/categories/", c.getCategoriesPath());
        assertEquals("/tags/", c.getTagsPath(), "空二级地址回退默认");
        assertEquals("最新文章", c.getPostsTitle());
        assertEquals(20, c.getMaxTags(), "0 回退默认条数");
        assertEquals(List.of("posts", "pages", "categories", "tags"), c.getGroupOrder());
        assertTrue(c.getCustomGroups().isEmpty());
        assertTrue(c.getOverrides().isEmpty());
        assertEquals(null, c.getItemOrders(), "默认不记录条目自定义顺序");

        // 根路径允许
        NavConfig.SiteContent root = new NavConfig.SiteContent();
        root.setPostsPath("/");
        assertEquals("/", NavValidator.normalizeSiteContent(root).getPostsPath());
    }

    @Test
    void normalizeSiteContentRejectsInvalidPathsTitlesMaxAndCustomGroups() {
        NavConfig.SiteContent tooLongPath = new NavConfig.SiteContent();
        tooLongPath.setPostsPath("/" + "a".repeat(50) + "/");
        NavValidationException longEx = assertThrows(NavValidationException.class,
            () -> NavValidator.normalizeSiteContent(tooLongPath));
        assertTrue(longEx.getMessage().contains("过长（最多 48 个字符）"), longEx.getMessage());

        NavConfig.SiteContent badPath = new NavConfig.SiteContent();
        badPath.setPagesPath("/Docs/");
        NavValidationException badEx = assertThrows(NavValidationException.class,
            () -> NavValidator.normalizeSiteContent(badPath));
        assertTrue(badEx.getMessage().contains("不合法"), badEx.getMessage());

        // 默认分组之间的二级地址重复由前端校验拦截；后端 normalizeSiteContent 只保证自定义分组不与已用地址重复
        NavConfig.SiteContent dupDefault = new NavConfig.SiteContent();
        dupDefault.setTagsPath("/archives/");
        assertEquals("/archives/", NavValidator.normalizeSiteContent(dupDefault).getTagsPath());

        NavConfig.SiteContent longTitle = new NavConfig.SiteContent();
        longTitle.setPostsTitle("标".repeat(21));
        assertThrows(NavValidationException.class, () -> NavValidator.normalizeSiteContent(longTitle));

        NavConfig.SiteContent badMax = new NavConfig.SiteContent();
        badMax.setPostsTitle("文章");
        badMax.setMaxPosts(51);
        assertThrows(NavValidationException.class, () -> NavValidator.normalizeSiteContent(badMax));

        NavConfig.SiteContent customNoPath = new NavConfig.SiteContent();
        NavConfig.CustomGroup g = customGroup("笔记", "", null);
        customNoPath.setCustomGroups(new ArrayList<>(List.of(g)));
        NavValidationException noPathEx = assertThrows(NavValidationException.class,
            () -> NavValidator.normalizeSiteContent(customNoPath));
        assertTrue(noPathEx.getMessage().contains("二级地址不能为空"), noPathEx.getMessage());

        NavConfig.SiteContent customDupPath = new NavConfig.SiteContent();
        customDupPath.setCustomGroups(new ArrayList<>(List.of(customGroup("笔记", "/archives/", null))));
        NavValidationException dupPathEx = assertThrows(NavValidationException.class,
            () -> NavValidator.normalizeSiteContent(customDupPath));
        assertTrue(dupPathEx.getMessage().contains("重复"), dupPathEx.getMessage());

        NavConfig.SiteContent tooManyGroups = new NavConfig.SiteContent();
        List<NavConfig.CustomGroup> many = new ArrayList<>();
        for (int i = 0; i < 13; i++) {
            many.add(customGroup("分组" + i, "/g" + i + "/", null));
        }
        tooManyGroups.setCustomGroups(many);
        NavValidationException manyEx = assertThrows(NavValidationException.class,
            () -> NavValidator.normalizeSiteContent(tooManyGroups));
        assertTrue(manyEx.getMessage().contains("不能超过 12 个"), manyEx.getMessage());

        NavConfig.SiteContent badMaxItems = new NavConfig.SiteContent();
        NavConfig.CustomGroup badMaxGroup = customGroup("笔记", "/notes/", 51);
        badMaxItems.setCustomGroups(new ArrayList<>(List.of(badMaxGroup)));
        NavValidationException maxEx = assertThrows(NavValidationException.class,
            () -> NavValidator.normalizeSiteContent(badMaxItems));
        assertTrue(maxEx.getMessage().contains("1~50"), maxEx.getMessage());
    }

    @Test
    void normalizeSiteContentNormalizesCustomGroupsItemsAndOrder() {
        NavConfig.CustomGroup g = customGroup("  笔记  ", "notes", 0);
        g.setEnabled(null);
        g.setItems(new ArrayList<>(List.of(
            customItem("  文档  ", " https://docs.example.com/a ", ""),
            customItem("", "https://docs.example.com/b", ""))));

        NavConfig.SiteContent c = new NavConfig.SiteContent();
        c.setGroupOrder(new ArrayList<>(List.of("tags", "ghost", "tags")));
        c.setCustomGroups(new ArrayList<>(List.of(g)));
        // 注意：第二个手动条目名称为空会触发校验，这里先修正为有名称条目
        g.getItems().get(1).setName("工具");
        g.getItems().get(1).setId("same-id");
        g.getItems().get(0).setId("same-id");

        NavConfig.SiteContent n = NavValidator.normalizeSiteContent(c);
        NavConfig.CustomGroup out = n.getCustomGroups().get(0);
        assertEquals("笔记", out.getTitle());
        assertEquals("/notes/", out.getPath());
        assertEquals(12, out.getMaxItems(), "0 回退默认条数");
        assertTrue(out.getEnabled(), "未设置时默认显示");
        assertNotNull(out.getId());
        assertEquals(12, out.getId().length());
        assertFalse("posts".equals(out.getId()));

        assertEquals(2, out.getItems().size());
        assertEquals("文档", out.getItems().get(0).getName());
        assertEquals("https://docs.example.com/a", out.getItems().get(0).getUrl());
        assertFalse(out.getItems().get(0).getId().equals(out.getItems().get(1).getId()), "重复 id 需重新生成");

        // 顺序：只保留有效键，并补齐默认分组与自定义分组；自定义分组不在顺序中时追加末尾
        assertEquals(List.of("tags", "posts", "pages", "categories", out.getId()), n.getGroupOrder());
    }

    @Test
    void normalizeSiteContentValidatesManualItemsAndOverrides() {
        NavConfig.SiteContent blankName = new NavConfig.SiteContent();
        NavConfig.CustomGroup g = customGroup("笔记", "/notes/", 12);
        g.setItems(new ArrayList<>(List.of(customItem(" ", "https://docs.example.com", ""))));
        blankName.setCustomGroups(new ArrayList<>(List.of(g)));
        NavValidationException nameEx = assertThrows(NavValidationException.class,
            () -> NavValidator.normalizeSiteContent(blankName));
        assertTrue(nameEx.getMessage().contains("缺少名称"), nameEx.getMessage());

        NavConfig.SiteContent longName = new NavConfig.SiteContent();
        NavConfig.CustomGroup lg = customGroup("笔记", "/notes/", 12);
        lg.setItems(new ArrayList<>(List.of(customItem("名".repeat(25), "https://docs.example.com", ""))));
        longName.setCustomGroups(new ArrayList<>(List.of(lg)));
        NavValidationException longNameEx = assertThrows(NavValidationException.class,
            () -> NavValidator.normalizeSiteContent(longName));
        assertTrue(longNameEx.getMessage().contains("过长（最多 24 字）"), longNameEx.getMessage());

        NavConfig.SiteContent badUrl = new NavConfig.SiteContent();
        NavConfig.CustomGroup bg = customGroup("笔记", "/notes/", 12);
        bg.setItems(new ArrayList<>(List.of(customItem("文档", "javascript:alert(1)", ""))));
        badUrl.setCustomGroups(new ArrayList<>(List.of(bg)));
        NavValidationException urlEx = assertThrows(NavValidationException.class,
            () -> NavValidator.normalizeSiteContent(badUrl));
        assertTrue(urlEx.getMessage().contains("链接不合法"), urlEx.getMessage());

        NavConfig.SiteContent tooManyItems = new NavConfig.SiteContent();
        NavConfig.CustomGroup tg = customGroup("笔记", "/notes/", 12);
        List<NavConfig.CustomItem> fiftyOne = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            fiftyOne.add(customItem("条目" + i, "https://docs.example.com/" + i, ""));
        }
        tg.setItems(fiftyOne);
        tooManyItems.setCustomGroups(new ArrayList<>(List.of(tg)));
        NavValidationException itemsEx = assertThrows(NavValidationException.class,
            () -> NavValidator.normalizeSiteContent(tooManyItems));
        assertTrue(itemsEx.getMessage().contains("不能超过 50 个"), itemsEx.getMessage());

        // overrides：去重、trim、空字段清理、无效条目丢弃
        NavConfig.SiteContent ov = new NavConfig.SiteContent();
        ov.setOverrides(new ArrayList<>(List.of(
            overrideItem(" https://a.example.com/x ", true, null, "  新名称  ", ""),
            overrideItem("https://a.example.com/x", false, true, "", ""),
            overrideItem("   ", true, null, "", ""),
            overrideItem("https://b.example.com/y", false, null, "", ""))));
        NavConfig.SiteContent no = NavValidator.normalizeSiteContent(ov);
        assertEquals(1, no.getOverrides().size());
        NavConfig.Override first = no.getOverrides().get(0);
        assertEquals("https://a.example.com/x", first.getUrl());
        assertEquals(Boolean.TRUE, first.getHidden());
        assertEquals(null, first.getPinned(), "未置顶时清为 null");
        assertEquals("新名称", first.getTitle());
        assertEquals(null, first.getLink(), "空链接清为 null");

        // pinned 三态：false 显式取消内容自带置顶需保留
        NavConfig.SiteContent unpin = new NavConfig.SiteContent();
        unpin.setOverrides(new ArrayList<>(List.of(
            overrideItem("https://a.example.com/x", null, false, "", ""))));
        NavConfig.SiteContent noUnpin = NavValidator.normalizeSiteContent(unpin);
        assertEquals(1, noUnpin.getOverrides().size());
        assertEquals(Boolean.FALSE, noUnpin.getOverrides().get(0).getPinned());

        NavConfig.SiteContent longOvTitle = new NavConfig.SiteContent();
        longOvTitle.setOverrides(new ArrayList<>(List.of(
            overrideItem("https://a.example.com/x", null, null, "名".repeat(25), ""))));
        assertThrows(NavValidationException.class, () -> NavValidator.normalizeSiteContent(longOvTitle));

        NavConfig.SiteContent badOvLink = new NavConfig.SiteContent();
        badOvLink.setOverrides(new ArrayList<>(List.of(
            overrideItem("https://a.example.com/x", null, null, "", "ftp://x"))));
        assertThrows(NavValidationException.class, () -> NavValidator.normalizeSiteContent(badOvLink));

        NavConfig.SiteContent manyOverrides = new NavConfig.SiteContent();
        List<NavConfig.Override> twoHundredOne = new ArrayList<>();
        for (int i = 0; i < 201; i++) {
            twoHundredOne.add(overrideItem("https://s.example.com/" + i, true, null, "", ""));
        }
        manyOverrides.setOverrides(twoHundredOne);
        NavValidationException ovEx = assertThrows(NavValidationException.class,
            () -> NavValidator.normalizeSiteContent(manyOverrides));
        assertTrue(ovEx.getMessage().contains("不能超过 200 条"), ovEx.getMessage());
    }

    @Test
    void normalizeSiteContentCleansItemOrdersAndManualHidden() {
        NavConfig.CustomGroup g = customGroup("笔记", "/notes/", 12);
        NavConfig.CustomItem hiddenItem = customItem("隐藏条目", "https://docs.example.com/h", "");
        hiddenItem.setHidden(true);
        NavConfig.CustomItem shownItem = customItem("显示条目", "https://docs.example.com/s", "");
        g.setItems(new ArrayList<>(List.of(hiddenItem, shownItem)));

        NavConfig.SiteContent c = new NavConfig.SiteContent();
        c.setCustomGroups(new ArrayList<>(List.of(g)));
        java.util.Map<String, java.util.List<String>> orders = new java.util.LinkedHashMap<>();
        orders.put(" posts ", java.util.Arrays.asList(" /archives/p2 ", "", "/archives/p2", "/archives/p1", "  "));
        orders.put("ghost", java.util.List.of("/archives/p1"));
        orders.put("posts2", java.util.List.of());
        c.setItemOrders(orders);

        NavConfig.SiteContent n = NavValidator.normalizeSiteContent(c);
        assertNotNull(n.getItemOrders());
        assertEquals(1, n.getItemOrders().size(), "不存在的分组键被丢弃");
        assertEquals(List.of("/archives/p2", "/archives/p1"), n.getItemOrders().get("posts"), "url 去空白 / 去空 / 去重并保持顺序");
        assertEquals(Boolean.TRUE, n.getCustomGroups().get(0).getItems().get(0).getHidden());
        assertEquals(null, n.getCustomGroups().get(0).getItems().get(1).getHidden(), "未隐藏时清为 null");

        NavConfig.SiteContent empty = new NavConfig.SiteContent();
        empty.setItemOrders(new java.util.LinkedHashMap<>());
        assertEquals(null, NavValidator.normalizeSiteContent(empty).getItemOrders(), "空映射归一为 null");

        NavConfig.SiteContent tooMany = new NavConfig.SiteContent();
        List<String> urls = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            urls.add("/archives/p" + i);
        }
        java.util.Map<String, java.util.List<String>> manyOrders = new java.util.LinkedHashMap<>();
        manyOrders.put("posts", urls);
        tooMany.setItemOrders(manyOrders);
        assertEquals(50, NavValidator.normalizeSiteContent(tooMany).getItemOrders().get("posts").size(), "单组最多记录 50 条");
    }

    /* ---------------- 分组构建与覆盖 ---------------- */

    @Test
    void loadAppliesCustomItemOrderBeforeDefaultOrder() {
        ReactiveExtensionClient client = mockClient();
        NavSiteContentService service = new NavSiteContentService(client, null);

        NavConfig.SiteContent cfg = new NavConfig.SiteContent();
        // posts 默认顺序：文章三（置顶）→ 文章二 → 文章一；自定义顺序只列前两条
        java.util.Map<String, java.util.List<String>> orders = new java.util.LinkedHashMap<>();
        orders.put("posts", java.util.List.of("/archives/p1", "/archives/p2"));
        cfg.setItemOrders(orders);
        cfg.setCustomGroups(new ArrayList<>(List.of(customGroupWithId("c1", "笔记", "/notes/", 12, true,
            new ArrayList<>(List.of(customItem("手记", "https://manual.example.com", "")))))));

        StepVerifier.create(service.load(cfg))
            .assertNext(groups -> {
                List<NavSiteContentService.ItemView> posts = groups.get(0).items();
                assertEquals(List.of("文章一", "文章二", "文章三", "笔记二", "笔记一"),
                    posts.stream().map(NavSiteContentService.ItemView::name).toList(),
                    "按自定义顺序（文章一 → 文章二）排最前，未列出的保持默认顺序（文章三 → 笔记二 → 笔记一）排后");
                assertEquals(List.of("/archives/p1", "/archives/p2", "/archives/p3", "/notes/n2", "/notes/n1"),
                    posts.stream().map(NavSiteContentService.ItemView::url).toList());

                // 自定义分组 c1 未配置顺序，手动条目在前、自动条目按发布时间倒序（笔记二 → 笔记一）
                NavSiteContentService.GroupView c1 = groups.stream()
                    .filter(g -> "c1".equals(g.key())).findFirst().orElseThrow();
                assertEquals(List.of("手记", "笔记二", "笔记一"),
                    c1.items().stream().map(NavSiteContentService.ItemView::name).toList());
            })
            .verifyComplete();

        // 自定义分组也支持自定义顺序
        NavConfig.SiteContent cfg2 = new NavConfig.SiteContent();
        cfg2.setCustomGroups(new ArrayList<>(List.of(customGroupWithId("c1", "笔记", "/notes/", 12, true, null))));
        java.util.Map<String, java.util.List<String>> orders2 = new java.util.LinkedHashMap<>();
        orders2.put("c1", java.util.List.of("/notes/n1"));
        cfg2.setItemOrders(orders2);
        StepVerifier.create(service.load(cfg2))
            .assertNext(groups -> {
                NavSiteContentService.GroupView c1 = groups.stream()
                    .filter(g -> "c1".equals(g.key())).findFirst().orElseThrow();
                assertEquals(List.of("笔记一", "笔记二"),
                    c1.items().stream().map(NavSiteContentService.ItemView::name).toList());
            })
            .verifyComplete();
    }

    @Test
    void loadAndInspectSkipHiddenManualItemsAndApplyOrder() {
        ReactiveExtensionClient client = mockClient();
        NavSiteContentService service = new NavSiteContentService(client, null);

        NavConfig.CustomItem hidden = customItem("隐藏条目", "https://docs.example.com/h", "mid1");
        hidden.setHidden(true);
        NavConfig.CustomItem shown = customItem("显示条目", "https://docs.example.com/s", "mid2");
        NavConfig.SiteContent cfg = new NavConfig.SiteContent();
        cfg.setCustomGroups(new ArrayList<>(List.of(customGroupWithId("c1", "笔记", "/notes/", 12, true,
            new ArrayList<>(List.of(hidden, shown))))));
        // 手动条目排序 token 为 m:<id>；先排显示条目，再排自动条目
        java.util.Map<String, java.util.List<String>> orders = new java.util.LinkedHashMap<>();
        orders.put("c1", java.util.List.of("m:mid2", "/notes/n1"));
        cfg.setItemOrders(orders);

        StepVerifier.create(service.load(cfg))
            .assertNext(groups -> {
                NavSiteContentService.GroupView c1 = groups.stream()
                    .filter(g -> "c1".equals(g.key())).findFirst().orElseThrow();
                assertEquals(List.of("显示条目", "笔记一", "笔记二"),
                    c1.items().stream().map(NavSiteContentService.ItemView::name).toList(),
                    "隐藏的手动条目不显示，其余按自定义顺序（显示条目 → 笔记一 → 笔记二）排列");
            })
            .verifyComplete();

        StepVerifier.create(service.inspect(cfg))
            .assertNext(groups -> {
                NavSiteContentService.AdminGroup c1 = groups.stream()
                    .filter(g -> "c1".equals(g.key())).findFirst().orElseThrow();
                assertEquals(2, c1.manual().size(), "inspect 保留隐藏的手动条目");
                assertFalse(c1.manual().get(0).hidden(), "自定义顺序 m:mid2 排最前");
                assertTrue(c1.manual().get(1).hidden());
                assertEquals("m:mid2", c1.manual().get(0).token(), "手动条目带排序 token");
                assertEquals("m:mid1", c1.manual().get(1).token());
                assertEquals(List.of("/notes/n1", "/notes/n2"),
                    c1.auto().stream().map(NavSiteContentService.AdminItem::url).toList(),
                    "inspect 与 load 共用自定义顺序");
            })
            .verifyComplete();
    }

    @Test
    void loadAggregatesContentAppliesOverridesAndLimits() {
        ReactiveExtensionClient client = mockClient();
        NavSiteContentService service = new NavSiteContentService(client, null);

        NavConfig.SiteContent cfg = new NavConfig.SiteContent();
        cfg.setMaxPosts(2);
        cfg.setMaxPages(1);
        cfg.setCustomGroups(new ArrayList<>(List.of(customGroupWithId("c1", "笔记", "/notes/", 12, true,
            new ArrayList<>(List.of(customItem("手记", "https://manual.example.com", "")))))));
        cfg.setGroupOrder(new ArrayList<>(List.of("posts", "c1", "pages", "categories", "tags")));
        cfg.setOverrides(new ArrayList<>(List.of(
            overrideItem("/archives/p1", true, null, "", ""),
            overrideItem("/archives/p2", null, true, "改名后的文章", "https://renamed.example.com/p2"))));

        StepVerifier.create(service.load(cfg))
            .assertNext(groups -> {
                // 顺序按 groupOrder，且 pages 在 c1 之后
                assertEquals(List.of("posts", "c1", "pages", "categories", "tags"),
                    groups.stream().map(NavSiteContentService.GroupView::key).toList());

                List<NavSiteContentService.ItemView> posts = groups.get(0).items();
                assertEquals("最新文章", groups.get(0).title());
                assertEquals(2, posts.size(), "条数受 maxPosts 限制");
                assertEquals("文章三", posts.get(0).name(), "内容自带置顶的文章排最前");
                assertEquals("改名后的文章", posts.get(1).name(), "覆盖置顶的文章排在其次并应用覆盖名称");
                assertEquals("https://renamed.example.com/p2", posts.get(1).url(), "改链接生效");
                assertFalse(posts.stream().anyMatch(it -> it.name().equals("文章一")), "被隐藏条目应跳过");

                NavSiteContentService.GroupView c1 = groups.get(1);
                assertEquals("笔记", c1.title());
                assertEquals(3, c1.items().size());
                assertEquals("手记", c1.items().get(0).name(), "手动条目排在自动条目之前");
                assertEquals("笔记二", c1.items().get(1).name(), "自定义分组按二级地址前缀聚合并按发布时间倒序");
                assertEquals("笔记一", c1.items().get(2).name());
            })
            .verifyComplete();
    }

    @Test
    void loadSkipsDisabledEmptyGroupsAndDisabledFeature() {
        ReactiveExtensionClient client = mockClient();
        NavSiteContentService service = new NavSiteContentService(client, null);

        NavConfig.SiteContent cfg = new NavConfig.SiteContent();
        cfg.setPostsEnabled(false);
        cfg.setPagesEnabled(false);
        cfg.setCategoriesEnabled(false);
        cfg.setTagsEnabled(false);
        StepVerifier.create(service.load(cfg))
            .assertNext(groups -> assertTrue(groups.isEmpty(), "所有分组关闭时不输出"))
            .verifyComplete();

        NavConfig.SiteContent disabled = new NavConfig.SiteContent();
        disabled.setEnabled(false);
        StepVerifier.create(service.load(disabled))
            .assertNext(groups -> assertTrue(groups.isEmpty(), "站内内容总开关关闭时不输出"))
            .verifyComplete();
    }

    @Test
    void loadCustomGroupAggregatesMatchingPathsOnly() {
        ReactiveExtensionClient client = mockClient();
        NavSiteContentService service = new NavSiteContentService(client, null);

        NavConfig.SiteContent cfg = new NavConfig.SiteContent();
        cfg.setPostsEnabled(false);
        cfg.setPagesEnabled(false);
        cfg.setCategoriesEnabled(false);
        cfg.setTagsEnabled(false);
        NavConfig.CustomGroup g = customGroupWithId("c2", "随笔", "/notes/", 5, true, null);
        cfg.setCustomGroups(new ArrayList<>(List.of(g)));

        StepVerifier.create(service.load(cfg))
            .assertNext(groups -> {
                assertEquals(1, groups.size());
                List<NavSiteContentService.ItemView> items = groups.get(0).items();
                assertEquals(2, items.size());
                assertEquals("笔记二", items.get(0).name());
                assertEquals("笔记一", items.get(1).name());
            })
            .verifyComplete();
    }

    @Test
    void loadFallsBackToEmptyWhenClientFails() {
        ReactiveExtensionClient client = mock(ReactiveExtensionClient.class);
        stubListError(client, Post.class);
        stubListError(client, SinglePage.class);
        stubListError(client, Category.class);
        stubListError(client, Tag.class);
        NavSiteContentService service = new NavSiteContentService(client, null);

        StepVerifier.create(service.load(new NavConfig.SiteContent()))
            .assertNext(groups -> assertTrue(groups.isEmpty()))
            .verifyComplete();
        StepVerifier.create(service.inspect(new NavConfig.SiteContent()))
            .assertNext(groups -> assertTrue(groups.isEmpty()))
            .verifyComplete();
    }

    @Test
    void inspectReturnsAllItemsIncludingHiddenWithoutLimits() {
        ReactiveExtensionClient client = mockClient();
        NavSiteContentService service = new NavSiteContentService(client, null);

        NavConfig.SiteContent cfg = new NavConfig.SiteContent();
        cfg.setMaxPosts(1);
        cfg.setPostsPath("/");
        cfg.setOverrides(new ArrayList<>(List.of(
            overrideItem("/archives/p1", true, null, "改个名", "https://new.example.com/p1"),
            overrideItem("/archives/p2", null, true, "", ""))));

        StepVerifier.create(service.inspect(cfg))
            .assertNext(groups -> {
                assertEquals(4, groups.size());
                NavSiteContentService.AdminGroup posts = groups.get(0);
                assertEquals("posts", posts.key());
                assertEquals("posts", posts.kind());
                assertEquals("/", posts.path());
                assertEquals(1, posts.max());
                List<NavSiteContentService.AdminItem> auto = posts.auto();
                assertEquals(5, auto.size(), "inspect 不按 max 截断，二级地址为 / 时聚合全部内容");
                assertEquals("/archives/p3", auto.get(0).url(), "内容置顶条目排最前");
                assertEquals("/archives/p2", auto.get(1).url(), "覆盖置顶条目排在其次");
                assertFalse(auto.get(1).hidden());
                assertEquals(null, auto.get(1).title());
                assertEquals(null, auto.get(1).link());
                NavSiteContentService.AdminItem p1 = auto.stream()
                    .filter(it -> "/archives/p1".equals(it.url())).findFirst().orElseThrow();
                assertTrue(p1.hidden());
                assertEquals("改个名", p1.title());
                assertEquals("https://new.example.com/p1", p1.link());
                assertEquals("改个名", p1.name());
            })
            .verifyComplete();
    }

    @Test
    void inspectIncludesCustomManualItemsAndDefaults() {
        ReactiveExtensionClient client = mockClient();
        NavSiteContentService service = new NavSiteContentService(client, null);

        NavConfig.SiteContent cfg = new NavConfig.SiteContent();
        cfg.setPostsEnabled(false);
        cfg.setPagesEnabled(false);
        cfg.setCategoriesEnabled(false);
        cfg.setTagsEnabled(false);
        NavConfig.CustomGroup g = customGroupWithId("c3", "自定义", "/notes/", 12, true,
            new ArrayList<>(List.of(customItem("手记", "https://manual.example.com", ""))));
        cfg.setCustomGroups(new ArrayList<>(List.of(g)));

        StepVerifier.create(service.inspect(cfg))
            .assertNext(groups -> {
                NavSiteContentService.AdminGroup custom = groups.stream()
                    .filter(x -> "c3".equals(x.key())).findFirst().orElseThrow();
                assertEquals("custom", custom.kind());
                assertEquals("自定义", custom.title());
                assertEquals("/notes/", custom.path());
                assertTrue(custom.enabled());
                assertEquals(12, custom.max());
                assertEquals(2, custom.auto().size());
                assertEquals(1, custom.manual().size());
                assertEquals("手记", custom.manual().get(0).name());
                assertEquals("https://manual.example.com", custom.manual().get(0).url());
            })
            .verifyComplete();
    }

    @Test
    void inspectToleratesNullConfigAndKeepsGroupDefaults() {
        ReactiveExtensionClient client = mockClient();
        NavSiteContentService service = new NavSiteContentService(client, null);

        StepVerifier.create(service.inspect(null))
            .assertNext(groups -> {
                assertEquals(List.of("posts", "pages", "categories", "tags"),
                    groups.stream().filter(NavSiteContentService.AdminGroup::enabled)
                        .map(NavSiteContentService.AdminGroup::key).toList());
                assertEquals("最新文章", groups.get(0).title());
                assertEquals("/archives/", groups.get(0).path());
            })
            .verifyComplete();
    }

    @Test
    void loadCachesAggregatedContentWithinTtlAndInvalidates() {
        ReactiveExtensionClient client = mockClient();
        NavSiteContentService service = new NavSiteContentService(client, null);
        NavConfig.SiteContent cfg = new NavConfig.SiteContent();

        StepVerifier.create(service.load(cfg)).expectNextCount(1).verifyComplete();
        StepVerifier.create(service.load(cfg)).expectNextCount(1).verifyComplete();
        org.mockito.Mockito.verify(client, org.mockito.Mockito.times(1))
            .listAll(org.mockito.ArgumentMatchers.eq(Post.class), any(ListOptions.class), any(org.springframework.data.domain.Sort.class));
        org.mockito.Mockito.verify(client, org.mockito.Mockito.times(1))
            .listAll(org.mockito.ArgumentMatchers.eq(Tag.class), any(ListOptions.class), any(org.springframework.data.domain.Sort.class));

        // 保存配置后缓存立即失效，下一次读取重新聚合
        service.invalidateCache();
        StepVerifier.create(service.inspect(cfg)).expectNextCount(1).verifyComplete();
        org.mockito.Mockito.verify(client, org.mockito.Mockito.times(2))
            .listAll(org.mockito.ArgumentMatchers.eq(Post.class), any(ListOptions.class), any(org.springframework.data.domain.Sort.class));
    }

    @Test
    void loadCacheExpiresAfterTtl() throws Exception {
        ReactiveExtensionClient client = mockClient();
        NavSiteContentService service = new NavSiteContentService(client, 1_000_000L);
        NavConfig.SiteContent cfg = new NavConfig.SiteContent();
        StepVerifier.create(service.load(cfg)).expectNextCount(1).verifyComplete();
        Thread.sleep(5);
        StepVerifier.create(service.load(cfg)).expectNextCount(1).verifyComplete();
        org.mockito.Mockito.verify(client, org.mockito.Mockito.times(2))
            .listAll(org.mockito.ArgumentMatchers.eq(Post.class), any(ListOptions.class), any(org.springframework.data.domain.Sort.class));
    }

    @Test
    void configSaveInvalidatesSiteContentCache() {
        ReactiveExtensionClient client = mockClient();
        NavConfig cfg = new NavConfig();
        cfg.setSpec(NavValidator.defaultSpec());
        org.mockito.Mockito.when(client.fetch(NavConfig.class, NavConfigService.CONFIG_NAME))
            .thenReturn(Mono.just(cfg));
        org.mockito.Mockito.when(client.update(org.mockito.ArgumentMatchers.any(NavConfig.class)))
            .thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        NavConfigService configService = new NavConfigService(client);
        NavSiteContentService siteContent = new NavSiteContentService(client, configService);
        NavConfig.SiteContent sc = new NavConfig.SiteContent();

        StepVerifier.create(siteContent.load(sc)).expectNextCount(1).verifyComplete();
        org.mockito.Mockito.verify(client, org.mockito.Mockito.times(1))
            .listAll(org.mockito.ArgumentMatchers.eq(Post.class), any(ListOptions.class), any(org.springframework.data.domain.Sort.class));

        NavConfig.Spec incoming = NavValidator.defaultSpec();
        StepVerifier.create(configService.save(incoming)).expectNextCount(1).verifyComplete();

        StepVerifier.create(siteContent.load(sc)).expectNextCount(1).verifyComplete();
        org.mockito.Mockito.verify(client, org.mockito.Mockito.times(2))
            .listAll(org.mockito.ArgumentMatchers.eq(Post.class), any(ListOptions.class), any(org.springframework.data.domain.Sort.class));
    }

    @Test
    void pathOfExtractsPathFromAbsoluteAndRelativeUrls() {
        assertEquals("/archives/hello", NavSiteContentService.pathOf("https://example.com/archives/hello?x=1"));
        assertEquals("/tags/java", NavSiteContentService.pathOf("/tags/java"));
        assertEquals("/pages/about", NavSiteContentService.pathOf("pages/about"));
        assertEquals("", NavSiteContentService.pathOf("  "));
    }

    @Test
    void renderPageOutputsGroupKeyAsDataRkey() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        List<NavSiteContentService.GroupView> groups = List.of(
            new NavSiteContentService.GroupView("posts", "最新文章",
                List.of(new NavSiteContentService.ItemView("文章一", "/archives/p1"))),
            new NavSiteContentService.GroupView("c1", "<b>自定义</b>",
                List.of(new NavSiteContentService.ItemView("手记", "https://manual.example.com"))));

        String html = new NavRender().renderPage(spec, groups);
        assertTrue(html.contains("<h2 data-n=\"1\" data-rkey=\"posts\" data-kind=\"inner\">最新文章</h2>"), html);
        assertTrue(html.contains("data-rkey=\"c1\""), "自定义分组需输出分组 id");
        assertFalse(html.contains("<b>自定义</b>"));
        assertTrue(html.contains("&lt;b&gt;自定义&lt;/b&gt;"));
    }

    /* ---------------- 站内链接基址（博客站点地址） ---------------- */

    @Test
    void normalizeSiteBaseUrlAcceptsDomainsAndRejectsInvalidValues() {
        assertEquals("", NavValidator.siteBaseUrl(null));
        assertEquals("", NavValidator.siteBaseUrl("   "));
        assertEquals("https://liix.cn", NavValidator.siteBaseUrl("https://liix.cn"));
        assertEquals("https://liix.cn", NavValidator.siteBaseUrl(" https://Liix.CN/archives/2026/?x=1#top "),
            "去路径 / 查询 / 片段并转小写");
        assertEquals("https://liix.cn", NavValidator.siteBaseUrl("liix.cn"), "省略协议默认补 https");
        assertEquals("https://liix.cn", NavValidator.siteBaseUrl("https://liix.cn:443"), "默认端口去掉");
        assertEquals("http://liix.cn", NavValidator.siteBaseUrl("http://liix.cn:80"));
        assertEquals("https://liix.cn:8443", NavValidator.siteBaseUrl("https://liix.cn:8443/"), "非默认端口保留");
        assertEquals("https://blog.liix.cn", NavValidator.siteBaseUrl("blog.liix.cn"), "保留子域名原样拼接");
        assertEquals("http://127.0.0.1:8090", NavValidator.siteBaseUrl("http://127.0.0.1:8090/"));
        assertEquals("https://localhost:8080", NavValidator.siteBaseUrl("localhost:8080"), "省略协议默认补 https，端口保留");
        assertEquals("http://localhost:8080", NavValidator.siteBaseUrl("http://localhost:8080"));

        NavValidationException ftpEx = assertThrows(NavValidationException.class,
            () -> NavValidator.siteBaseUrl("ftp://liix.cn"));
        assertTrue(ftpEx.getMessage().contains("不合法"), ftpEx.getMessage());
        assertThrows(NavValidationException.class, () -> NavValidator.siteBaseUrl("javascript:alert(1)"));
        assertThrows(NavValidationException.class, () -> NavValidator.siteBaseUrl("https://user:pw@liix.cn"));
        assertThrows(NavValidationException.class, () -> NavValidator.siteBaseUrl("https://liix.cn/a b"));
        assertThrows(NavValidationException.class, () -> NavValidator.siteBaseUrl("https://liix.cn/\"onload=x"));
        assertThrows(NavValidationException.class, () -> NavValidator.siteBaseUrl("https://" + "a".repeat(320) + ".cn"));
        assertThrows(NavValidationException.class, () -> NavValidator.siteBaseUrl("https://liix.cn:99999"));
        assertThrows(NavValidationException.class, () -> NavValidator.siteBaseUrl("https://-bad.cn"));

        // normalizeSiteContent 会把合法值归一后写回
        NavConfig.SiteContent c = new NavConfig.SiteContent();
        c.setSiteBaseUrl(" Liix.CN/blog/ ");
        assertEquals("https://liix.cn", NavValidator.normalizeSiteContent(c).getSiteBaseUrl());
    }

    @Test
    void defaultSiteBaseKeepsMainDomainOfNavigationHost() {
        assertEquals("https://liix.cn", NavValidator.defaultSiteBase("https", "nav.liix.cn"));
        assertEquals("http://liix.cn", NavValidator.defaultSiteBase("http", "nav.liix.cn"));
        assertEquals("https://liix.cn", NavValidator.defaultSiteBase("https", "liix.cn:443"));
        assertEquals("http://liix.cn", NavValidator.defaultSiteBase("http", "nav.liix.cn:80"));
        assertEquals("http://liix.cn:8090", NavValidator.defaultSiteBase("http", "nav.liix.cn:8090"), "非默认端口保留");
        assertEquals("https://liix.com.cn", NavValidator.defaultSiteBase("https", "nav.liix.com.cn"), "二级公共后缀保留三段");
        assertEquals("https://example.co.jp", NavValidator.defaultSiteBase("https", "blog.example.co.jp"));
        assertEquals("https://liix.cn", NavValidator.defaultSiteBase("https", "A.B.Liix.CN"), "多级子域名只保留主域名");
        assertEquals("http://127.0.0.1:8090", NavValidator.defaultSiteBase("http", "127.0.0.1:8090"), "IP 原样保留");
        assertEquals("https://localhost", NavValidator.defaultSiteBase("https", "localhost"));
        assertEquals("https://[::1]:8090", NavValidator.defaultSiteBase("https", "[::1]:8090"), "IPv6 原样保留");
        assertEquals("", NavValidator.defaultSiteBase("https", ""), "无 Host 返回空串");
        assertEquals("", NavValidator.defaultSiteBase("https", "bad host"));
        assertEquals("https://liix.cn", NavValidator.defaultSiteBase("", "nav.liix.cn"), "缺失协议默认 https");
    }

    @Test
    void loadJoinsSiteBaseUrlAndKeepsOverridesKeysOnOriginalUrls() {
        ReactiveExtensionClient client = mockClient();
        NavSiteContentService service = new NavSiteContentService(client, null);

        NavConfig.SiteContent cfg = new NavConfig.SiteContent();
        // 覆盖与排序仍使用原始相对 url 作为键
        cfg.setOverrides(new ArrayList<>(List.of(
            overrideItem("/archives/p2", null, null, "改名后的文章", "https://renamed.example.com/p2"))));
        java.util.Map<String, java.util.List<String>> orders = new java.util.LinkedHashMap<>();
        orders.put("posts", java.util.List.of("/archives/p1", "/archives/p2"));
        cfg.setItemOrders(orders);
        cfg.setCustomGroups(new ArrayList<>(List.of(customGroupWithId("c1", "笔记", "/notes/", 12, true,
            new ArrayList<>(List.of(customItem("手记", "https://manual.example.com", "")))))));

        // 显式配置博客站点地址：自动条目拼接到该基址，覆盖链接与手动条目保持原样
        cfg.setSiteBaseUrl("https://liix.cn/");
        StepVerifier.create(service.load(cfg))
            .assertNext(groups -> {
                List<NavSiteContentService.ItemView> posts = groups.get(0).items();
                assertEquals(List.of("文章一", "改名后的文章", "文章三", "笔记二", "笔记一"),
                    posts.stream().map(NavSiteContentService.ItemView::name).toList());
                assertEquals(List.of(
                        "https://liix.cn/archives/p1",
                        "https://renamed.example.com/p2",
                        "https://liix.cn/archives/p3",
                        "https://liix.cn/notes/n2",
                        "https://liix.cn/notes/n1"),
                    posts.stream().map(NavSiteContentService.ItemView::url).toList());
                NavSiteContentService.GroupView c1 = groups.stream()
                    .filter(g -> "c1".equals(g.key())).findFirst().orElseThrow();
                assertEquals("https://manual.example.com", c1.items().get(0).url(), "手动条目保持绝对地址不变");
                assertEquals("https://liix.cn/notes/n2", c1.items().get(1).url());
            })
            .verifyComplete();

        // 未配置博客站点地址：回退到请求推导的默认基址（导航站主域名）
        cfg.setSiteBaseUrl("");
        StepVerifier.create(service.load(cfg, "https://liix.cn"))
            .assertNext(groups -> assertEquals("https://liix.cn/archives/p1", groups.get(0).items().get(0).url()))
            .verifyComplete();

        // 基址均为空：保持相对链接
        StepVerifier.create(service.load(cfg))
            .assertNext(groups -> assertEquals("/archives/p1", groups.get(0).items().get(0).url()))
            .verifyComplete();
    }

    @Test
    void loadKeepsAbsolutePermalinksAndInspectKeepsOriginalUrls() {
        ReactiveExtensionClient client = mockClient();
        NavSiteContentService service = new NavSiteContentService(client, null);

        // 内容自带绝对地址的永久链接不重写主机
        assertEquals("https://blog.example.com/archives/hello",
            NavSiteContentService.joinBase("https://liix.cn", "https://blog.example.com/archives/hello"));
        assertEquals("https://liix.cn/archives/hello?x=1",
            NavSiteContentService.joinBase("https://liix.cn/", "/archives/hello?x=1"), "基址末尾斜杠不重复拼接");
        assertEquals("/archives/hello", NavSiteContentService.joinBase("", "/archives/hello"));

        // inspect 返回给后台编辑的条目 url 仍为原始 url（覆盖与排序的键），不受基址影响
        NavConfig.SiteContent cfg = new NavConfig.SiteContent();
        cfg.setSiteBaseUrl("https://liix.cn");
        cfg.setOverrides(new ArrayList<>(List.of(overrideItem("/archives/p1", true, null, "", ""))));
        StepVerifier.create(service.inspect(cfg))
            .assertNext(groups -> {
                NavSiteContentService.AdminGroup posts = groups.get(0);
                assertTrue(posts.auto().stream().anyMatch(it -> "/archives/p1".equals(it.url())),
                    "inspect 使用原始 url 作为覆盖与排序键");
                assertFalse(posts.auto().stream().anyMatch(it -> it.url().startsWith("https://liix.cn")),
                    "inspect 不拼接基址");
            })
            .verifyComplete();
    }

    @Test
    void renderPageAddsSafeLinkAttrsForAbsoluteSiteLinksOnly() {
        NavConfig.Spec spec = NavValidator.defaultSpec();
        List<NavSiteContentService.GroupView> groups = List.of(
            new NavSiteContentService.GroupView("posts", "最新文章", List.of(
                new NavSiteContentService.ItemView("站内绝对链接", "https://liix.cn/archives/p1"),
                new NavSiteContentService.ItemView("相对链接", "/archives/p2"))));

        String html = new NavRender().renderPage(spec, groups);
        assertTrue(html.contains(
            "<a class=\"card inner\" href=\"https://liix.cn/archives/p1\" target=\"_blank\" rel=\"noopener noreferrer\" data-search="),
            "拼接基址后的站内链接与外部站点一致：新窗口打开并隔离 opener");
        assertTrue(html.contains("<a class=\"card inner\" href=\"/archives/p2\" data-search="),
            "相对链接保持原样，不加 target");
    }

    /* ---------------- 测试数据构造 ---------------- */

    private static NavConfig.CustomGroup customGroup(String title, String path, Integer maxItems) {
        NavConfig.CustomGroup g = new NavConfig.CustomGroup();
        g.setTitle(title);
        g.setPath(path);
        g.setMaxItems(maxItems);
        return g;
    }

    private static NavConfig.CustomGroup customGroupWithId(String id, String title, String path,
        int maxItems, boolean enabled, List<NavConfig.CustomItem> items) {
        NavConfig.CustomGroup g = customGroup(title, path, maxItems);
        g.setId(id);
        g.setEnabled(enabled);
        g.setItems(items);
        return g;
    }

    private static NavConfig.CustomItem customItem(String name, String url, String id) {
        NavConfig.CustomItem it = new NavConfig.CustomItem();
        it.setName(name);
        it.setUrl(url);
        it.setId(id);
        return it;
    }

    private static NavConfig.Override overrideItem(String url, Boolean hidden, Boolean pinned, String title, String link) {
        NavConfig.Override ov = new NavConfig.Override();
        ov.setUrl(url);
        ov.setHidden(hidden);
        ov.setPinned(pinned);
        ov.setTitle(title);
        ov.setLink(link);
        return ov;
    }

    /** 3 篇文章（其中 p1 置顶）、1 个独立页面、1 个分类、1 个标签，以及 2 篇路径以 /notes/ 开头的文章。 */
    private static ReactiveExtensionClient mockClient() {
        ReactiveExtensionClient client = mock(ReactiveExtensionClient.class);
        List<Post> posts = List.of(
            post("p1", "文章一", "/archives/p1", Instant.parse("2026-01-01T00:00:00Z"), false),
            post("p2", "文章二", "/archives/p2", Instant.parse("2026-01-02T00:00:00Z"), false),
            post("p3", "文章三", "/archives/p3", Instant.parse("2026-01-03T00:00:00Z"), true),
            post("n1", "笔记一", "/notes/n1", Instant.parse("2026-01-04T00:00:00Z"), false),
            post("n2", "笔记二", "/notes/n2", Instant.parse("2026-01-05T00:00:00Z"), false));
        List<SinglePage> pages = List.of(singlePage("pg1", "关于本站", "/pages/about"));
        List<Category> categories = List.of(category("cat1", "技术", "/categories/tech", 3));
        List<Tag> tags = List.of(tag("tag1", "Java", "/tags/java", 5));

        stubList(client, Post.class, posts);
        stubList(client, SinglePage.class, pages);
        stubList(client, Category.class, categories);
        stubList(client, Tag.class, tags);
        return client;
    }

    private static <E extends run.halo.app.extension.Extension> void stubList(
        ReactiveExtensionClient client, Class<E> type, List<?> data) {
        org.mockito.Mockito.doReturn(Flux.fromIterable(data)).when(client)
            .listAll(org.mockito.ArgumentMatchers.eq(type), any(ListOptions.class), any(org.springframework.data.domain.Sort.class));
    }

    private static <E extends run.halo.app.extension.Extension> void stubListError(
        ReactiveExtensionClient client, Class<E> type) {
        org.mockito.Mockito.doReturn(Flux.error(new IllegalStateException("db down"))).when(client)
            .listAll(org.mockito.ArgumentMatchers.eq(type), any(ListOptions.class), any(org.springframework.data.domain.Sort.class));
    }

    private static Post post(String name, String title, String permalink, Instant time, boolean pinned) {
        Post p = new Post();
        Metadata meta = new Metadata();
        meta.setName(name);
        p.setMetadata(meta);
        Post.PostSpec spec = new Post.PostSpec();
        spec.setTitle(title);
        spec.setPublishTime(time);
        spec.setPinned(pinned);
        p.setSpec(spec);
        Post.PostStatus status = new Post.PostStatus();
        status.setPermalink(permalink);
        p.setStatus(status);
        return p;
    }

    private static SinglePage singlePage(String name, String title, String permalink) {
        SinglePage p = new SinglePage();
        Metadata meta = new Metadata();
        meta.setName(name);
        p.setMetadata(meta);
        SinglePage.SinglePageSpec spec = new SinglePage.SinglePageSpec();
        spec.setTitle(title);
        spec.setPublishTime(Instant.parse("2026-01-06T00:00:00Z"));
        p.setSpec(spec);
        SinglePage.SinglePageStatus status = new SinglePage.SinglePageStatus();
        status.setPermalink(permalink);
        p.setStatus(status);
        return p;
    }

    private static Category category(String name, String displayName, String permalink, int priority) {
        Category c = new Category();
        Metadata meta = new Metadata();
        meta.setName(name);
        c.setMetadata(meta);
        Category.CategorySpec spec = new Category.CategorySpec();
        spec.setDisplayName(displayName);
        spec.setPriority(priority);
        c.setSpec(spec);
        Category.CategoryStatus status = new Category.CategoryStatus();
        status.setPermalink(permalink);
        c.setStatus(status);
        return c;
    }

    private static Tag tag(String name, String displayName, String permalink, int postCount) {
        Tag t = new Tag();
        Metadata meta = new Metadata();
        meta.setName(name);
        t.setMetadata(meta);
        Tag.TagSpec spec = new Tag.TagSpec();
        spec.setDisplayName(displayName);
        t.setSpec(spec);
        Tag.TagStatus status = new Tag.TagStatus();
        status.setPermalink(permalink);
        status.setPostCount(postCount);
        t.setStatus(status);
        return t;
    }
}
