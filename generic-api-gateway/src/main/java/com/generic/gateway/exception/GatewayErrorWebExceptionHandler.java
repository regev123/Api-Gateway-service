package com.generic.gateway.exception;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Thin reactive error entry point: check committed response, map once, log safely, write.
 * Mapping and serialization live in {@link GatewayExceptionMapper} and {@link GatewayErrorResponseWriter}.
 * <p>
 * {@link Ordered#HIGHEST_PRECEDENCE} is required so this handler runs before Spring Boot's default
 * {@code DefaultErrorWebExceptionHandler} and writes the gateway's shared error contract.
 * <p>
 * Logging policy:
 * <ul>
 *   <li>All {@code 4xx} client errors, including {@code 401} and {@code 403}, are logged at {@code DEBUG}
 *       to avoid log flooding during brute-force or high-volume client failures. No separate security-audit
 *       logger exists in this gateway; rely on external access logs or SIEM for auth auditing if required.</li>
 *   <li>Expected dependency/infrastructure {@code 502}, {@code 503}, and {@code 504} failures, including routed
 *       upstream-service errors and infrastructure dependencies such as the rate-limit Redis backend, are logged
 *       at {@code WARN}.</li>
 *   <li>Other {@code 5xx} server errors are logged at {@code ERROR} with the original exception stack trace.</li>
 *   <li>Any unusual mapped status outside {@code 4xx}/{@code 5xx} is logged at {@code WARN}.</li>
 * </ul>
 * Structured fields only; raw exception messages are never logged for expected client or dependency errors.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class GatewayErrorWebExceptionHandler implements ErrorWebExceptionHandler {

    private static final String MISSING_CORRELATION_ID = "n/a";
    private static final String ERROR_LOG_TEMPLATE =
            "Gateway {} error: method={}, path={}, status={}, code={}, correlationId={}, type={}";

    private final GatewayExceptionMapper exceptionMapper;
    private final GatewayErrorResponseWriter errorResponseWriter;

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(ex);
        }

        ResolvedError resolvedError = exceptionMapper.map(ex);
        logResolvedError(exchange, ex, resolvedError);
        return errorResponseWriter.write(exchange, resolvedError);
    }

    private void logResolvedError(ServerWebExchange exchange, Throwable ex, ResolvedError resolvedError) {
        HttpStatus status = resolvedError.status();
        String path = exchange.getRequest().getPath().value();
        String method = exchange.getRequest().getMethod().name();
        String code = resolvedError.code();
        String correlationId = GatewayErrorResponseWriter.resolveCorrelationId(exchange);
        String correlationIdField =
                correlationId == null ? MISSING_CORRELATION_ID : correlationId;
        String exceptionType = ex.getClass().getName();

        if (status.is4xxClientError()) {
            log.debug(
                    ERROR_LOG_TEMPLATE,
                    "client",
                    method,
                    path,
                    status.value(),
                    code,
                    correlationIdField,
                    exceptionType);
            return;
        }

        if (isExpectedDependencyError(status)) {
            log.warn(
                    ERROR_LOG_TEMPLATE,
                    "dependency",
                    method,
                    path,
                    status.value(),
                    code,
                    correlationIdField,
                    exceptionType);
            return;
        }

        if (status.is5xxServerError()) {
            log.error(
                    ERROR_LOG_TEMPLATE,
                    "internal",
                    method,
                    path,
                    status.value(),
                    code,
                    correlationIdField,
                    exceptionType,
                    ex);
            return;
        }

        log.warn(
                ERROR_LOG_TEMPLATE,
                "unusual",
                method,
                path,
                status.value(),
                code,
                correlationIdField,
                exceptionType);
    }

    private static boolean isExpectedDependencyError(HttpStatus status) {
        return status == HttpStatus.BAD_GATEWAY
                || status == HttpStatus.SERVICE_UNAVAILABLE
                || status == HttpStatus.GATEWAY_TIMEOUT;
    }
}
