package com.generic.gateway.exception;

/**
 * Shared default client-facing messages for common HTTP failures.
 * Services may still use domain-specific messages where needed.
 */
public final class CommonErrorMessages {

    public static final String AUTHENTICATION_REQUIRED = "Authentication required";
    public static final String ACCESS_DENIED = "Access denied";
    public static final String INVALID_REQUEST = "Invalid request";
    public static final String UNAUTHORIZED = "Unauthorized";
    public static final String VALIDATION_FAILED = "Request validation failed";
    public static final String MALFORMED_BODY = "Malformed or unreadable request body";
    public static final String UNEXPECTED_ERROR = "Unexpected error";
    public static final String TOO_MANY_REQUESTS = "Too many requests";
    public static final String REQUEST_TOO_LARGE = "Request body exceeds the configured limit";

    private CommonErrorMessages() {}
}
