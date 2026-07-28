package com.generic.gateway.identity;

import com.generic.gateway.security.RoleNames;
import java.util.List;
import java.util.Objects;

/**
 * Canonical trusted identity headers propagated by the API Gateway after JWT validation.
 * <p>
 * Downstream services must trust these headers only on the internal network path from the Gateway.
 * Client-supplied values must be stripped at the Gateway before forwarding.
 */
public final class TrustedIdentityHeaders {

    private static final String INVALID_ROLES_HEADER_VALUE =
            "Trusted identity roles must not contain null or invalid role values";

    public static final String USER_ID = "X-Authenticated-User-Id";
    public static final String USER_EMAIL = "X-Authenticated-User-Email";
    public static final String USER_ROLES = "X-Authenticated-User-Roles";

    public static final List<String> SANITIZED_HEADERS = List.of(USER_ID, USER_EMAIL, USER_ROLES);

    private TrustedIdentityHeaders() {}

    /**
     * Roles are propagated as a single comma-separated header value. Individual role names follow
     * the {@link RoleNames} ASCII contract.
     */
    public static String formatRolesHeader(List<String> roles) {
        Objects.requireNonNull(roles, "roles must not be null");
        for (String role : roles) {
            if (role == null || !RoleNames.isValid(role)) {
                throw new IllegalArgumentException(INVALID_ROLES_HEADER_VALUE);
            }
        }
        return String.join(",", roles);
    }
}
