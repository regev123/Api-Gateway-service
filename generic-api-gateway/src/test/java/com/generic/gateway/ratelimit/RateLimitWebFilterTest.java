package com.generic.gateway.ratelimit;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.generic.gateway.properties.GatewayProperties;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class RateLimitWebFilterTest {

    private GatewayProperties properties;
    private RateLimitService rateLimitService;
    private RateLimitPolicyResolver policyResolver;
    private RateLimitWebFilter filter;

    @BeforeEach
    void setUp() {
        properties = new GatewayProperties();
        properties.getRateLimit().setEnabled(true);
        rateLimitService = mock(RateLimitService.class);
        policyResolver = mock(RateLimitPolicyResolver.class);
        filter = new RateLimitWebFilter(properties, rateLimitService, policyResolver);
    }

    @Test
    void authenticatedRequestIsEnforcedAndForwardedExactlyOnce() {
        TestingAuthenticationToken authentication =
                new TestingAuthenticationToken("user-1", "credentials", List.of());
        authentication.setAuthenticated(true);
        ServerWebExchange exchange = MockServerWebExchange.from(
                        MockServerHttpRequest.get("/api/example").build())
                .mutate()
                .principal(Mono.just(authentication))
                .build();
        GatewayProperties.Limit limit = new GatewayProperties.Limit(10, Duration.ofMinutes(1));
        when(policyResolver.resolve(exchange, authentication))
                .thenReturn(new RateLimitTarget("authenticated:user-1", limit));
        when(rateLimitService.allow("authenticated:user-1", limit))
                .thenReturn(Mono.just(new RateLimitDecision(true, 60)));
        AtomicInteger chainInvocations = new AtomicInteger();
        WebFilterChain chain = ignored -> Mono.fromRunnable(chainInvocations::incrementAndGet);

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        verify(policyResolver, times(1)).resolve(exchange, authentication);
        verify(rateLimitService, times(1)).allow("authenticated:user-1", limit);
        org.assertj.core.api.Assertions.assertThat(chainInvocations).hasValue(1);
    }

    @Test
    void anonymousRequestIsEnforcedAndForwardedExactlyOnce() {
        MockServerWebExchange exchange =
                MockServerWebExchange.from(MockServerHttpRequest.get("/api/example").build());
        GatewayProperties.Limit limit = new GatewayProperties.Limit(10, Duration.ofMinutes(1));
        when(policyResolver.resolve(exchange, null))
                .thenReturn(new RateLimitTarget("anonymous:127.0.0.1", limit));
        when(rateLimitService.allow("anonymous:127.0.0.1", limit))
                .thenReturn(Mono.just(new RateLimitDecision(true, 60)));
        AtomicInteger chainInvocations = new AtomicInteger();
        WebFilterChain chain = ignored -> Mono.fromRunnable(chainInvocations::incrementAndGet);

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        verify(policyResolver, times(1)).resolve(exchange, null);
        verify(rateLimitService, times(1)).allow("anonymous:127.0.0.1", limit);
        org.assertj.core.api.Assertions.assertThat(chainInvocations).hasValue(1);
    }

    @Test
    void disabledRateLimitingForwardsOnceWithoutResolvingPolicy() {
        properties.getRateLimit().setEnabled(false);
        MockServerWebExchange exchange =
                MockServerWebExchange.from(MockServerHttpRequest.get("/api/example").build());
        AtomicInteger chainInvocations = new AtomicInteger();
        WebFilterChain chain = ignored -> Mono.fromRunnable(chainInvocations::incrementAndGet);

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        verifyNoInteractions(rateLimitService, policyResolver);
        org.assertj.core.api.Assertions.assertThat(chainInvocations).hasValue(1);
    }
}
