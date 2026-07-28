package com.generic.gateway.filter;

import com.generic.gateway.exception.CommonErrorMessages;
import com.generic.gateway.exception.GatewayErrorCodes;
import com.generic.gateway.exception.GatewayErrorResponseWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Rewrites empty 413 responses produced by Spring Cloud Gateway's {@code RequestSize}
 * default filter into the gateway JSON error contract.
 * <p>
 * Verified against {@code spring-cloud-gateway-server:4.1.5} (Spring Cloud 2023.0.3):
 * {@link org.springframework.cloud.gateway.filter.factory.RequestSizeGatewayFilterFactory}
 * sets status {@code 413 Payload Too Large}, adds response header {@code errorMessage},
 * completes via {@code setComplete()}, and does not write a response body.
 * <p>
 * Downstream {@code 413} policy: rewrite only responses that match the native
 * {@code RequestSize} marker ({@code 413} + {@code errorMessage} header before commit).
 * This is a reserved internal marker, not cryptographic proof of origin; downstream
 * services could spoof it. The {@code errorMessage} header is always stripped from
 * externally visible responses. Downstream {@code 413} responses without that header are
 * passed through unchanged.
 * <p>
 * {@link Ordered#HIGHEST_PRECEDENCE} is required so this decorator wraps the exchange
 * response before route/default filters such as {@code RequestSize} run.
 */
@Component
@RequiredArgsConstructor
public class PayloadTooLargeResponseGlobalFilter implements GlobalFilter, Ordered {

    /**
     * Reserved response header added by Spring Cloud Gateway 4.1.5 {@code RequestSize}.
     */
    public static final String REQUEST_SIZE_ERROR_HEADER = "errorMessage";

    static final String REWRITE_IN_PROGRESS_ATTRIBUTE =
            PayloadTooLargeResponseGlobalFilter.class.getName() + ".rewriteInProgress";

    private final GatewayErrorResponseWriter errorResponseWriter;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpResponse originalResponse = exchange.getResponse();
        originalResponse.beforeCommit(() -> {
            originalResponse.getHeaders().remove(REQUEST_SIZE_ERROR_HEADER);
            return Mono.empty();
        });

        ServerHttpResponseDecorator response = new ServerHttpResponseDecorator(originalResponse) {
            @Override
            public Mono<Void> setComplete() {
                if (shouldRewritePayloadTooLarge(exchange, getDelegate())) {
                    prepareResponseForJsonError(getDelegate());
                    exchange.getAttributes().put(REWRITE_IN_PROGRESS_ATTRIBUTE, Boolean.TRUE);
                    return errorResponseWriter.write(
                            exchange,
                            HttpStatus.PAYLOAD_TOO_LARGE,
                            GatewayErrorCodes.REQUEST_BODY_TOO_LARGE,
                            CommonErrorMessages.REQUEST_TOO_LARGE);
                }
                return super.setComplete();
            }
        };
        return chain.filter(exchange.mutate().response(response).build());
    }

    static boolean shouldRewritePayloadTooLarge(ServerWebExchange exchange, ServerHttpResponse response) {
        if (Boolean.TRUE.equals(exchange.getAttribute(REWRITE_IN_PROGRESS_ATTRIBUTE))) {
            return false;
        }
        return HttpStatus.PAYLOAD_TOO_LARGE.equals(response.getStatusCode())
                && response.getHeaders().containsKey(REQUEST_SIZE_ERROR_HEADER)
                && !response.isCommitted();
    }

    private static void prepareResponseForJsonError(ServerHttpResponse response) {
        HttpHeaders headers = response.getHeaders();
        headers.remove(REQUEST_SIZE_ERROR_HEADER);
        headers.remove(HttpHeaders.CONTENT_LENGTH);
        headers.remove(HttpHeaders.TRANSFER_ENCODING);
    }

    @Override
    public int getOrder() {
        return GatewayFilterOrders.PAYLOAD_TOO_LARGE_RESPONSE;
    }
}
