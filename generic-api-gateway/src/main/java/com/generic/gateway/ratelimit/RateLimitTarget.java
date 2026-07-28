package com.generic.gateway.ratelimit;

import com.generic.gateway.properties.GatewayProperties;

/**
 * Resolved rate-limit key and quota for a single request.
 */
public record RateLimitTarget(String key, GatewayProperties.Limit limit) {}
