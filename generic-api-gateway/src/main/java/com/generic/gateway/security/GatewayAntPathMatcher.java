package com.generic.gateway.security;

import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;

/**
 * Shared Ant-style path matching used by route authorization, rate limiting and response policies.
 */
@Component
public class GatewayAntPathMatcher {

    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public boolean matches(String pattern, String path) {
        return pathMatcher.match(pattern, path);
    }

    public boolean matchesAny(List<String> patterns, String path) {
        return patterns.stream().anyMatch(pattern -> pathMatcher.match(pattern, path));
    }
}
