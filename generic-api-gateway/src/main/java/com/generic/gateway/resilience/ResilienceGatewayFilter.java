package com.generic.gateway.resilience;

import static org.springframework.cloud.gateway.support.ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR;

import com.generic.gateway.properties.GatewayProperties;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.netty.handler.timeout.ReadTimeoutException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.NettyWriteResponseFilter;
import org.springframework.cloud.gateway.filter.factory.RetryGatewayFilterFactory;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class ResilienceGatewayFilter implements GlobalFilter, Ordered {

    private final GatewayProperties gatewayProperties;
    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final GatewayFilter retryFilter;

    public ResilienceGatewayFilter(
            GatewayProperties gatewayProperties,
            RetryGatewayFilterFactory retryFilterFactory) {
        this.gatewayProperties = gatewayProperties;
        this.circuitBreakerRegistry = CircuitBreakerRegistry.of(circuitBreakerConfig(gatewayProperties.getResilience()));
        this.retryFilter = retryFilterFactory.apply(retryConfig(gatewayProperties.getResilience()));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        Route route = exchange.getAttribute(GATEWAY_ROUTE_ATTR);
        if (route == null) {
            return chain.filter(exchange);
        }

        Mono<Void> pipeline = gatewayProperties.getResilience().isRetryEnabled()
                ? retryFilter.filter(
                        exchange,
                        retryExchange -> Mono.defer(() -> chain.filter(retryExchange)))
                : chain.filter(exchange);
        if (gatewayProperties.getResilience().isCircuitBreakerEnabled()) {
            CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker("route-" + route.getId());
            pipeline = applyCircuitBreaker(exchange, pipeline, circuitBreaker);
        }
        return pipeline;
    }

    private static Mono<Void> applyCircuitBreaker(
            ServerWebExchange exchange,
            Mono<Void> pipeline,
            CircuitBreaker circuitBreaker) {
        if (!circuitBreaker.tryAcquirePermission()) {
            return Mono.error(CallNotPermittedException.createCallNotPermittedException(circuitBreaker));
        }
        long startedAt = System.nanoTime();
        return pipeline
                .doOnError(error -> circuitBreaker.onError(
                        elapsedNanos(startedAt),
                        TimeUnit.NANOSECONDS,
                        error))
                .doOnSuccess(ignored -> recordResponse(
                        exchange,
                        circuitBreaker,
                        startedAt))
                .doOnCancel(circuitBreaker::releasePermission);
    }

    private static void recordResponse(
            ServerWebExchange exchange,
            CircuitBreaker circuitBreaker,
            long startedAt) {
        long elapsedNanos = elapsedNanos(startedAt);
        if (exchange.getResponse().getStatusCode() != null
                && exchange.getResponse().getStatusCode().is5xxServerError()) {
            circuitBreaker.onError(
                    elapsedNanos,
                    TimeUnit.NANOSECONDS,
                    new UpstreamServerErrorException(
                            exchange.getResponse().getStatusCode().value()));
            return;
        }
        circuitBreaker.onSuccess(elapsedNanos, TimeUnit.NANOSECONDS);
    }

    private static long elapsedNanos(long startedAt) {
        return System.nanoTime() - startedAt;
    }

    @SuppressWarnings("unchecked")
    private static RetryGatewayFilterFactory.RetryConfig retryConfig(
            GatewayProperties.Resilience resilience) {
        int retries = Math.max(0, resilience.getRetryAttempts() - 1);
        long maximumBackoffMultiplier = 1L << retries;
        return new RetryGatewayFilterFactory.RetryConfig()
                .setRetries(retries)
                .setMethods(HttpMethod.GET, HttpMethod.HEAD, HttpMethod.OPTIONS)
                .setSeries(new HttpStatus.Series[0])
                .setExceptions(
                        TimeoutException.class,
                        ReadTimeoutException.class,
                        ConnectException.class,
                        UnknownHostException.class)
                .setBackoff(
                        resilience.getRetryBackoff(),
                        resilience.getRetryBackoff().multipliedBy(maximumBackoffMultiplier),
                        2,
                        false);
    }

    private static CircuitBreakerConfig circuitBreakerConfig(GatewayProperties.Resilience resilience) {
        return CircuitBreakerConfig.custom()
                .slidingWindowSize(resilience.getCircuitBreakerSlidingWindowSize())
                .minimumNumberOfCalls(resilience.getCircuitBreakerMinimumNumberOfCalls())
                .failureRateThreshold(resilience.getCircuitBreakerFailureRateThreshold())
                .waitDurationInOpenState(resilience.getCircuitBreakerOpenStateWait())
                .recordException(ResilienceGatewayFilter::isRecordedFailure)
                .build();
    }

    private static boolean isRecordedFailure(Throwable error) {
        return error instanceof TimeoutException
                || error instanceof ReadTimeoutException
                || error instanceof ConnectException
                || error instanceof UnknownHostException
                || error instanceof UpstreamServerErrorException;
    }

    @Override
    public int getOrder() {
        return NettyWriteResponseFilter.WRITE_RESPONSE_FILTER_ORDER - 1;
    }

    private static final class UpstreamServerErrorException extends RuntimeException {

        private UpstreamServerErrorException(int status) {
            super("Upstream returned HTTP " + status, null, false, false);
        }
    }
}
