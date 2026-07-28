package com.generic.gateway.ratelimit;

public record RateLimitDecision(boolean allowed, long retryAfterSeconds) {}
