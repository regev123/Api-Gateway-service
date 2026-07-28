package com.generic.gateway.properties;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.AntPathMatcher;

class RoutePropertiesValidatorTest {

    @Test
    void rejectsDuplicatePublicEndpointRule() {
        GatewayProperties properties = validProperties();
        GatewayProperties.PublicEndpointRule first = new GatewayProperties.PublicEndpointRule();
        first.setPath("/api/v1/auth/login");
        first.setMethods(Set.of(HttpMethod.POST));
        GatewayProperties.PublicEndpointRule duplicate = new GatewayProperties.PublicEndpointRule();
        duplicate.setPath("/api/v1/auth/login");
        duplicate.setMethods(Set.of(HttpMethod.POST));
        properties.getSecurity().setPublicEndpoints(List.of(first, duplicate));

        assertThatThrownBy(() -> RoutePropertiesValidator.validate(properties))
                .hasMessageContaining("Duplicate public endpoint rule for POST /api/v1/auth/login");
    }

    @Test
    void rejectsInvalidAntStylePathPattern() {
        AntPathMatcher matcher = mock(AntPathMatcher.class);
        when(matcher.match(anyString(), anyString())).thenThrow(new IllegalArgumentException("bad pattern"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(
                        RoutePropertiesValidator.class,
                        "validateRulePath",
                        matcher,
                        "/api/example/**",
                        "gateway.security.public-endpoints"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("gateway.security.public-endpoints contains an invalid Ant-style path pattern");
    }

    @Test
    void rejectsInvalidNoStorePathPattern() {
        AntPathMatcher matcher = mock(AntPathMatcher.class);
        when(matcher.match(anyString(), anyString())).thenThrow(new IllegalArgumentException("bad pattern"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(
                        RoutePropertiesValidator.class,
                        "validateRulePath",
                        matcher,
                        "/api/v1/auth/**",
                        "gateway.security.no-store-paths"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("gateway.security.no-store-paths contains an invalid Ant-style path pattern");
    }

    @Test
    void rejectsPathThatDoesNotStartWithSlash() {
        GatewayProperties properties = validProperties();
        properties.getSecurity().setNoStorePaths(List.of("api/v1/auth/**"));

        assertThatThrownBy(() -> RoutePropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.no-store-paths path must start with '/'");
    }

    private static GatewayProperties validProperties() {
        GatewayProperties properties = new GatewayProperties();
        properties.getSecurity().getJwt().setSharedSecret("01234567890123456789012345678901");
        properties.getSecurity().getJwt().setIssuer("auth-service");
        properties.getRateLimit().getRoutes().add(routeLimit("/api/example/**", HttpMethod.GET));
        return properties;
    }

    private static GatewayProperties.RouteLimit routeLimit(String path, HttpMethod method) {
        GatewayProperties.RouteLimit routeLimit = new GatewayProperties.RouteLimit();
        routeLimit.setPath(path);
        routeLimit.setMethods(Set.of(method));
        routeLimit.setLimit(new GatewayProperties.Limit(10, Duration.ofMinutes(1)));
        return routeLimit;
    }
}
