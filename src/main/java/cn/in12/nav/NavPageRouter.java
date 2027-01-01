package cn.in12.nav;

import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

/**
 * 站点前台路由：/nav 公开导航页与内置 Logo。
 *
 * <p>管理后台已改为 Halo Console 原生插件页面（见 ui/ 模块），入口在 Console 左侧菜单「工具 → 网址导航」，
 * 所有读写都走 /apis/console.api.cn.in12/v1alpha1/** 并由 Halo RBAC 鉴权，因此本类不再提供独立管理页。</p>
 */
@Configuration(proxyBeanMethods = false)
public class NavPageRouter {

    private static final MediaType TEXT_HTML_UTF8 = new MediaType("text", "html", StandardCharsets.UTF_8);
    private static final MediaType TEXT_PLAIN_UTF8 = new MediaType("text", "plain", StandardCharsets.UTF_8);

    private final NavConfigService service;
    private final NavRender render;
    private final NavSiteContentService siteContent;

    public NavPageRouter(NavConfigService service, NavRender render, NavSiteContentService siteContent) {
        this.service = service;
        this.render = render;
        this.siteContent = siteContent;
    }

    @Bean
    RouterFunction<ServerResponse> navPageRoutes() {
        return RouterFunctions.route()
            .GET(NavRender.PUBLIC_PATH, this::publicPage)
            .GET(NavRender.PUBLIC_PATH + "/", this::publicPage)
            .GET(NavRender.LOGO_PATH, this::builtinLogo)
            .build();
    }

    /** 内置 Logo：供预览页默认值与页面图标引用，不依赖 Halo 根路径下的静态资源。 */
    private Mono<ServerResponse> builtinLogo(ServerRequest request) {
        return ServerResponse.ok()
            .contentType(MediaType.IMAGE_PNG)
            .header(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000, immutable")
            .bodyValue(NavRender.builtinLogoPng());
    }

    private Mono<ServerResponse> publicPage(ServerRequest request) {
        String fallbackBase = defaultBase(request);
        return service
            .getConfig()
            .flatMap(cfg -> siteContent
                .load(cfg.getSpec().getSettings().getSiteContent(), fallbackBase)
                .map(groups -> render.renderPage(cfg.getSpec(), groups)))
            .flatMap(html -> {
                // 每次渲染都带内容 ETag：浏览器缓存后用 If-None-Match 复验，未变化时返回 304（不重下整页），
                // 配置或站内内容变化时 ETag 随之变化，立即返回新页面。
                String etag = etagOf(html);
                String ifNoneMatch = request.headers().firstHeader(HttpHeaders.IF_NONE_MATCH);
                if (matches(ifNoneMatch, etag)) {
                    return ServerResponse.status(HttpStatus.NOT_MODIFIED)
                        .header(HttpHeaders.ETAG, etag)
                        .header(HttpHeaders.CACHE_CONTROL, "no-cache")
                        .build();
                }
                return ServerResponse.ok()
                    .contentType(TEXT_HTML_UTF8)
                    .header(HttpHeaders.ETAG, etag)
                    .header(HttpHeaders.CACHE_CONTROL, "no-cache")
                    .header("X-Content-Type-Options", "nosniff")
                    .header("Referrer-Policy", "no-referrer")
                    .bodyValue(html);
            })
            .onErrorResume(e -> ServerResponse.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(TEXT_PLAIN_UTF8)
                .bodyValue("页面渲染失败"));
    }

    /**
     * 站内内容链接的默认基址：由请求地址推导，只保留导航站主域名（nav.liix.cn → liix.cn）；
     * 反向代理下优先读取 X-Forwarded-Proto / X-Forwarded-Host。
     */
    static String defaultBase(ServerRequest request) {
        String scheme = request.headers().firstHeader("X-Forwarded-Proto");
        String host = request.headers().firstHeader("X-Forwarded-Host");
        if (host == null || host.isBlank()) {
            host = request.headers().firstHeader(HttpHeaders.HOST);
        }
        if (scheme != null && scheme.contains(",")) {
            scheme = scheme.split(",")[0];
        }
        if (host != null && host.contains(",")) {
            host = host.split(",")[0];
        }
        if (scheme == null || scheme.isBlank()) {
            // 没有反向代理头时使用请求自身协议（本地 http 调试、直连部署）；仍缺失时再回退 https
            scheme = request.uri().getScheme();
        }
        return NavValidator.defaultSiteBase(scheme, host);
    }

    /** 弱 ETag：页面内容摘要（SHA-256 前 16 字节的十六进制），避免对大字符串直接比对。 */
    static String etagOf(String html) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest((html == null ? "" : html).getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder(2 + 32);
            b.append("W/\"");
            for (int i = 0; i < 16; i++) {
                b.append(Character.forDigit((d[i] >> 4) & 0xf, 16));
                b.append(Character.forDigit(d[i] & 0xf, 16));
            }
            return b.append('"').toString();
        } catch (Exception e) {
            return null;
        }
    }

    /** 判断 If-None-Match 是否命中当前 ETag（支持弱比较与逗号分隔多值）。 */
    static boolean matches(String ifNoneMatch, String etag) {
        if (ifNoneMatch == null || etag == null) {
            return false;
        }
        String target = stripWeak(etag);
        for (String part : ifNoneMatch.split(",")) {
            String candidate = part.trim();
            if (candidate.equals("*") || stripWeak(candidate).equals(target)) {
                return true;
            }
        }
        return false;
    }

    private static String stripWeak(String v) {
        String s = v.trim();
        return s.startsWith("W/") ? s.substring(2) : s;
    }
}
