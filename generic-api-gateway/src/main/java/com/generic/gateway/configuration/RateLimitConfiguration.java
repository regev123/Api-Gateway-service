package com.generic.gateway.configuration;

import com.generic.gateway.properties.GatewayProperties;
import com.generic.gateway.ratelimit.NoOpRateLimitService;
import com.generic.gateway.ratelimit.RateLimitService;
import com.generic.gateway.ratelimit.RedisRateLimitService;
import com.generic.gateway.ratelimit.UnavailableRateLimitService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;

@Slf4j
@Configuration(proxyBeanMethods = false)
public class RateLimitConfiguration {

    @Bean
    RateLimitService rateLimitService(
            GatewayProperties gatewayProperties,
            ObjectProvider<ReactiveStringRedisTemplate> redisTemplateProvider) {
        GatewayProperties.RateLimit rateLimit = gatewayProperties.getRateLimit();
        if (!rateLimit.isEnabled()) {
            log.info("Rate limiting is disabled; using NoOpRateLimitService");
            return new NoOpRateLimitService();
        }

        ReactiveStringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate == null) {
            if (rateLimit.isFailClosed()) {
                log.error(
                        "Rate limiting is enabled but Redis is not available; fail-closed mode is active - "
                                + "requests will be rejected with 503 until Redis is configured");
                return new UnavailableRateLimitService();
            }
            log.warn(
                    "Rate limiting is enabled but Redis is not available; fail-open mode is active - "
                            + "requests are currently not rate-limited");
            return new NoOpRateLimitService();
        }

        log.info("Redis-backed rate limiting is enabled");
        return new RedisRateLimitService(redisTemplate, rateLimit);
    }
}
