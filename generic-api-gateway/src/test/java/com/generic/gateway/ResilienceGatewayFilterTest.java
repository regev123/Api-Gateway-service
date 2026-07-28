package com.generic.gateway;

import static org.springframework.cloud.gateway.support.ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR;

import com.generic.gateway.properties.GatewayProperties;
import com.generic.gateway.resilience.ResilienceGatewayFilter;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.net.URI;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.factory.RetryGatewayFilterFactory;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class ResilienceGatewayFilterTest {

    @Test
    void bypassesFilterWhenRouteAttributeMissing() {
        GatewayProperties properties = baseProperties();
        ResilienceGatewayFilter filter =
                new ResilienceGatewayFilter(properties, new RetryGatewayFilterFactory());
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/test").build());

        StepVerifier.create(filter.filter(exchange, serverWebExchange -> Mono.empty()))
                .verifyComplete();
    }

    @Test
    void retriesSafeMethodsOnly() {
        GatewayProperties properties = baseProperties();
        ResilienceGatewayFilter filter =
                new ResilienceGatewayFilter(properties, new RetryGatewayFilterFactory());
        AtomicInteger attempts = new AtomicInteger();

        GatewayFilterChain chain = exchange -> Mono.defer(() -> {
            if (attempts.incrementAndGet() == 1) {
                return Mono.error(new TimeoutException("timeout"));
            }
            return Mono.empty();
        });

        MockServerWebExchange exchange = exchange(HttpMethod.GET);

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        org.assertj.core.api.Assertions.assertThat(attempts.get()).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
    void doesNotRetryNonReadOnlyMethods(String methodName) {
        GatewayProperties properties = baseProperties();
        ResilienceGatewayFilter filter =
                new ResilienceGatewayFilter(properties, new RetryGatewayFilterFactory());
        AtomicInteger attempts = new AtomicInteger();

        GatewayFilterChain chain = exchange -> Mono.defer(() -> {
            attempts.incrementAndGet();
            return Mono.error(new TimeoutException("timeout"));
        });

        MockServerWebExchange exchange = exchange(HttpMethod.valueOf(methodName));

        StepVerifier.create(filter.filter(exchange, chain))
                .expectError(TimeoutException.class)
                .verify();

        org.assertj.core.api.Assertions.assertThat(attempts.get()).isEqualTo(1);
    }

    @Test
    void opensCircuitBreakerAfterRepeatedFailures() {
        GatewayProperties properties = baseProperties();
        properties.getResilience().setRetryEnabled(false);
        properties.getResilience().setCircuitBreakerEnabled(true);
        properties.getResilience().setCircuitBreakerMinimumNumberOfCalls(2);
        properties.getResilience().setCircuitBreakerSlidingWindowSize(2);
        ResilienceGatewayFilter filter =
                new ResilienceGatewayFilter(properties, new RetryGatewayFilterFactory());

        GatewayFilterChain chain = exchange -> Mono.error(new TimeoutException("timeout"));
        MockServerWebExchange exchange = exchange(HttpMethod.GET);

        StepVerifier.create(filter.filter(exchange, chain)).expectError(TimeoutException.class).verify();
        StepVerifier.create(filter.filter(exchange, chain)).expectError(TimeoutException.class).verify();
        StepVerifier.create(filter.filter(exchange, chain)).expectError(CallNotPermittedException.class).verify();
    }

    @Test
    void opensCircuitBreakerAfterRepeatedUpstreamServerErrors() {
        GatewayProperties properties = baseProperties();
        properties.getResilience().setRetryEnabled(false);
        properties.getResilience().setCircuitBreakerEnabled(true);
        properties.getResilience().setCircuitBreakerMinimumNumberOfCalls(2);
        properties.getResilience().setCircuitBreakerSlidingWindowSize(2);
        ResilienceGatewayFilter filter =
                new ResilienceGatewayFilter(properties, new RetryGatewayFilterFactory());
        GatewayFilterChain chain = exchange -> {
            exchange.getResponse().setStatusCode(HttpStatus.BAD_GATEWAY);
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange(HttpMethod.GET), chain)).verifyComplete();
        StepVerifier.create(filter.filter(exchange(HttpMethod.GET), chain)).verifyComplete();
        StepVerifier.create(filter.filter(exchange(HttpMethod.GET), chain))
                .expectError(CallNotPermittedException.class)
                .verify();
    }

    private GatewayProperties baseProperties() {
        GatewayProperties properties = new GatewayProperties();
        properties.getSecurity().getJwt().setSharedSecret("01234567890123456789012345678901");
        properties.getResilience().setRetryAttempts(2);
        properties.getResilience().setCircuitBreakerEnabled(false);
        properties.getResilience().setCircuitBreakerOpenStateWait(java.time.Duration.ofSeconds(1));
        return properties;
    }

    private MockServerWebExchange exchange(HttpMethod method) {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.method(method, URI.create("/api/example/test")).build());
        exchange.getAttributes().put(GATEWAY_ROUTE_ATTR, Route.async()
                .id("test-route")
                .uri("http://localhost:8080")
                .predicate(serverWebExchange -> true)
                .metadata(Map.of())
                .build());
        return exchange;
    }
}
