package com.generic.gateway.security;

/**
 * Where to read the configured token type for optional access-token validation.
 */
public enum TokenTypeLocation {

    /** Do not validate token type. */
    NONE,

    /** Read from a JWT payload claim (for example {@code token_type}). */
    CLAIM,

    /** Read from the JOSE header {@code typ} value. */
    HEADER
}
