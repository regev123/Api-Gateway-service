package com.generic.gateway.properties;

import com.generic.gateway.identity.JwtRolesClaim;
import java.util.HashSet;
import java.util.Set;
import org.springframework.http.HttpMethod;
import org.springframework.util.StringUtils;
import org.springframework.util.AntPathMatcher;

/**
 * Validates route-oriented gateway configuration: public endpoints, authorization rules,
 * public/protected conflicts, no-store paths, and route-specific rate limits.
 */
final class RoutePropertiesValidator {

    private RoutePropertiesValidator() {}

    static void validate(GatewayProperties properties) {
        AntPathMatcher pathMatcher = new AntPathMatcher();
        Set<String> publicKeys = new HashSet<>();
        Set<String> authorizationKeys = new HashSet<>();

        validatePublicEndpoints(properties, pathMatcher, publicKeys);
        validateAuthorizationRules(properties, pathMatcher, authorizationKeys);
        validatePublicAuthorizationConflicts(publicKeys, authorizationKeys);
        validateNoStorePaths(properties, pathMatcher);
        validateRateLimitRoutes(properties, pathMatcher);
    }

    private static void validatePublicEndpoints(
            GatewayProperties properties,
            AntPathMatcher pathMatcher,
            Set<String> publicKeys) {
        for (GatewayProperties.PublicEndpointRule rule : properties.getSecurity().getPublicEndpoints()) {
            validateRulePath(pathMatcher, rule.getPath(), "gateway.security.public-endpoints");
            for (HttpMethod method : rule.getMethods()) {
                String key = ConfigurationValidationSupport.methodPathKey(method, rule.getPath());
                if (!publicKeys.add(key)) {
                    throw new IllegalStateException(
                            "Duplicate public endpoint rule for " + method + " " + rule.getPath());
                }
            }
        }
    }

    private static void validateAuthorizationRules(
            GatewayProperties properties,
            AntPathMatcher pathMatcher,
            Set<String> authorizationKeys) {
        for (GatewayProperties.AuthorizationRule rule : properties.getSecurity().getAuthorizationRules()) {
            validateRulePath(pathMatcher, rule.getPath(), "gateway.security.authorization-rules");
            for (String role : rule.getRoles()) {
                JwtRolesClaim.requireConfiguredRoleName(
                        role,
                        "gateway.security.authorization-rules roles for path " + rule.getPath());
            }
            for (HttpMethod method : rule.getMethods()) {
                String key = ConfigurationValidationSupport.methodPathKey(method, rule.getPath());
                if (!authorizationKeys.add(key)) {
                    throw new IllegalStateException(
                            "Duplicate authorization rule for " + method + " " + rule.getPath());
                }
            }
        }
    }

    private static void validatePublicAuthorizationConflicts(Set<String> publicKeys, Set<String> authorizationKeys) {
        for (String key : publicKeys) {
            if (authorizationKeys.contains(key)) {
                throw new IllegalStateException(
                        "gateway.security.public-endpoints and gateway.security.authorization-rules "
                                + "must not define the same method/path combination: "
                                + key);
            }
        }
    }

    private static void validateNoStorePaths(GatewayProperties properties, AntPathMatcher pathMatcher) {
        for (String path : properties.getSecurity().getNoStorePaths()) {
            validateRulePath(pathMatcher, path, "gateway.security.no-store-paths");
        }
    }

    private static void validateRateLimitRoutes(GatewayProperties properties, AntPathMatcher pathMatcher) {
        Set<String> routeKeys = new HashSet<>();
        for (GatewayProperties.RouteLimit routeLimit : properties.getRateLimit().getRoutes()) {
            validateRulePath(pathMatcher, routeLimit.getPath(), "gateway.rate-limit.routes");
            for (HttpMethod method : routeLimit.getMethods()) {
                String key = ConfigurationValidationSupport.methodPathKey(method, routeLimit.getPath());
                if (!routeKeys.add(key)) {
                    throw new IllegalStateException("Duplicate rate-limit route rule for " + key);
                }
            }
        }
    }

    private static void validateRulePath(AntPathMatcher pathMatcher, String path, String property) {
        if (!StringUtils.hasText(path) || !path.startsWith("/")) {
            throw new IllegalStateException(property + " path must start with '/'");
        }
        try {
            pathMatcher.match(path, path);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(property + " contains an invalid Ant-style path pattern");
        }
    }
}
