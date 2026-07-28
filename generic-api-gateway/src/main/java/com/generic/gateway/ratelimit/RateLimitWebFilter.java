package com.generic.gateway.ratelimit;

import com.generic.gateway.exception.ApiException;
import com.generic.gateway.exception.CommonErrorMessages;
import com.generic.gateway.exception.GatewayErrorCodes;
import com.generic.gateway.properties.GatewayProperties;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class RateLimitWebFilter implements WebFilter, Ordered {

    private final GatewayProperties gatewayProperties;
    private final RateLimitService rateLimitService;
    private final RateLimitPolicyResolver policyResolver;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (!gatewayProperties.getRateLimit().isEnabled()) {
            return chain.filter(exchange);
        }

        return exchange.getPrincipal()
                .cast(Authentication.class)
                .filter(Authentication::isAuthenticated)
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty())
                .flatMap(authentication -> enforce(exchange, chain, authentication.orElse(null)));
    }

    private Mono<Void> enforce(ServerWebExchange exchange, WebFilterChain chain, Authentication authentication) {
        RateLimitTarget target = policyResolver.resolve(exchange, authentication);

        return rateLimitService.allow(target.key(), target.limit())
                .flatMap(decision -> {
                    if (!decision.allowed()) {
                        exchange.getResponse().getHeaders().set("Retry-After", Long.toString(decision.retryAfterSeconds()));
                        return Mono.error(new ApiException(
                                HttpStatus.TOO_MANY_REQUESTS,
                                GatewayErrorCodes.RATE_LIMIT_EXCEEDED,
                                CommonErrorMessages.TOO_MANY_REQUESTS));
                    }
                    return chain.filter(exchange);
                });
    }

    @Override
    public int getOrder() {
        return 100;
    }
}
