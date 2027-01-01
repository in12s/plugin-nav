package cn.in12.nav;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.content.Category;
import run.halo.app.core.extension.content.Post;
import run.halo.app.core.extension.content.SinglePage;
import run.halo.app.core.extension.content.Tag;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * 前台路由缓存策略：/nav 带内容 ETag + Cache-Control: no-cache，命中 If-None-Match 时返回 304；
 * 内置 Logo 静态资源长期缓存。
 */
class NavPageRouterTest {

    private static NavPageRouter router(ReactiveExtensionClient client) {
        NavConfigService service = new NavConfigService(client);
        return new NavPageRouter(service, new NavRender(), new NavSiteContentService(client, service));
    }

    private static ReactiveExtensionClient client() {
        ReactiveExtensionClient client = mock(ReactiveExtensionClient.class);
        NavConfig cfg = new NavConfig();
        cfg.setSpec(NavValidator.defaultSpec());
        when(client.fetch(NavConfig.class, NavConfigService.CONFIG_NAME)).thenReturn(Mono.just(cfg));
        when(client.listAll(org.mockito.ArgumentMatchers.eq(Post.class), any(), any())).thenReturn(Flux.empty());
        when(client.listAll(org.mockito.ArgumentMatchers.eq(SinglePage.class), any(), any())).thenReturn(Flux.empty());
        when(client.listAll(org.mockito.ArgumentMatchers.eq(Category.class), any(), any())).thenReturn(Flux.empty());
        when(client.listAll(org.mockito.ArgumentMatchers.eq(Tag.class), any(), any())).thenReturn(Flux.empty());
        return client;
    }

    @Test
    void etagIsStableForSameContentAndChangesWithContent() {
        String a = NavPageRouter.etagOf("<html>a</html>");
        String b = NavPageRouter.etagOf("<html>a</html>");
        String c = NavPageRouter.etagOf("<html>b</html>");
        assertNotNull(a);
        assertTrue(a.startsWith("W/\"") && a.endsWith("\""));
        assertEquals(a, b);
        assertFalse(a.equals(c));
    }

    @Test
    void ifNoneMatchMatchesWeakOrStrongComparisons() {
        String etag = "W/\"abc\"";
        assertTrue(NavPageRouter.matches("W/\"abc\"", etag));
        assertTrue(NavPageRouter.matches("\"abc\"", etag), "弱比较忽略 W/ 前缀");
        assertTrue(NavPageRouter.matches("\"x\", W/\"abc\"", etag), "支持逗号分隔多值");
        assertTrue(NavPageRouter.matches("*", etag));
        assertFalse(NavPageRouter.matches("\"zzz\"", etag));
        assertFalse(NavPageRouter.matches(null, etag));
    }

    @Test
    void publicPageReturnsEtagAndNotModifiedForMatchingIfNoneMatch() {
        WebTestClient web = WebTestClient.bindToRouterFunction(router(client()).navPageRoutes()).build();

        EntityExchangeResult<byte[]> first = web.get().uri(NavRender.PUBLIC_PATH)
            .exchange()
            .expectStatus().isOk()
            .expectHeader().valueEquals("Cache-Control", "no-cache")
            .expectHeader().exists("ETag")
            .expectBody().returnResult();
        String etag = first.getResponseHeaders().getFirst("ETag");
        assertNotNull(etag);
        String html = new String(first.getResponseBody(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(html.contains("id=\"brandLogo\""), "导航页应输出 Logo 节点");
        assertFalse(html.contains("id=\"brandLogo\" src=\"/nav/logo.png\""), "默认 Logo 不应写死根绝对路径");

        web.get().uri(NavRender.PUBLIC_PATH).header("If-None-Match", etag)
            .exchange()
            .expectStatus().isEqualTo(304)
            .expectHeader().valueEquals("ETag", etag)
            .expectHeader().valueEquals("Cache-Control", "no-cache");

        web.get().uri(NavRender.PUBLIC_PATH).header("If-None-Match", "W/\"stale\"")
            .exchange()
            .expectStatus().isOk();
    }

    @Test
    void publicPageJoinsSiteContentLinksWithMainDomainOfHostByDefault() {
        ReactiveExtensionClient client = mock(ReactiveExtensionClient.class);
        NavConfig cfg = new NavConfig();
        NavConfig.Spec spec = NavValidator.defaultSpec();
        cfg.setSpec(spec);
        when(client.fetch(NavConfig.class, NavConfigService.CONFIG_NAME)).thenReturn(Mono.just(cfg));
        Post post = new Post();
        run.halo.app.extension.Metadata meta = new run.halo.app.extension.Metadata();
        meta.setName("hello");
        post.setMetadata(meta);
        Post.PostSpec ps = new Post.PostSpec();
        ps.setTitle("你好世界");
        ps.setPublishTime(java.time.Instant.parse("2026-01-01T00:00:00Z"));
        post.setSpec(ps);
        Post.PostStatus st = new Post.PostStatus();
        st.setPermalink("/archives/hello");
        post.setStatus(st);
        when(client.listAll(org.mockito.ArgumentMatchers.eq(Post.class), any(), any())).thenReturn(Flux.just(post));
        when(client.listAll(org.mockito.ArgumentMatchers.eq(SinglePage.class), any(), any())).thenReturn(Flux.empty());
        when(client.listAll(org.mockito.ArgumentMatchers.eq(Category.class), any(), any())).thenReturn(Flux.empty());
        when(client.listAll(org.mockito.ArgumentMatchers.eq(Tag.class), any(), any())).thenReturn(Flux.empty());
        WebTestClient web = WebTestClient.bindToRouterFunction(router(client).navPageRoutes()).build();

        // 默认基址 = 导航站主域名（nav.liix.cn → liix.cn），再拼接文章路径
        web.get().uri(NavRender.PUBLIC_PATH).header("Host", "nav.liix.cn")
            .header("X-Forwarded-Proto", "https")
            .exchange()
            .expectStatus().isOk()
            .expectBody(String.class)
            .value(html -> {
                assertTrue(html.contains("href=\"https://liix.cn/archives/hello\""), html);
                assertTrue(html.contains("target=\"_blank\" rel=\"noopener noreferrer\" data-search="), html);
            });

        // 后台配置的博客站点地址优先于默认主域名
        cfg.getSpec().getSettings().getSiteContent().setSiteBaseUrl("https://blog.liix.cn");
        web.get().uri(NavRender.PUBLIC_PATH).header("Host", "nav.liix.cn")
            .exchange()
            .expectStatus().isOk()
            .expectBody(String.class)
            .value(html -> assertTrue(html.contains("href=\"https://blog.liix.cn/archives/hello\""), html));
    }

    @Test
    void builtinLogoIsServedWithLongCache() {
        WebTestClient web = WebTestClient.bindToRouterFunction(router(mock(ReactiveExtensionClient.class)).navPageRoutes()).build();
        web.get().uri(NavRender.LOGO_PATH)
            .exchange()
            .expectStatus().isOk()
            .expectHeader().contentType("image/png")
            .expectHeader().valueMatches("Cache-Control", ".*immutable.*")
            .expectBody().consumeWith(r -> assertTrue(r.getResponseBody().length < 30_000));
    }
}
