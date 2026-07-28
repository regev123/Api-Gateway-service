package com.generic.gateway.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.generic.gateway.properties.GatewayProperties;
import com.generic.gateway.security.GatewayAntPathMatcher;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;

class RateLimitPolicyResolverTest {

    private GatewayProperties gatewayProperties;
    private ClientIpResolver clientIpResolver;
    private RateLimitPolicyResolver resolver;

    @BeforeEach
    void setUp() {
        gatewayProperties = new GatewayProperties();
        gatewayProperties.getRateLimit().setAuthEndpoints(new GatewayProperties.Limit(20, Duration.ofMinutes(1)));
        gatewayProperties.getRateLimit().setAuthenticatedUsers(new GatewayProperties.Limit(120, Duration.ofMinutes(1)));
        gatewayProperties.getRateLimit().setAnonymousClients(new GatewayProperties.Limit(60, Duration.ofMinutes(1)));

        GatewayProperties.PublicEndpointRule login = new GatewayProperties.PublicEndpointRule();
        login.setPath("/api/v1/auth/login");
        login.setMethods(Set.of(HttpMethod.POST));
        gatewayProperties.getSecurity().setPublicEndpoints(List.of(login));

        clientIpResolver = mock(ClientIpResolver.class);
        resolver = new RateLimitPolicyResolver(
                gatewayProperties,
                clientIpResolver,
                new GatewayAntPathMatcher());
    }

    @Test
    void prefersExplicitRouteRule() {
        GatewayProperties.RouteLimit route = new GatewayProperties.RouteLimit();
        route.setPath("/api/example/**");
        route.setMethods(Set.of(HttpMethod.GET));
        route.setLimit(new GatewayProperties.Limit(5, Duration.ofSeconds(30)));
        gatewayProperties.getRateLimit().setRoutes(List.of(route));

        when(clientIpResolver.resolve(org.mockito.ArgumentMatchers.any())).thenReturn("1.2.3.4");

        RateLimitTarget target = resolver.resolve(exchange(HttpMethod.GET, "/api/example/resource"), null);

        assertThat(target.key()).isEqualTo("route:/api/example/**:1.2.3.4");
        assertThat(target.limit().getRequests()).isEqualTo(5);
    }

    @Test
    void usesAuthEndpointBucketForPublicApiLogin() {
        when(clientIpResolver.resolve(org.mockito.ArgumentMatchers.any())).thenReturn("10.0.0.1");

        RateLimitTarget target = resolver.resolve(exchange(HttpMethod.POST, "/api/v1/auth/login"), null);

        assertThat(target.key()).isEqualTo("auth-endpoint:10.0.0.1");
        assertThat(target.limit().getRequests()).isEqualTo(20);
    }

    @Test
    void usesAuthenticatedBucketForJwtSubject() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("user-42")
                .claim("email", "user@example.com")
                .build();
        JwtAuthenticationToken authentication = new JwtAuthenticationToken(jwt, List.of());

        RateLimitTarget target = resolver.resolve(exchange(HttpMethod.GET, "/api/example/resource"), authentication);

        assertThat(target.key()).isEqualTo("authenticated:user-42");
        assertThat(target.limit().getRequests()).isEqualTo(120);
    }

    @Test
    void fallsBackToClientIpWhenConfiguredJwtIdentityClaimIsMissing() {
        gatewayProperties.getSecurity().getClaims().setUserId("user_id");
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("subject")
                .build();
        JwtAuthenticationToken authentication = new JwtAuthenticationToken(jwt, List.of());
        MockServerWebExchange exchange = exchange(HttpMethod.GET, "/api/example/resource");
        when(clientIpResolver.resolve(exchange)).thenReturn("9.9.9.9");

        RateLimitTarget target = resolver.resolve(exchange, authentication);

        assertThat(target.key()).isEqualTo("authenticated:9.9.9.9");
    }

    @Test
    void usesAnonymousBucketWhenUnauthenticated() {
        when(clientIpResolver.resolve(org.mockito.ArgumentMatchers.any())).thenReturn("9.9.9.9");

        RateLimitTarget target = resolver.resolve(exchange(HttpMethod.GET, "/api/example/resource"), null);

        assertThat(target.key()).isEqualTo("anonymous:9.9.9.9");
        assertThat(target.limit().getRequests()).isEqualTo(60);
    }

    @Test
    void skipsRouteMatchingWhenHttpMethodMissing() {
        when(clientIpResolver.resolve(org.mockito.ArgumentMatchers.any())).thenReturn("9.9.9.9");
        ServerWebExchange exchange = exchangeWithNullMethod("/api/example/resource");

        RateLimitTarget target = resolver.resolve(exchange, null);

        assertThat(target.key()).isEqualTo("anonymous:9.9.9.9");
    }

    @Test
    void ignoresAuthEndpointWhenMethodMissing() {
        when(clientIpResolver.resolve(org.mockito.ArgumentMatchers.any())).thenReturn("9.9.9.9");
        ServerWebExchange exchange = exchangeWithNullMethod("/api/v1/auth/login");

        RateLimitTarget target = resolver.resolve(exchange, null);

        assertThat(target.key()).isEqualTo("anonymous:9.9.9.9");
    }

    private static ServerWebExchange exchangeWithNullMethod(String path) {
        ServerHttpRequest request = mock(ServerHttpRequest.class);
        when(request.getPath()).thenReturn(org.springframework.http.server.RequestPath.parse(path, null));
        when(request.getMethod()).thenReturn(null);
        ServerWebExchange exchange = mock(ServerWebExchange.class);
        when(exchange.getRequest()).thenReturn(request);
        return exchange;
    }

    private static MockServerWebExchange exchange(HttpMethod method, String path) {
        return MockServerWebExchange.from(MockServerHttpRequest.method(method, path).build());
    }
}
