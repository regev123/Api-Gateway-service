package com.generic.gateway.ratelimit;

import com.generic.gateway.properties.GatewayProperties;
import reactor.core.publisher.Mono;

public class NoOpRateLimitService implements RateLimitService {

    @Override
    public Mono<RateLimitDecision> allow(String key, GatewayProperties.Limit limit) {
        return Mono.just(new RateLimitDecision(true, 0));
    }
}
