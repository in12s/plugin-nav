package cn.in12.nav;

import static org.springframework.http.MediaType.APPLICATION_JSON;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.endpoint.CustomEndpoint;
import run.halo.app.extension.GroupVersion;

/**
 * Console 端自定义 API（/apis/console.api.cn.in12/v1alpha1/**），供后台管理页读写配置与导出静态 HTML。
 * 鉴权交给 Halo：超级管理员或拥有本插件角色模板权限的用户可访问。
 */
@Component
public class NavConsoleEndpoint implements CustomEndpoint {

    public static final String GROUP = "console.api." + NavConfig.GROUP;
    public static final String VERSION = "v1alpha1";
    private static final MediaType TEXT_HTML_UTF8 = new MediaType("text", "html", StandardCharsets.UTF_8);

    private final NavConfigService service;
    private final NavRender render;
    private final NavSiteContentService siteContent;

    public NavConsoleEndpoint(NavConfigService service, NavRender render, NavSiteContentService siteContent) {
        this.service = service;
        this.render = render;
        this.siteContent = siteContent;
    }

    @Override
    public GroupVersion groupVersion() {
        return new GroupVersion(GROUP, VERSION);
    }

    @Override
    public RouterFunction<ServerResponse> endpoint() {
        return RouterFunctions.route()
            .GET("/state", this::getState)
            .PUT("/state", this::saveState)
            .GET("/html", this::downloadHtml)
            .GET("/site-groups", this::siteGroups)
            .build();
    }

    private Mono<ServerResponse> getState(ServerRequest request) {
        return service.getConfig().flatMap(cfg -> ok(cfg.getSpec()));
    }

    private Mono<ServerResponse> saveState(ServerRequest request) {
        return request
            .bodyToMono(NavConfig.Spec.class)
            .onErrorMap(e -> !(e instanceof NavValidationException), e -> new NavValidationException("数据格式不正确"))
            .flatMap(service::save)
            .flatMap(saved -> {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("ok", true);
                body.put("state", saved.getSpec());
                return ok(body);
            })
            .onErrorResume(NavValidationException.class, e -> error(HttpStatus.BAD_REQUEST, messageOf(e)))
            .onErrorResume(NavConflictException.class, e -> {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("error", messageOf(e));
                body.put("state", e.getState());
                return ServerResponse.status(HttpStatus.CONFLICT).contentType(APPLICATION_JSON).bodyValue(body);
            })
            .onErrorResume(e -> error(HttpStatus.INTERNAL_SERVER_ERROR, "保存失败: " + messageOf(e)));
    }

    /** GET /site-groups：后台编辑站内导航条目用，返回各分组当前聚合出的全部条目（含被隐藏的）。 */
    private Mono<ServerResponse> siteGroups(ServerRequest request) {
        return service
            .getConfig()
            .flatMap(cfg -> siteContent.inspect(cfg.getSpec().getSettings().getSiteContent()))
            .map(groups -> {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("groups", groups);
                return body;
            })
            .flatMap(NavConsoleEndpoint::ok)
            .onErrorResume(e -> error(HttpStatus.INTERNAL_SERVER_ERROR, "读取站内条目失败: " + messageOf(e)));
    }

    private Mono<ServerResponse> downloadHtml(ServerRequest request) {
        String fallbackBase = NavPageRouter.defaultBase(request);
        return service
            .getConfig()
            .flatMap(cfg -> siteContent
                .load(cfg.getSpec().getSettings().getSiteContent(), fallbackBase)
                .map(groups -> render.renderPage(cfg.getSpec(), groups)))
            .flatMap(html -> ServerResponse.ok()
                .contentType(TEXT_HTML_UTF8)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"index.html\"")
                .header("X-HTML-Source", "generated")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .bodyValue(html));
    }

    private static String messageOf(Throwable e) {
        return e.getMessage() == null || e.getMessage().isBlank() ? e.getClass().getSimpleName() : e.getMessage();
    }

    private static Mono<ServerResponse> ok(Object body) {
        return ServerResponse.ok().contentType(APPLICATION_JSON).bodyValue(body);
    }

    private static Mono<ServerResponse> error(HttpStatus status, String message) {
        return ServerResponse.status(status).contentType(APPLICATION_JSON).bodyValue(Map.of("error", message));
    }
}
