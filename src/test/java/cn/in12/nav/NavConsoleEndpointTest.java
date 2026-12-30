package cn.in12.nav;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

/**
 * NavConsoleEndpoint 的 GET /site-groups：返回后台站内导航条目（含 hidden / manual）与错误映射。
 */
class NavConsoleEndpointTest {

    private static NavConfig config() {
        NavConfig cfg = new NavConfig();
        NavConfig.Spec spec = new NavConfig.Spec();
        NavConfig.Settings settings = new NavConfig.Settings();
        settings.setSiteContent(new NavConfig.SiteContent());
        spec.setSettings(settings);
        cfg.setSpec(spec);
        return cfg;
    }

    private static WebTestClient client(NavConfigService service, NavSiteContentService siteContent) {
        return WebTestClient
            .bindToRouterFunction(new NavConsoleEndpoint(service, new NavRender(), siteContent).endpoint())
            .build();
    }

    @Test
    void siteGroupsReturnsInspectedGroups() {
        NavConfigService service = mock(NavConfigService.class);
        when(service.getConfig()).thenReturn(Mono.just(config()));
        NavSiteContentService siteContent = mock(NavSiteContentService.class);
        when(siteContent.inspect(any())).thenReturn(Mono.just(List.of(
            new NavSiteContentService.AdminGroup("posts", "posts", "最新文章", "/archives/", true, 12,
                List.of(new NavSiteContentService.AdminItem("文章一", "/archives/p1", false, false, null, null)),
                List.of()),
            new NavSiteContentService.AdminGroup("c1", "custom", "笔记", "/notes/", true, 12,
                List.of(),
                List.of(new NavSiteContentService.AdminItem("手记", "https://manual.example.com", false, false, null, null))))));

        client(service, siteContent).get().uri("/site-groups")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.groups.length()").isEqualTo(2)
            .jsonPath("$.groups[0].key").isEqualTo("posts")
            .jsonPath("$.groups[0].kind").isEqualTo("posts")
            .jsonPath("$.groups[0].title").isEqualTo("最新文章")
            .jsonPath("$.groups[0].path").isEqualTo("/archives/")
            .jsonPath("$.groups[0].enabled").isEqualTo(true)
            .jsonPath("$.groups[0].max").isEqualTo(12)
            .jsonPath("$.groups[0].auto[0].name").isEqualTo("文章一")
            .jsonPath("$.groups[0].auto[0].url").isEqualTo("/archives/p1")
            .jsonPath("$.groups[0].auto[0].hidden").isEqualTo(false)
            .jsonPath("$.groups[0].auto[0].pinned").isEqualTo(false)
            .jsonPath("$.groups[1].key").isEqualTo("c1")
            .jsonPath("$.groups[1].kind").isEqualTo("custom")
            .jsonPath("$.groups[1].manual[0].name").isEqualTo("手记")
            .jsonPath("$.groups[1].manual[0].url").isEqualTo("https://manual.example.com")
            .jsonPath("$.groups[1].manual[0].hidden").isEqualTo(false);
    }

    @Test
    void siteGroupsMapsFailureTo500WithMessage() {
        NavConfigService service = mock(NavConfigService.class);
        when(service.getConfig()).thenReturn(Mono.error(new IllegalStateException("boom")));

        client(service, mock(NavSiteContentService.class)).get().uri("/site-groups")
            .exchange()
            .expectStatus().isEqualTo(500)
            .expectBody()
            .jsonPath("$.error").isNotEmpty();
    }

    @Test
    void removedRoutesAreNotMapped() {
        WebTestClient client = client(mock(NavConfigService.class), mock(NavSiteContentService.class));
        client.get().uri("/session").exchange().expectStatus().isNotFound();
        client.get().uri("/export").exchange().expectStatus().isNotFound();
    }
}
