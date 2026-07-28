package com.generic.gateway.filter;

import com.generic.gateway.identity.AuthenticatedIdentity;
import com.generic.gateway.identity.JwtIdentityExtractor;
import com.generic.gateway.identity.TrustedIdentityHeaders;
import com.generic.gateway.properties.GatewayProperties;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Rebuilds downstream request headers from an authenticated JWT after the gateway trust boundary.
 * <p>
 * All client-provided identity headers and configured {@code gateway.identity.internal-headers}
 * are removed, and raw {@code Authorization} is always stripped. Trusted identity headers are
 * rebuilt only from an authenticated {@link JwtAuthenticationToken}; {@code Authorization} is
 * forwarded only when {@code gateway.identity.forward-authorization-header} is enabled.
 * Anonymous or non-JWT requests propagate no identity or {@code Authorization} headers.
 * <p>
 * Runs after Spring Security JWT authentication and before downstream routing.
 */
@Component
@RequiredArgsConstructor
public class TrustedIdentityPropagationFilter implements GlobalFilter, Ordered {

    private final GatewayProperties gatewayProperties;
    private final JwtIdentityExtractor jwtIdentityExtractor;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.getPrincipal()
                .ofType(JwtAuthenticationToken.class)
                .map(token -> new AuthenticatedRequestContext(
                        jwtIdentityExtractor.extract(token.getToken()),
                        token.getToken().getTokenValue()))
                .map(context -> mutateExchange(exchange, Optional.of(context)))
                .switchIfEmpty(Mono.fromSupplier(() -> mutateExchange(exchange, Optional.empty())))
                .flatMap(chain::filter);
    }

    ServerWebExchange mutateExchange(ServerWebExchange exchange, Optional<AuthenticatedRequestContext> context) {
        HttpHeaders propagationHeaders = HttpHeaders.readOnlyHttpHeaders(
                buildPropagationHeaders(exchange, context));
        ServerHttpRequest request = new ServerHttpRequestDecorator(exchange.getRequest()) {
            @Override
            public HttpHeaders getHeaders() {
                return propagationHeaders;
            }
        };
        return exchange.mutate().request(request).build();
    }

    private HttpHeaders buildPropagationHeaders(
            ServerWebExchange exchange,
            Optional<AuthenticatedRequestContext> context) {
        HttpHeaders headers = new HttpHeaders();
        headers.putAll(exchange.getRequest().getHeaders());
        sanitizeHeaders(headers);
        context.ifPresent(authenticatedContext -> {
            applyTrustedHeaders(headers, authenticatedContext.identity());
            if (gatewayProperties.getIdentity().isForwardAuthorizationHeader()) {
                headers.setBearerAuth(authenticatedContext.tokenValue());
            }
        });
        return headers;
    }

    private void sanitizeHeaders(HttpHeaders headers) {
        TrustedIdentityHeaders.SANITIZED_HEADERS.forEach(headers::remove);
        gatewayProperties.getIdentity().getInternalHeaders().forEach(headers::remove);
        headers.remove(HttpHeaders.AUTHORIZATION);
    }

    private void applyTrustedHeaders(HttpHeaders headers, AuthenticatedIdentity identity) {
        headers.set(TrustedIdentityHeaders.USER_ID, identity.userId());
        if (StringUtils.hasText(identity.email())) {
            headers.set(TrustedIdentityHeaders.USER_EMAIL, identity.email());
        }
        if (!identity.roles().isEmpty()) {
            headers.set(TrustedIdentityHeaders.USER_ROLES, TrustedIdentityHeaders.formatRolesHeader(identity.roles()));
        }
    }

    @Override
    public int getOrder() {
        return GatewayFilterOrders.TRUSTED_IDENTITY_PROPAGATION;
    }

    private record AuthenticatedRequestContext(AuthenticatedIdentity identity, String tokenValue) {

        private AuthenticatedRequestContext {
            Objects.requireNonNull(identity, "identity must not be null");
            Objects.requireNonNull(tokenValue, "tokenValue must not be null");
        }
    }
}
