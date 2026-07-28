package com.generic.gateway.ratelimit;

import com.generic.gateway.properties.GatewayProperties;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import reactor.core.publisher.Mono;

@RequiredArgsConstructor
public class RedisRateLimitService implements RateLimitService {

    private static final DefaultRedisScript<Long> INCREMENT_WITH_EXPIRY = new DefaultRedisScript<>(
            """
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return count
            """,
            Long.class);

    private final ReactiveStringRedisTemplate redisTemplate;
    private final GatewayProperties.RateLimit rateLimit;

    @Override
    public Mono<RateLimitDecision> allow(String key, GatewayProperties.Limit limit) {
        if (!rateLimit.isEnabled()) {
            return Mono.just(new RateLimitDecision(true, 0));
        }

        long windowSeconds = Math.max(1, limit.getWindow().toSeconds());
        long epochSecond = Instant.now().getEpochSecond();
        long bucket = epochSecond / windowSeconds;
        long retryAfterSeconds = Math.max(1, ((bucket + 1) * windowSeconds) - epochSecond);
        String redisKey = "gateway:ratelimit:" + bucket + ":" + key;

        return redisTemplate
                .execute(
                        INCREMENT_WITH_EXPIRY,
                        List.of(redisKey),
                        List.of(Long.toString(limit.getWindow().toMillis())))
                .single()
                .map(count -> new RateLimitDecision(
                        count <= limit.getRequests(),
                        retryAfterSeconds))
                .onErrorResume(ignored -> RateLimitBackendFailures.applyFailurePolicy(rateLimit));
    }
}
