package com.generic.gateway.ratelimit;

import com.generic.gateway.exception.ApiException;
import com.generic.gateway.exception.GatewayErrorCodes;
import com.generic.gateway.properties.GatewayProperties;
import org.springframework.http.HttpStatus;
import reactor.core.publisher.Mono;

/**
 * Central policy for Redis-backed rate-limit backend failures.
 */
public final class RateLimitBackendFailures {

    public static final String UNAVAILABLE_MESSAGE = "Rate limit backend is unavailable";

    private RateLimitBackendFailures() {}

    public static ApiException unavailableException() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                GatewayErrorCodes.RATE_LIMIT_BACKEND_UNAVAILABLE,
                UNAVAILABLE_MESSAGE);
    }

    public static Mono<RateLimitDecision> applyFailurePolicy(GatewayProperties.RateLimit rateLimit) {
        return rateLimit.isFailClosed()
                ? Mono.error(unavailableException())
                : Mono.just(new RateLimitDecision(true, 0));
    }
}
