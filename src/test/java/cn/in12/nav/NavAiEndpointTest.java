package cn.in12.nav;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

/**
 * 通过 WebTestClient 直接调用 NavAiEndpoint 的路由函数，校验状态码、错误体与成功响应。
 */
class NavAiEndpointTest {

    private static WebTestClient client(NavAiService service) {
        return WebTestClient.bindToRouterFunction(new NavAiEndpoint(service).endpoint()).build();
    }

    private static NavAiResult draft() {
        NavConfig.Group group = new NavConfig.Group();
        group.setId("abc123def456");
        group.setName("AI 工具");
        NavConfig.Item item = new NavConfig.Item();
        item.setId("111122223333");
        item.setName("ChatGPT");
        item.setUrl("https://chatgpt.com");
        group.setItems(List.of(item));
        return new NavAiResult(
            List.of(group),
            new NavAiResult.Stats(1, 1, 0, 0),
            List.of(),
            List.of("structured-output-prompt-guidance"),
            new NavAiResult.Usage(10, 20),
            "STOP");
    }

    @Test
    void getAiReturnsStatus() {
        NavAiService service = mock(NavAiService.class);
        when(service.status()).thenReturn(Mono.just(NavAiStatus.notReady("尚未配置默认语言模型，请前往 AI Foundation 设置")));

        client(service).get().uri("/ai")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.available").isEqualTo(false)
            .jsonPath("$.foundationEnabled").isEqualTo(true)
            .jsonPath("$.modelReady").isEqualTo(false)
            .jsonPath("$.reason").isEqualTo("尚未配置默认语言模型，请前往 AI Foundation 设置");
    }

    @Test
    void getAiReturnsCanChooseModelFlag() {
        NavAiService service = mock(NavAiService.class);
        when(service.status()).thenReturn(Mono.just(NavAiStatus.ok(true)));

        client(service).get().uri("/ai")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.available").isEqualTo(true)
            .jsonPath("$.canChooseModel").isEqualTo(true);

        NavAiService noPick = mock(NavAiService.class);
        when(noPick.status()).thenReturn(Mono.just(NavAiStatus.ok(false)));
        client(noPick).get().uri("/ai")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.available").isEqualTo(true)
            .jsonPath("$.canChooseModel").isEqualTo(false);
    }

    @Test
    void getAiModelsReturnsListAndDefaultModel() {
        NavAiService service = mock(NavAiService.class);
        when(service.models()).thenReturn(Mono.just(List.of(
            new NavAiModelOption("deepseek-chat", "DeepSeek Chat", "DeepSeek", true),
            new NavAiModelOption("qwen-plus", "Qwen Plus", "通义千问", false))));

        client(service).get().uri("/ai-models")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.models.length()").isEqualTo(2)
            .jsonPath("$.models[0].name").isEqualTo("deepseek-chat")
            .jsonPath("$.models[0].label").isEqualTo("DeepSeek Chat")
            .jsonPath("$.models[0].provider").isEqualTo("DeepSeek")
            .jsonPath("$.models[0].isDefault").isEqualTo(true)
            .jsonPath("$.models[1].name").isEqualTo("qwen-plus")
            .jsonPath("$.models[1].isDefault").isEqualTo(false)
            .jsonPath("$.defaultModel").isEqualTo("deepseek-chat");
    }

    @Test
    void getAiModelsReturnsEmptyListWhenUnavailable() {
        NavAiService service = mock(NavAiService.class);
        when(service.models()).thenReturn(Mono.just(List.of()));

        client(service).get().uri("/ai-models")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.models.length()").isEqualTo(0)
            .jsonPath("$.defaultModel").isEqualTo("");

        NavAiService failing = mock(NavAiService.class);
        when(failing.models()).thenReturn(Mono.error(new IllegalStateException("boom")));
        client(failing).get().uri("/ai-models")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.models.length()").isEqualTo(0);
    }

    @Test
    void getAiMapsUnexpectedFailureTo500() {
        NavAiService service = mock(NavAiService.class);
        when(service.status()).thenReturn(Mono.error(new IllegalStateException("boom")));

        client(service).get().uri("/ai")
            .exchange()
            .expectStatus().isEqualTo(500)
            .expectBody()
            .jsonPath("$.code").isEqualTo("ai-failed")
            .jsonPath("$.error").isNotEmpty();
    }

    @Test
    void postAiReturnsDraft() {
        NavAiService service = mock(NavAiService.class);
        when(service.generate(any())).thenReturn(Mono.just(draft()));

        client(service).post().uri("/ai")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(Map.of("prompt", "生成 AI 工具导航", "mode", "append", "groupCount", 3, "itemsPerGroup", 5))
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.groups[0].name").isEqualTo("AI 工具")
            .jsonPath("$.groups[0].items[0].url").isEqualTo("https://chatgpt.com")
            .jsonPath("$.stats.groups").isEqualTo(1)
            .jsonPath("$.stats.items").isEqualTo(1)
            .jsonPath("$.warnings[0]").isEqualTo("structured-output-prompt-guidance")
            .jsonPath("$.usage.inputTokens").isEqualTo(10)
            .jsonPath("$.finishReason").isEqualTo("STOP");
    }

    @Test
    void postAiMapsNavAiExceptionToStatusAndBody() {
        NavAiService service = mock(NavAiService.class);
        when(service.generate(any())).thenReturn(Mono.error(
            new NavAiException(422, "ai-invalid-output", "模型返回的数据不符合要求，请重试")));

        client(service).post().uri("/ai")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(Map.of("prompt", "生成 AI 工具导航"))
            .exchange()
            .expectStatus().isEqualTo(422)
            .expectBody()
            .jsonPath("$.code").isEqualTo("ai-invalid-output")
            .jsonPath("$.error").isEqualTo("模型返回的数据不符合要求，请重试");
    }

    @Test
    void postAiMapsCancelledTo499() {
        NavAiService service = mock(NavAiService.class);
        when(service.generate(any())).thenReturn(Mono.error(NavAiException.cancelled()));

        client(service).post().uri("/ai")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(Map.of("prompt", "生成 AI 工具导航"))
            .exchange()
            .expectStatus().isEqualTo(499)
            .expectBody()
            .jsonPath("$.code").isEqualTo("ai-cancelled");
    }

    @Test
    void postAiMapsUnexpectedErrorTo502() {
        NavAiService service = mock(NavAiService.class);
        when(service.generate(any())).thenReturn(Mono.error(new IllegalStateException("boom")));

        client(service).post().uri("/ai")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(Map.of("prompt", "生成 AI 工具导航"))
            .exchange()
            .expectStatus().isEqualTo(502)
            .expectBody()
            .jsonPath("$.code").isEqualTo("ai-failed");
    }

    @Test
    void postAiRejectsInvalidJsonBodyWith400() {
        NavAiService service = mock(NavAiService.class);

        client(service).post().uri("/ai")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue("not-json")
            .exchange()
            .expectStatus().isBadRequest()
            .expectBody()
            .jsonPath("$.code").isEqualTo("ai-bad-request");
    }

    private static NavAiThemeResult themeResult() {
        NavConfig.Theme theme = NavValidator.defaultTheme();
        theme.setPreset("custom");
        theme.setRadius("lg");
        return new NavAiThemeResult(
            theme,
            List.of(new NavAiThemeResult.Change("radius", "圆角", "标准圆角", "大圆角")),
            List.of("AI 返回了主题样式以外的字段，已忽略"),
            new NavAiThemeResult.Usage(123, 45),
            "STOP",
            "把圆角调成标准大圆角");
    }

    @Test
    void postAiThemeReturnsThemeAndChanges() {
        NavAiService service = mock(NavAiService.class);
        when(service.generateTheme(any())).thenReturn(Mono.just(themeResult()));

        client(service).post().uri("/ai-theme")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(Map.of(
                "prompt", "圆角大一点",
                "current", Map.of("preset", "mist", "radius", "md"),
                "history", List.of(Map.of("role", "user", "content", "之前的话"))))
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.theme.preset").isEqualTo("custom")
            .jsonPath("$.theme.radius").isEqualTo("lg")
            .jsonPath("$.theme.light.accent").isEqualTo("#3b5bfd")
            .jsonPath("$.changes[0].field").isEqualTo("radius")
            .jsonPath("$.changes[0].from").isEqualTo("标准圆角")
            .jsonPath("$.changes[0].to").isEqualTo("大圆角")
            .jsonPath("$.warnings[0]").isEqualTo("AI 返回了主题样式以外的字段，已忽略")
            .jsonPath("$.usage.inputTokens").isEqualTo(123)
            .jsonPath("$.usage.outputTokens").isEqualTo(45)
            .jsonPath("$.finishReason").isEqualTo("STOP")
            .jsonPath("$.summary").isEqualTo("把圆角调成标准大圆角");
    }

    @Test
    void postAiThemeMapsNavAiExceptionToStatusAndBody() {
        NavAiService service = mock(NavAiService.class);
        when(service.generateTheme(any())).thenReturn(Mono.error(
            new NavAiException(422, "ai-no-change", "AI 没有调整任何主题样式")));

        client(service).post().uri("/ai-theme")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(Map.of("prompt", "改一下"))
            .exchange()
            .expectStatus().isEqualTo(422)
            .expectBody()
            .jsonPath("$.code").isEqualTo("ai-no-change")
            .jsonPath("$.error").isEqualTo("AI 没有调整任何主题样式");
    }

    @Test
    void postAiThemeRejectsInvalidJsonAndMapsUnexpectedError() {
        NavAiService service = mock(NavAiService.class);
        client(service).post().uri("/ai-theme")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue("not-json")
            .exchange()
            .expectStatus().isBadRequest()
            .expectBody()
            .jsonPath("$.code").isEqualTo("ai-bad-request");

        NavAiService broken = mock(NavAiService.class);
        when(broken.generateTheme(any())).thenReturn(Mono.error(new IllegalStateException("boom")));
        client(broken).post().uri("/ai-theme")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(Map.of("prompt", "改一下"))
            .exchange()
            .expectStatus().isEqualTo(502)
            .expectBody()
            .jsonPath("$.code").isEqualTo("ai-failed");
    }

    @Test
    void endpointUsesConsoleApiGroupVersion() {
        NavAiEndpoint endpoint = new NavAiEndpoint(mock(NavAiService.class));
        org.junit.jupiter.api.Assertions.assertEquals(
            new run.halo.app.extension.GroupVersion(NavConsoleEndpoint.GROUP, NavConsoleEndpoint.VERSION),
            endpoint.groupVersion());
    }
}
