package com.generic.gateway.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.generic.gateway.exception.ApiException;
import com.generic.gateway.exception.GatewayErrorCodes;
import com.generic.gateway.properties.GatewayProperties;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

class RedisRateLimitServiceTest {

    private ReactiveStringRedisTemplate redisTemplate;
    private GatewayProperties.RateLimit rateLimit;
    private RedisRateLimitService service;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(ReactiveStringRedisTemplate.class);

        rateLimit = new GatewayProperties.RateLimit();
        rateLimit.setEnabled(true);
        service = new RedisRateLimitService(redisTemplate, rateLimit);
    }

    @Test
    void allowsRequestWhenBelowLimit() {
        GatewayProperties.Limit limit = new GatewayProperties.Limit(2, Duration.ofMinutes(1));
        when(redisTemplate.execute(
                        any(RedisScript.class),
                        any(List.class),
                        any(List.class)))
                .thenReturn(Flux.just(1L));

        StepVerifier.create(service.allow("authenticated:user-1", limit))
                .assertNext(decision -> {
                    assertThat(decision.allowed()).isTrue();
                    assertThat(decision.retryAfterSeconds()).isPositive();
                })
                .verifyComplete();
    }

    @Test
    void rejectsRequestWhenLimitExceeded() {
        GatewayProperties.Limit limit = new GatewayProperties.Limit(2, Duration.ofMinutes(1));
        when(redisTemplate.execute(
                        any(RedisScript.class),
                        any(List.class),
                        any(List.class)))
                .thenReturn(Flux.just(3L));

        StepVerifier.create(service.allow("authenticated:user-1", limit))
                .assertNext(decision -> assertThat(decision.allowed()).isFalse())
                .verifyComplete();
    }

    @Test
    void allowsRequestWhenRateLimitDisabled() {
        rateLimit.setEnabled(false);
        GatewayProperties.Limit limit = new GatewayProperties.Limit(1, Duration.ofMinutes(1));

        StepVerifier.create(service.allow("anonymous:1.2.3.4", limit))
                .assertNext(decision -> {
                    assertThat(decision.allowed()).isTrue();
                    assertThat(decision.retryAfterSeconds()).isZero();
                })
                .verifyComplete();
    }

    @Test
    void runtimeRedisFailureWithFailOpenAllowsRequest() {
        rateLimit.setFailClosed(false);
        GatewayProperties.Limit limit = new GatewayProperties.Limit(2, Duration.ofMinutes(1));
        when(redisTemplate.execute(
                        any(RedisScript.class),
                        any(List.class),
                        any(List.class)))
                .thenReturn(Flux.error(new RedisConnectionFailureException("Redis unavailable")));

        StepVerifier.create(service.allow("authenticated:user-1", limit))
                .assertNext(decision -> assertThat(decision.allowed()).isTrue())
                .verifyComplete();
    }

    @Test
    void runtimeRedisFailureWithFailClosedRejectsRequest() {
        rateLimit.setFailClosed(true);
        GatewayProperties.Limit limit = new GatewayProperties.Limit(2, Duration.ofMinutes(1));
        when(redisTemplate.execute(
                        any(RedisScript.class),
                        any(List.class),
                        any(List.class)))
                .thenReturn(Flux.error(new RedisConnectionFailureException("Redis unavailable")));

        StepVerifier.create(service.allow("authenticated:user-1", limit))
                .expectErrorSatisfies(error -> assertUnavailableError(error))
                .verify();
    }

    @Test
    void runtimeRedisCommandTimeoutWithFailClosedRejectsRequest() {
        rateLimit.setFailClosed(true);
        GatewayProperties.Limit limit = new GatewayProperties.Limit(2, Duration.ofMinutes(1));
        when(redisTemplate.execute(
                        any(RedisScript.class),
                        any(List.class),
                        any(List.class)))
                .thenReturn(Flux.error(new RuntimeException("Command timed out")));

        StepVerifier.create(service.allow("authenticated:user-1", limit))
                .expectErrorSatisfies(error -> assertUnavailableError(error))
                .verify();
    }

    private static void assertUnavailableError(Throwable error) {
        assertThat(error).isInstanceOf(ApiException.class);
        ApiException apiException = (ApiException) error;
        assertThat(apiException.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(apiException.getCode()).isEqualTo(GatewayErrorCodes.RATE_LIMIT_BACKEND_UNAVAILABLE);
        assertThat(apiException.getMessage()).isEqualTo(RateLimitBackendFailures.UNAVAILABLE_MESSAGE);
        assertThat(apiException.getMessage()).doesNotContainIgnoringCase("redis");
    }
}
