package com.generic.gateway.ratelimit;

import com.generic.gateway.properties.GatewayProperties;
import reactor.core.publisher.Mono;

public interface RateLimitService {

    Mono<RateLimitDecision> allow(String key, GatewayProperties.Limit limit);
}
