package com.generic.gateway.ratelimit;

import com.generic.gateway.properties.GatewayProperties;
import reactor.core.publisher.Mono;

/**
 * Rejects every request because the rate-limit backend is unavailable.
 */
public class UnavailableRateLimitService implements RateLimitService {

    @Override
    public Mono<RateLimitDecision> allow(String key, GatewayProperties.Limit limit) {
        return Mono.error(RateLimitBackendFailures.unavailableException());
    }
}
