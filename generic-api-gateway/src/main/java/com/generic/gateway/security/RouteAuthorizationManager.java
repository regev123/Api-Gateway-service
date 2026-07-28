package com.generic.gateway.security;

import com.generic.gateway.properties.GatewayProperties;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.ReactiveAuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.server.authorization.AuthorizationContext;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class RouteAuthorizationManager implements ReactiveAuthorizationManager<AuthorizationContext> {

    private final GatewayProperties gatewayProperties;
    private final GatewayAntPathMatcher pathMatcher;

    @Override
    public Mono<AuthorizationDecision> check(Mono<Authentication> authenticationMono, AuthorizationContext context) {
        HttpMethod method = context.getExchange().getRequest().getMethod();
        String path = context.getExchange().getRequest().getPath().value();

        if (isPublic(path, method)) {
            return Mono.just(new AuthorizationDecision(true));
        }

        GatewayProperties.AuthorizationRule matchingRule = findMatchingAuthorizationRule(path, method);
        return authenticationMono
                .filter(Authentication::isAuthenticated)
                .map(authentication -> new AuthorizationDecision(isAuthorized(authentication, matchingRule)))
                .defaultIfEmpty(new AuthorizationDecision(false));
    }

    private boolean isPublic(String path, HttpMethod method) {
        return gatewayProperties.getSecurity().getPublicEndpoints().stream()
                .anyMatch(rule -> matches(rule.getPath(), rule.getMethods(), path, method));
    }

    private GatewayProperties.AuthorizationRule findMatchingAuthorizationRule(String path, HttpMethod method) {
        List<GatewayProperties.AuthorizationRule> rules = gatewayProperties.getSecurity().getAuthorizationRules();
        return rules.stream()
                .filter(rule -> matches(rule.getPath(), rule.getMethods(), path, method))
                .findFirst()
                .orElse(null);
    }

    private boolean isAuthorized(Authentication authentication, GatewayProperties.AuthorizationRule rule) {
        if (rule == null) {
            return true;
        }
        Set<String> authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(java.util.stream.Collectors.toSet());
        return rule.getRoles().stream().anyMatch(authorities::contains);
    }

    private boolean matches(String pattern, Set<HttpMethod> methods, String path, HttpMethod method) {
        return method != null && methods.contains(method) && pathMatcher.matches(pattern, path);
    }
}
