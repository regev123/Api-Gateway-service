package com.generic.gateway.identity;

import com.generic.gateway.security.RoleNames;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;

/**
 * Gateway adapter for the shared {@link RoleNames} contract, including OAuth2 token validation
 * results for JWT decoding.
 * <p>
 * JSON contract (Auth Service access tokens):
 * <pre>{@code "roles": ["USER", "AUTH_ADMIN"]}</pre>
 * Scalar strings and non-array role claims are rejected.
 * <p>
 * Empty-role policy: {@code "roles": []} is valid and means an authenticated principal with no
 * authorities. Such a user may access authenticated-only routes but receives {@code 403} on
 * role-protected routes.
 * <p>
 * Duplicate policy: duplicate role strings are accepted; the first occurrence is kept and later
 * duplicates are dropped ({@link LinkedHashSet} order). Matching remains case-sensitive.
 */
public final class JwtRolesClaim {

    private static final String INVALID_ROLES_CLAIM = "Invalid roles claim";
    private static final String MISSING_ROLES_CLAIM = "Missing roles claim";

    private JwtRolesClaim() {}

    public static OAuth2TokenValidatorResult validate(Object roles) {
        if (roles == null) {
            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, MISSING_ROLES_CLAIM, null));
        }
        try {
            parseRoles(roles);
            return OAuth2TokenValidatorResult.success();
        } catch (IllegalArgumentException ex) {
            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, INVALID_ROLES_CLAIM, null));
        }
    }

    /**
     * Reads a previously validated roles claim into an immutable, deduplicated list.
     *
     * @throws IllegalArgumentException if the claim is malformed; the message never includes the
     *     malformed value
     */
    public static List<String> readRoles(Object roles) {
        return parseRoles(roles);
    }

    private static List<String> parseRoles(Object roles) {
        if (!(roles instanceof List<?> roleList)) {
            throw new IllegalArgumentException(INVALID_ROLES_CLAIM);
        }
        Set<String> uniqueRoles = new LinkedHashSet<>();
        for (Object role : roleList) {
            if (!(role instanceof String roleString) || !RoleNames.isValid(roleString)) {
                throw new IllegalArgumentException(INVALID_ROLES_CLAIM);
            }
            uniqueRoles.add(roleString);
        }
        return List.copyOf(uniqueRoles);
    }

    /**
     * Validates a configured route-rule role name using the same contract as JWT roles.
     */
    public static void requireConfiguredRoleName(String role, String property) {
        if (!RoleNames.isValid(role)) {
            throw new IllegalStateException(property + " contains an invalid role name");
        }
    }
}
