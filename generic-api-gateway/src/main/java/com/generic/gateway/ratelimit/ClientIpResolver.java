package com.generic.gateway.ratelimit;

import com.generic.gateway.http.HttpHeaderNames;
import com.generic.gateway.properties.GatewayProperties;
import java.net.InetSocketAddress;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;

@Component
public class ClientIpResolver {

    private final List<String> trustedCidrs;

    public ClientIpResolver(GatewayProperties gatewayProperties) {
        this.trustedCidrs = gatewayProperties.getTrustedProxy().getTrustedCidrs();
    }

    public String resolve(ServerWebExchange exchange) {
        String remoteIp = resolveRemoteIp(exchange);

        String xForwardedFor = exchange.getRequest().getHeaders().getFirst(HttpHeaderNames.FORWARDED_FOR);
        if (!StringUtils.hasText(xForwardedFor) || !isTrustedProxy(remoteIp)) {
            return remoteIp;
        }
        return resolveTrustedForwardingChain(remoteIp, xForwardedFor);
    }

    public boolean isTrustedProxyRequest(ServerWebExchange exchange) {
        java.net.InetSocketAddress remoteAddress = exchange.getRequest().getRemoteAddress();
        if (remoteAddress == null || remoteAddress.getAddress() == null) {
            return false;
        }
        return isTrustedProxy(remoteAddress.getAddress().getHostAddress());
    }

    private boolean isTrustedProxy(String remoteIp) {
        return trustedCidrs.stream().anyMatch(cidr -> TrustedProxyCidrSupport.matches(remoteIp, cidr));
    }

    private String resolveTrustedForwardingChain(String remoteIp, String xForwardedFor) {
        String resolvedIp = remoteIp;
        String[] forwardedAddresses = xForwardedFor.split(",", -1);
        for (int index = forwardedAddresses.length - 1; index >= 0; index--) {
            if (!isTrustedProxy(resolvedIp)) {
                return resolvedIp;
            }
            String candidate = forwardedAddresses[index].trim();
            if (!TrustedProxyCidrSupport.isValidIpLiteral(candidate)) {
                return remoteIp;
            }
            resolvedIp = candidate;
        }
        return resolvedIp;
    }

    private static String resolveRemoteIp(ServerWebExchange exchange) {
        InetSocketAddress remoteAddress = exchange.getRequest().getRemoteAddress();
        return remoteAddress == null || remoteAddress.getAddress() == null
                ? "unknown"
                : remoteAddress.getAddress().getHostAddress();
    }
}
