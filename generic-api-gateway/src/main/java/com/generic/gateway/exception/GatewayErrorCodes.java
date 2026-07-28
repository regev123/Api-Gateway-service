package com.generic.gateway.exception;

/**
 * Gateway-specific error codes. Standard HTTP/auth codes live in {@link CommonErrorCodes}.
 */
public final class GatewayErrorCodes {

    public static final String RATE_LIMIT_EXCEEDED = "RATE_LIMIT_EXCEEDED";
    public static final String RATE_LIMIT_BACKEND_UNAVAILABLE = "RATE_LIMIT_BACKEND_UNAVAILABLE";
    public static final String REQUEST_BODY_TOO_LARGE = "REQUEST_BODY_TOO_LARGE";
    public static final String CIRCUIT_BREAKER_OPEN = "CIRCUIT_BREAKER_OPEN";
    public static final String UPSTREAM_TIMEOUT = "UPSTREAM_TIMEOUT";
    public static final String UPSTREAM_UNAVAILABLE = "UPSTREAM_UNAVAILABLE";

    private GatewayErrorCodes() {}
}
