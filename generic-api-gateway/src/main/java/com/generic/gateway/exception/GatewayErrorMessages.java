package com.generic.gateway.exception;

/**
 * Gateway-specific client-facing error messages.
 */
public final class GatewayErrorMessages {

    public static final String UPSTREAM_TEMPORARILY_UNAVAILABLE =
            "Upstream service is temporarily unavailable";
    public static final String UPSTREAM_TIMED_OUT = "Upstream service timed out";
    public static final String UPSTREAM_UNAVAILABLE = "Upstream service is unavailable";
    public static final String REQUEST_COULD_NOT_BE_COMPLETED = "Request could not be completed";

    private GatewayErrorMessages() {}
}
