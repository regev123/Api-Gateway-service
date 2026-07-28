package com.generic.gateway.security;

import com.generic.gateway.http.HttpHeaderNames;
import com.generic.gateway.ratelimit.ClientIpResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;

/**
 * Determines whether the client-facing request scheme is HTTPS.
 * <p>
 * Direct HTTPS connections are accepted. {@code X-Forwarded-Proto} is honored only when the
 * immediate remote address matches {@code gateway.trusted-proxy.trusted-cidrs}.
 */
@Component
@RequiredArgsConstructor
public class TrustedRequestSchemeResolver {

    private final ClientIpResolver clientIpResolver;

    public boolean isSecure(ServerWebExchange exchange) {
        String scheme = exchange.getRequest().getURI().getScheme();
        if (StringUtils.hasText(scheme) && "https".equalsIgnoreCase(scheme)) {
            return true;
        }
        return isTrustedForwardedHttps(exchange);
    }

    private boolean isTrustedForwardedHttps(ServerWebExchange exchange) {
        if (!clientIpResolver.isTrustedProxyRequest(exchange)) {
            return false;
        }
        String forwardedProto = exchange.getRequest().getHeaders().getFirst(HttpHeaderNames.FORWARDED_PROTO);
        if (!StringUtils.hasText(forwardedProto)) {
            return false;
        }
        String primaryProto = forwardedProto.split(",")[0].trim();
        return "https".equalsIgnoreCase(primaryProto);
    }
}
