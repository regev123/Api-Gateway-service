package com.generic.gateway.security;

/**
 * Canonical JWT claim names for Auth Service access tokens and Gateway validation defaults.
 * <p>
 * Auth Service is the source of truth for token issuance. The Gateway and downstream services
 * should read these claim names (or configure equivalents that match Auth output).
 */
public final class JwtClaimNames {

    /** Subject — Auth uses the user UUID string. */
    public static final String SUBJECT = "sub";

    public static final String EMAIL = "email";

    /**
     * JSON string array of role names, for example {@code ["USER","AUTH_ADMIN"]}.
     * Role strings follow {@link RoleNames}; no automatic {@code ROLE_} prefix.
     */
    public static final String ROLES = "roles";

    private JwtClaimNames() {}
}
