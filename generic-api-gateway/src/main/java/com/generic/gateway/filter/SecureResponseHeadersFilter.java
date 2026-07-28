package com.generic.gateway.filter;

import com.generic.gateway.properties.GatewayProperties;
import com.generic.gateway.security.GatewayAntPathMatcher;
import com.generic.gateway.security.TrustedRequestSchemeResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Applies browser security headers on every gateway response through {@code beforeCommit}.
 * <p>
 * Global headers: {@code X-Content-Type-Options}, {@code X-Frame-Options}, {@code Referrer-Policy}.
 * <p>
 * Cache suppression ({@code Cache-Control: no-store}, {@code Pragma: no-cache}) is applied only to
 * configured sensitive paths ({@code gateway.security.no-store-paths}) and overrides any downstream
 * cache policy on those paths. Other routes preserve downstream {@code Cache-Control} when present.
 * <p>
 * HSTS is gateway-owned: any downstream {@code Strict-Transport-Security} value is removed and
 * re-applied only when {@code gateway.security.response-headers.hsts-enabled} is {@code true} and the
 * request is verified HTTPS. {@code X-Forwarded-Proto} is trusted only from
 * {@code gateway.trusted-proxy.trusted-cidrs}. The {@code preload} directive is never added automatically.
 * Content-Security-Policy is intentionally omitted because this gateway serves JSON APIs, not browser HTML documents.
 * <p>
 * Runs late in the gateway filter chain, explicitly before Spring Cloud Gateway downstream
 * routing, so response headers can be finalized through {@code beforeCommit} after downstream
 * processing while still applying to gateway-generated and downstream error responses.
 */
@Component
@RequiredArgsConstructor
public class SecureResponseHeadersFilter implements GlobalFilter, Ordered {

    private static final String X_CONTENT_TYPE_OPTIONS = "X-Content-Type-Options";
    private static final String X_FRAME_OPTIONS = "X-Frame-Options";
    private static final String REFERRER_POLICY = "Referrer-Policy";
    private static final String STRICT_TRANSPORT_SECURITY = "Strict-Transport-Security";

    private final GatewayProperties gatewayProperties;
    private final GatewayAntPathMatcher pathMatcher;
    private final TrustedRequestSchemeResolver schemeResolver;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        exchange.getResponse().beforeCommit(() -> {
            applyHeaders(exchange);
            return Mono.empty();
        });
        return chain.filter(exchange);
    }

    void applyHeaders(ServerWebExchange exchange) {
        HttpHeaders headers = exchange.getResponse().getHeaders();
        headers.set(X_CONTENT_TYPE_OPTIONS, "nosniff");
        headers.set(X_FRAME_OPTIONS, "DENY");
        headers.set(REFERRER_POLICY, "no-referrer");

        String path = exchange.getRequest().getPath().value();
        if (pathMatcher.matchesAny(gatewayProperties.getSecurity().getNoStorePaths(), path)) {
            headers.set(HttpHeaders.CACHE_CONTROL, "no-store");
            headers.set(HttpHeaders.PRAGMA, "no-cache");
        }

        GatewayProperties.ResponseHeaders responseHeaders = gatewayProperties.getSecurity().getResponseHeaders();
        headers.remove(STRICT_TRANSPORT_SECURITY);
        if (responseHeaders.isHstsEnabled() && schemeResolver.isSecure(exchange)) {
            headers.set(STRICT_TRANSPORT_SECURITY, buildHstsHeaderValue(responseHeaders));
        }
    }

    private static String buildHstsHeaderValue(GatewayProperties.ResponseHeaders responseHeaders) {
        StringBuilder value = new StringBuilder("max-age=").append(responseHeaders.getHstsMaxAge());
        if (responseHeaders.isHstsIncludeSubdomains()) {
            value.append("; includeSubDomains");
        }
        return value.toString();
    }

    @Override
    public int getOrder() {
        return GatewayFilterOrders.SECURE_RESPONSE_HEADERS;
    }
}
