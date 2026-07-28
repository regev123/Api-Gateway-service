package com.generic.gateway.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.generic.gateway.filter.CorrelationIdWebFilter;
import com.generic.gateway.http.HttpHeaderNames;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * WebFlux adapter that writes the shared {@link ErrorResponse} contract.
 * <p>
 * Correlation IDs are not part of the shared JSON body; they are already present on the response
 * {@link HttpHeaderNames#CORRELATION_ID} header set by {@link CorrelationIdWebFilter}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GatewayErrorResponseWriter {

    private static final String MISSING_CORRELATION_ID = "n/a";

    private final ObjectMapper objectMapper;

    public Mono<Void> write(ServerWebExchange exchange, HttpStatus status, String code, String message) {
        return write(exchange, ResolvedError.of(status, code, message));
    }

    public Mono<Void> write(ServerWebExchange exchange, ResolvedError error) {
        ServerHttpResponse response = exchange.getResponse();
        if (response.isCommitted()) {
            return Mono.error(new IllegalStateException(
                    "Cannot write gateway error response; HTTP response is already committed"));
        }

        response.setStatusCode(error.status());
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        String path = exchange.getRequest().getURI().getPath();
        return Mono.fromCallable(() -> objectMapper.writeValueAsBytes(ErrorResponses.of(error, path)))
                .flatMap(bytes -> response.writeWith(Mono.just(response.bufferFactory().wrap(bytes))))
                .onErrorResume(writeFailure -> handleWriteFailure(exchange, response, error.status(), writeFailure));
    }

    private Mono<Void> handleWriteFailure(
            ServerWebExchange exchange,
            ServerHttpResponse response,
            HttpStatus status,
            Throwable writeFailure) {
        String path = exchange.getRequest().getURI().getPath();
        String correlationId = resolveCorrelationId(exchange);
        String correlationIdForLog =
                correlationId == null ? MISSING_CORRELATION_ID : correlationId;

        log.error(
                "Failed to write gateway error response: status={}, path={}, correlationId={}, type={}",
                status.value(),
                path,
                correlationIdForLog,
                writeFailure.getClass().getName(),
                writeFailure);

        if (response.isCommitted()) {
            return Mono.error(writeFailure);
        }

        return writeFallback(response, status)
                .onErrorResume(fallbackFailure -> {
                    log.error(
                            "Failed to write gateway error fallback response: status={}, path={}, correlationId={}, type={}",
                            status.value(),
                            path,
                            correlationIdForLog,
                            fallbackFailure.getClass().getName(),
                            fallbackFailure);
                    return Mono.error(fallbackFailure);
                });
    }

    private Mono<Void> writeFallback(ServerHttpResponse response, HttpStatus status) {
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] fallback = ("{\"status\":" + status.value() + "}").getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(fallback)));
    }

    /**
     * Resolves the trusted correlation ID set by {@link CorrelationIdWebFilter}.
     * Raw client request headers are never read here.
     */
    static String resolveCorrelationId(ServerWebExchange exchange) {
        Object fromAttribute = exchange.getAttribute(CorrelationIdWebFilter.CORRELATION_ID_ATTRIBUTE);
        if (fromAttribute instanceof String correlationId && StringUtils.hasText(correlationId)) {
            return correlationId;
        }
        String fromResponse = exchange.getResponse().getHeaders().getFirst(HttpHeaderNames.CORRELATION_ID);
        return StringUtils.hasText(fromResponse) ? fromResponse : null;
    }
}
