package com.generic.gateway.ratelimit;

import com.generic.gateway.security.JwtClaimNames;
import com.generic.gateway.properties.GatewayProperties;
import com.generic.gateway.security.GatewayAntPathMatcher;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;

/**
 * Chooses the rate-limit bucket (route / auth / authenticated / anonymous) and builds the Redis key.
 */
@Component
@RequiredArgsConstructor
public class RateLimitPolicyResolver {

    private static final String API_PATH_PREFIX = "/api";

    private final GatewayProperties gatewayProperties;
    private final ClientIpResolver clientIpResolver;
    private final GatewayAntPathMatcher pathMatcher;

    public RateLimitTarget resolve(ServerWebExchange exchange, Authentication authentication) {
        String path = exchange.getRequest().getPath().value();
        HttpMethod method = exchange.getRequest().getMethod();
        String identity = resolveIdentity(exchange, authentication);

        return findMatchingRoute(path, method)
                .map(route -> new RateLimitTarget(key("route:" + route.getPath(), identity), route.getLimit()))
                .orElseGet(() -> resolveDefaultTarget(path, method, authentication, identity));
    }

    private RateLimitTarget resolveDefaultTarget(
            String path, HttpMethod method, Authentication authentication, String identity) {
        GatewayProperties.RateLimit rateLimit = gatewayProperties.getRateLimit();
        if (isAuthEndpoint(path, method)) {
            return new RateLimitTarget(key("auth-endpoint", identity), rateLimit.getAuthEndpoints());
        }
        if (isAuthenticated(authentication)) {
            return new RateLimitTarget(key("authenticated", identity), rateLimit.getAuthenticatedUsers());
        }
        return new RateLimitTarget(key("anonymous", identity), rateLimit.getAnonymousClients());
    }

    private Optional<GatewayProperties.RouteLimit> findMatchingRoute(String path, HttpMethod method) {
        if (method == null) {
            return Optional.empty();
        }
        return gatewayProperties.getRateLimit().getRoutes().stream()
                .filter(rule -> rule.getMethods().contains(method) && pathMatcher.matches(rule.getPath(), path))
                .findFirst();
    }

    private boolean isAuthEndpoint(String path, HttpMethod method) {
        if (method == null || !path.startsWith(API_PATH_PREFIX)) {
            return false;
        }
        return gatewayProperties.getSecurity().getPublicEndpoints().stream()
                .anyMatch(rule -> rule.getMethods().contains(method) && pathMatcher.matches(rule.getPath(), path));
    }

    private boolean isAuthenticated(Authentication authentication) {
        return authentication != null && authentication.isAuthenticated();
    }

    private String resolveIdentity(ServerWebExchange exchange, Authentication authentication) {
        if (authentication instanceof JwtAuthenticationToken jwtAuthenticationToken) {
            String claimName = gatewayProperties.getSecurity().getClaims().getUserId();
            String userId = JwtClaimNames.SUBJECT.equals(claimName)
                    ? jwtAuthenticationToken.getToken().getSubject()
                    : jwtAuthenticationToken.getToken().getClaimAsString(claimName);
            if (StringUtils.hasText(userId)) {
                return userId;
            }
        }
        return clientIpResolver.resolve(exchange);
    }

    private static String key(String prefix, String identity) {
        return prefix + ":" + identity;
    }
}
