package com.generic.gateway.validation;

import java.util.List;

/**
 * Browser CORS rule: {@code Access-Control-Allow-Credentials: true} cannot be combined with
 * a wildcard {@code *} origin.
 */
public final class CorsCredentialsPolicy {

    private CorsCredentialsPolicy() {}

    public static boolean allowsWildcardOriginWithCredentials(CorsOriginPolicy policy) {
        if (policy == null || !policy.isAllowCredentials()) {
            return false;
        }
        return containsWildcardOrigin(policy.getAllowedOrigins());
    }

    public static boolean containsWildcardOrigin(List<String> allowedOrigins) {
        if (allowedOrigins == null || allowedOrigins.isEmpty()) {
            return false;
        }
        return allowedOrigins.stream()
                .anyMatch(origin -> origin != null && "*".equals(origin.trim()));
    }
}
