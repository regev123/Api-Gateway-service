package com.generic.gateway.filter;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.generic.gateway.exception.ResolvedError;
import com.generic.gateway.exception.GatewayErrorResponseWriter;
import com.generic.gateway.http.HttpHeaderNames;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class CorrelationIdWebFilterTest {

    private CorrelationIdWebFilter filter;
    private AtomicReference<ServerWebExchange> downstreamExchange;

    @BeforeEach
    void setUp() {
        filter = new CorrelationIdWebFilter();
        downstreamExchange = new AtomicReference<>();
    }

    @Test
    void missingIdGeneratesUuid() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource").build());

        runFilter(exchange);

        String correlationId = attributeValue(downstreamExchange.get());
        assertThat(correlationId).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    @Test
    void blankIdGeneratesUuid() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, "   ")
                        .build());

        runFilter(exchange);

        assertThat(attributeValue(downstreamExchange.get()))
                .matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    @Test
    void validAsciiIdIsPreserved() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, "client-corr-123_ABC.456")
                        .build());

        runFilter(exchange);

        ServerWebExchange filtered = downstreamExchange.get();
        assertThat(attributeValue(filtered)).isEqualTo("client-corr-123_ABC.456");
        assertThat(responseHeader(filtered)).isEqualTo("client-corr-123_ABC.456");
        assertThat(requestHeader(filtered)).isEqualTo("client-corr-123_ABC.456");
    }

    @Test
    void leadingAndTrailingSpacesAreRemoved() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, "  trimmed-id  ")
                        .build());

        runFilter(exchange);

        assertThat(attributeValue(downstreamExchange.get())).isEqualTo("trimmed-id");
    }

    @Test
    void nullAndEmptyValuesAreInvalid() {
        assertThat(CorrelationIdWebFilter.isValidCorrelationId(null)).isFalse();
        assertThat(CorrelationIdWebFilter.isValidCorrelationId("")).isFalse();
    }

    @Test
    void validUuidIsPreserved() {
        String uuid = "550e8400-e29b-41d4-a716-446655440000";
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, uuid)
                        .build());

        runFilter(exchange);

        assertThat(attributeValue(downstreamExchange.get())).isEqualTo(uuid);
    }

    @Test
    void exactly128RawCharactersIsAccepted() {
        String correlationId = "a".repeat(128);
        assertThat(CorrelationIdWebFilter.isValidCorrelationId(correlationId)).isTrue();

        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, correlationId)
                        .build());

        runFilter(exchange);

        assertThat(attributeValue(downstreamExchange.get())).isEqualTo(correlationId);
    }

    @Test
    void moreThan128RawCharactersIsRejected() {
        assertThat(CorrelationIdWebFilter.isValidCorrelationId("a".repeat(129))).isFalse();
    }

    @Test
    void shortIdSurroundedBySpacesExceedingRawLimitIsRejected() {
        String incoming = " id" + " ".repeat(126);

        assertThat(incoming.length()).isEqualTo(129);
        assertThat(CorrelationIdWebFilter.isValidCorrelationId(incoming)).isFalse();
        assertRejectedGeneratesUuid(incoming);
    }

    @Test
    void unsupportedSymbolsAreRejected() {
        assertThat(CorrelationIdWebFilter.isValidCorrelationId("corr@id")).isFalse();
        assertThat(CorrelationIdWebFilter.isValidCorrelationId("corr#id")).isFalse();
        assertRejectedGeneratesUuid("corr@id");
    }

    @Test
    void oversizedIdIsReplaced() {
        String oversized = "a".repeat(129);
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, oversized)
                        .build());

        runFilter(exchange);

        String correlationId = attributeValue(downstreamExchange.get());
        assertThat(correlationId).isNotEqualTo(oversized);
        assertThat(correlationId).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    @Test
    void leadingTabIsRejected() {
        assertRejectedGeneratesUuid("\ttrimmed-id");
    }

    @Test
    void trailingTabIsRejected() {
        assertRejectedGeneratesUuid("trimmed-id\t");
    }

    @Test
    void carriageReturnIsRejected() {
        assertRejectedGeneratesUuid("corr\rid");
        assertRejectedGeneratesUuid("\rcorr-id");
    }

    @Test
    void lineFeedIsRejected() {
        assertRejectedGeneratesUuid("corr\nid");
        assertRejectedGeneratesUuid("\ncorr-id");
    }

    @Test
    void nullCharacterIsRejected() {
        assertRejectedGeneratesUuid("corr\0id");
    }

    @Test
    void unicodeWhitespaceIsRejected() {
        assertThat(CorrelationIdWebFilter.isValidCorrelationId("\u00A0corr-id")).isFalse();
        assertThat(CorrelationIdWebFilter.isValidCorrelationId(" corr-id\u00A0")).isFalse();
        assertRejectedGeneratesUuid("\u00A0corr-id");
    }

    @Test
    void invalidValueGeneratesUuid() {
        assertRejectedGeneratesUuid("invalid id");
    }

    @Test
    void controlCharactersAreRejected() {
        assertThat(CorrelationIdWebFilter.isValidCorrelationId("corr\nid")).isFalse();
        assertThat(CorrelationIdWebFilter.isValidCorrelationId("corr\0id")).isFalse();
        assertThat(CorrelationIdWebFilter.isValidCorrelationId("corr\tid")).isFalse();
    }

    @Test
    void spacesInsideValueAreRejected() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, "invalid id with spaces")
                        .build());

        runFilter(exchange);

        assertThat(attributeValue(downstreamExchange.get()))
                .matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    @Test
    void hebrewLettersAreRejected() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, "corr-אבג")
                        .build());

        runFilter(exchange);

        assertThat(attributeValue(downstreamExchange.get()))
                .matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    @Test
    void arabicLettersAreRejected() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, "corr-ابجد")
                        .build());

        runFilter(exchange);

        assertThat(attributeValue(downstreamExchange.get()))
                .matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    @Test
    void multipleIncomingHeaderValuesAreReplacedByOneValue() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, "first-value", "second-value")
                        .build());

        runFilter(exchange);

        ServerWebExchange filtered = downstreamExchange.get();
        assertThat(attributeValue(filtered)).isEqualTo("first-value");
        assertThat(filtered.getRequest().getHeaders().get(HttpHeaderNames.CORRELATION_ID))
                .containsExactly("first-value");
    }

    @Test
    void attributeContainsFinalValue() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, "attr-corr-1")
                        .build());

        runFilter(exchange);

        assertThat(downstreamExchange.get().getAttributes().get(CorrelationIdWebFilter.CORRELATION_ID_ATTRIBUTE))
                .isEqualTo("attr-corr-1");
    }

    @Test
    void downstreamRequestContainsFinalValue() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, "downstream-corr")
                        .build());

        runFilter(exchange);

        assertThat(requestHeader(downstreamExchange.get())).isEqualTo("downstream-corr");
    }

    @Test
    void finalResponseHeaderCannotBeOverwrittenByLaterFilter() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, "trusted-corr-1")
                        .build());

        WebFilterChain overwritingChain = downstream -> {
            downstream.getResponse().getHeaders().set(HttpHeaderNames.CORRELATION_ID, "spoofed-corr");
            return downstream.getResponse().setComplete();
        };

        StepVerifier.create(filter.filter(exchange, overwritingChain)).verifyComplete();

        assertThat(exchange.getResponse().getHeaders().getFirst(HttpHeaderNames.CORRELATION_ID))
                .isEqualTo("trusted-corr-1");
    }

    @Test
    void errorResponseContainsTrustedCorrelationIdHeader() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, "error-corr-1")
                        .build());

        WebFilterChain chain = downstream -> {
            downstreamExchange.set(downstream);
            GatewayErrorResponseWriter writer =
                    new GatewayErrorResponseWriter(new ObjectMapper().findAndRegisterModules());
            return writer.write(
                    downstream,
                    ResolvedError.of(HttpStatus.FORBIDDEN, "FORBIDDEN", "Access is denied"));
        };

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertThat(downstreamExchange.get().getResponse().getHeaders()
                .getFirst(HttpHeaderNames.CORRELATION_ID))
                .isEqualTo("error-corr-1");
    }

    @Test
    void asciiValidationRejectsUnicodeLettersAcceptedByCharacterIsLetterOrDigit() {
        assertThat(CorrelationIdWebFilter.isValidCorrelationId("café")).isFalse();
        assertThat(CorrelationIdWebFilter.isValidCorrelationId("corr１23")).isFalse();
    }

    private void runFilter(ServerWebExchange exchange) {
        WebFilterChain chain = downstream -> {
            downstreamExchange.set(downstream);
            return Mono.empty();
        };
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();
        assertThat(downstreamExchange.get()).isNotNull();
    }

    private void assertRejectedGeneratesUuid(String incomingCorrelationId) {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, incomingCorrelationId)
                        .build());

        runFilter(exchange);

        assertThat(attributeValue(downstreamExchange.get()))
                .matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    private static String attributeValue(ServerWebExchange exchange) {
        return (String) exchange.getAttributes().get(CorrelationIdWebFilter.CORRELATION_ID_ATTRIBUTE);
    }

    private static String responseHeader(ServerWebExchange exchange) {
        return exchange.getResponse().getHeaders().getFirst(HttpHeaderNames.CORRELATION_ID);
    }

    private static String requestHeader(ServerWebExchange exchange) {
        return exchange.getRequest().getHeaders().getFirst(HttpHeaderNames.CORRELATION_ID);
    }
}
