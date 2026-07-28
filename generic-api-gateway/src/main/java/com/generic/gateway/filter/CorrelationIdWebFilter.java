package com.generic.gateway.filter;

import com.generic.gateway.http.HttpHeaderNames;
import java.util.UUID;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Establishes a trusted request correlation ID for gateway tracing.
 * <p>
 * Incoming ID trust policy: accept any client-provided {@link HttpHeaderNames#CORRELATION_ID} value that
 * passes strict ASCII validation and length limits. Invalid or missing values are replaced with a
 * newly generated UUID. Accepted values remain client-supplied tracing identifiers; they are not
 * server-generated secrets. Trusted-proxy-only acceptance is not used; see
 * {@code gateway.trusted-proxy} for separate forwarded-client IP handling.
 * <p>
 * Internal components must read the trusted value from {@link #CORRELATION_ID_ATTRIBUTE}, not from
 * raw request headers.
 * <p>
 * Whitespace policy: only ordinary ASCII spaces ({@code ' '}) may appear around the value and are
 * removed from the ends. Tabs, carriage returns, line feeds, null characters, Unicode whitespace and
 * all other unsupported characters are rejected by the strict ASCII allowlist applied after trimming.
 * <p>
 * Length policy: {@link #MAX_CORRELATION_ID_LENGTH} applies to the complete incoming header value,
 * including any surrounding ASCII spaces, before trimming.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdWebFilter implements WebFilter {

    public static final String CORRELATION_ID_ATTRIBUTE =
            CorrelationIdWebFilter.class.getName() + ".correlationId";

    private static final int MAX_CORRELATION_ID_LENGTH = 128;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String correlationId = resolveCorrelationId(
                exchange.getRequest().getHeaders().getFirst(HttpHeaderNames.CORRELATION_ID));

        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> headers.set(HttpHeaderNames.CORRELATION_ID, correlationId))
                .build();
        ServerWebExchange mutatedExchange = exchange.mutate().request(request).build();
        mutatedExchange.getAttributes().put(CORRELATION_ID_ATTRIBUTE, correlationId);

        ServerHttpResponse response = mutatedExchange.getResponse();
        response.getHeaders().set(HttpHeaderNames.CORRELATION_ID, correlationId);
        response.beforeCommit(() -> {
            response.getHeaders().set(HttpHeaderNames.CORRELATION_ID, correlationId);
            return Mono.empty();
        });

        return chain.filter(mutatedExchange);
    }

    static String resolveCorrelationId(String requestedCorrelationId) {
        if (isValidCorrelationId(requestedCorrelationId)) {
            return trimAsciiSpacesOnly(requestedCorrelationId);
        }
        return UUID.randomUUID().toString();
    }

    static boolean isValidCorrelationId(String value) {
        if (value == null) {
            return false;
        }
        if (value.length() > MAX_CORRELATION_ID_LENGTH) {
            return false;
        }
        String trimmed = trimAsciiSpacesOnly(value);
        if (trimmed.isEmpty()) {
            return false;
        }
        for (int index = 0; index < trimmed.length(); index++) {
            if (!isAllowedAsciiCorrelationIdChar(trimmed.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    static String trimAsciiSpacesOnly(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && value.charAt(start) == ' ') {
            start++;
        }
        while (end > start && value.charAt(end - 1) == ' ') {
            end--;
        }
        return value.substring(start, end);
    }

    private static boolean isAllowedAsciiCorrelationIdChar(char character) {
        if (character >= 'A' && character <= 'Z') {
            return true;
        }
        if (character >= 'a' && character <= 'z') {
            return true;
        }
        if (character >= '0' && character <= '9') {
            return true;
        }
        return character == '-' || character == '_' || character == '.';
    }
}
