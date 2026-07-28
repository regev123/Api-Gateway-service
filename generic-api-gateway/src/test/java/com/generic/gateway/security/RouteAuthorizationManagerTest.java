package com.generic.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.properties.GatewayProperties;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.server.authorization.AuthorizationContext;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class RouteAuthorizationManagerTest {

    private GatewayProperties properties;
    private RouteAuthorizationManager authorizationManager;

    @BeforeEach
    void setUp() {
        properties = new GatewayProperties();
        authorizationManager =
                new RouteAuthorizationManager(properties, new GatewayAntPathMatcher());
    }

    @Test
    void permitsConfiguredPublicEndpointWithoutAuthentication() {
        properties.getSecurity().setPublicEndpoints(
                List.of(publicRule("/api/auth/login", HttpMethod.POST)));

        assertDecision(
                Mono.empty(),
                HttpMethod.POST,
                "/api/auth/login",
                true);
    }

    @Test
    void appliesFirstMatchingAuthorizationRule() {
        properties.getSecurity().setAuthorizationRules(List.of(
                authorizationRule("/api/admin/**", Set.of("ADMIN")),
                authorizationRule("/api/**", Set.of("USER"))));

        assertDecision(
                Mono.just(authentication("USER")),
                HttpMethod.GET,
                "/api/admin/users",
                false);
    }

    @Test
    void permitsAuthenticatedRequestWhenNoRoleRuleMatches() {
        assertDecision(
                Mono.just(authentication("USER")),
                HttpMethod.GET,
                "/api/profile",
                true);
    }

    @Test
    void rejectsUnauthenticatedRequestWhenEndpointIsNotPublic() {
        assertDecision(
                Mono.empty(),
                HttpMethod.GET,
                "/api/profile",
                false);
    }

    private void assertDecision(
            Mono<Authentication> authentication,
            HttpMethod method,
            String path,
            boolean expectedGranted) {
        AuthorizationContext context = new AuthorizationContext(MockServerWebExchange.from(
                MockServerHttpRequest.method(method, path).build()));

        StepVerifier.create(authorizationManager.check(authentication, context))
                .assertNext(decision -> assertThat(decision.isGranted()).isEqualTo(expectedGranted))
                .verifyComplete();
    }

    private static GatewayProperties.PublicEndpointRule publicRule(
            String path,
            HttpMethod method) {
        GatewayProperties.PublicEndpointRule rule = new GatewayProperties.PublicEndpointRule();
        rule.setPath(path);
        rule.setMethods(Set.of(method));
        return rule;
    }

    private static GatewayProperties.AuthorizationRule authorizationRule(
            String path,
            Set<String> roles) {
        GatewayProperties.AuthorizationRule rule = new GatewayProperties.AuthorizationRule();
        rule.setPath(path);
        rule.setMethods(Set.of(HttpMethod.GET));
        rule.setRoles(roles);
        return rule;
    }

    private static Authentication authentication(String authority) {
        TestingAuthenticationToken authentication =
                new TestingAuthenticationToken("user", "credentials", authority);
        authentication.setAuthenticated(true);
        return authentication;
    }
}
