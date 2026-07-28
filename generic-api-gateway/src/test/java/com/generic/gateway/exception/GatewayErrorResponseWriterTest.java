package com.generic.gateway.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.generic.gateway.exception.ResolvedError;
import com.generic.gateway.filter.CorrelationIdWebFilter;
import com.generic.gateway.http.HttpHeaderNames;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class GatewayErrorResponseWriterTest {

    private ObjectMapper objectMapper;
    private GatewayErrorResponseWriter writer;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().findAndRegisterModules();
        writer = new GatewayErrorResponseWriter(objectMapper);
    }

    @Test
    void writesSharedJsonErrorResponseWithStatusCodeMessageAndPath() {
        MockServerWebExchange exchange = exchangeWithCorrelation("corr-normal");

        StepVerifier.create(writer.write(
                        exchange,
                        ResolvedError.of(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required")))
                .verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(exchange.getResponse().getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_JSON);
        assertThat(exchange.getResponse().getHeaders().getFirst(HttpHeaderNames.CORRELATION_ID))
                .isEqualTo("corr-normal");

        String body = responseBody(exchange);
        assertThat(body).contains("\"status\":401");
        assertThat(body).contains("\"code\":\"UNAUTHORIZED\"");
        assertThat(body).contains("\"message\":\"Authentication is required\"");
        assertThat(body).contains("\"path\":\"/api/example/resource\"");
        assertThat(body).doesNotContain("Authorization");
        assertThat(body).doesNotContain("Bearer");
        assertThat(body).doesNotContain("password");
        assertThat(body).doesNotContain("secret-token");
    }

    @Test
    void correlationIdRemainsOnResponseHeaderPerSharedContract() {
        MockServerWebExchange exchange = exchangeWithCorrelation("corr-header-only");

        StepVerifier.create(writer.write(
                        exchange, HttpStatus.FORBIDDEN, "FORBIDDEN", "Access is denied"))
                .verifyComplete();

        String body = responseBody(exchange);
        assertThat(body).doesNotContain("corr-header-only");
        assertThat(exchange.getResponse().getHeaders().getFirst(HttpHeaderNames.CORRELATION_ID))
                .isEqualTo("corr-header-only");
    }

    @Test
    void serializationFailureBeforeCommitWritesMinimalFallbackJson() throws Exception {
        ObjectMapper failingMapper = mock(ObjectMapper.class);
        when(failingMapper.writeValueAsBytes(any())).thenThrow(new RuntimeException("serialize boom"));
        GatewayErrorResponseWriter failingWriter = new GatewayErrorResponseWriter(failingMapper);

        MockServerWebExchange exchange = exchangeWithCorrelation("corr-fallback");

        StepVerifier.create(failingWriter.write(
                        exchange,
                        ResolvedError.of(HttpStatus.GATEWAY_TIMEOUT, "UPSTREAM_TIMEOUT", "Upstream service timed out")))
                .verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
        assertThat(exchange.getResponse().getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_JSON);
        assertThat(responseBody(exchange)).isEqualTo("{\"status\":504}");
        assertThat(responseBody(exchange)).doesNotContain("serialize boom");
        assertThat(responseBody(exchange)).doesNotContain("UPSTREAM_TIMEOUT");
    }

    @Test
    void failureAfterResponseIsCommittedDoesNotAttemptSecondWrite() {
        MockServerWebExchange exchange = exchangeWithCorrelation("corr-committed");
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.BAD_GATEWAY);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        DataBuffer committed = new DefaultDataBufferFactory()
                .wrap("{\"already\":\"written\"}".getBytes(StandardCharsets.UTF_8));
        StepVerifier.create(response.writeWith(Flux.just(committed))).verifyComplete();
        assertThat(response.isCommitted()).isTrue();

        StepVerifier.create(writer.write(
                        exchange,
                        ResolvedError.of(HttpStatus.SERVICE_UNAVAILABLE, "UPSTREAM_UNAVAILABLE", "Upstream unavailable")))
                .expectErrorMatches(error -> error instanceof IllegalStateException
                        && error.getMessage().contains("already committed"))
                .verify();

        assertThat(responseBody(exchange)).isEqualTo("{\"already\":\"written\"}");
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
    }

    @Test
    void writeFailureOnCommittedResponsePropagatesErrorWithoutFallbackWrite() throws Exception {
        ObjectMapper failingMapper = mock(ObjectMapper.class);
        when(failingMapper.writeValueAsBytes(any())).thenThrow(new RuntimeException("serialize boom"));
        GatewayErrorResponseWriter failingWriter = new GatewayErrorResponseWriter(failingMapper);

        HttpHeaders headers = new HttpHeaders();
        ServerHttpResponse response = mock(ServerHttpResponse.class);
        when(response.isCommitted()).thenReturn(false, true);
        when(response.getHeaders()).thenReturn(headers);
        when(response.bufferFactory()).thenReturn(new DefaultDataBufferFactory());

        ServerWebExchange exchange = mock(ServerWebExchange.class);
        when(exchange.getResponse()).thenReturn(response);
        when(exchange.getRequest()).thenReturn(MockServerHttpRequest.get("/api/example/resource").build());

        StepVerifier.create(failingWriter.write(
                        exchange,
                        ResolvedError.of(HttpStatus.BAD_GATEWAY, "BAD_GATEWAY", "Request could not be completed")))
                .expectErrorMatches(error -> error instanceof RuntimeException
                        && "serialize boom".equals(error.getMessage()))
                .verify();

        verify(response, never()).writeWith(any());
    }

    @Test
    void resolveCorrelationIdPrefersTrustedExchangeAttribute() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, "spoofed-request")
                        .build());
        exchange.getAttributes().put(CorrelationIdWebFilter.CORRELATION_ID_ATTRIBUTE, "trusted-attribute");
        exchange.getResponse().getHeaders().set(HttpHeaderNames.CORRELATION_ID, "from-response");

        assertThat(GatewayErrorResponseWriter.resolveCorrelationId(exchange)).isEqualTo("trusted-attribute");
    }

    @Test
    void resolveCorrelationIdUsesResponseHeaderWhenAttributeMissing() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource").build());
        exchange.getResponse().getHeaders().set(HttpHeaderNames.CORRELATION_ID, "from-response");

        assertThat(GatewayErrorResponseWriter.resolveCorrelationId(exchange)).isEqualTo("from-response");
    }

    @Test
    void resolveCorrelationIdIgnoresRawRequestHeaderWithoutFilterProcessing() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaderNames.CORRELATION_ID, "spoofed-request")
                        .build());

        assertThat(GatewayErrorResponseWriter.resolveCorrelationId(exchange)).isNull();
    }

    @Test
    void fallbackWriteFailurePropagatesError() throws Exception {
        ObjectMapper failingMapper = mock(ObjectMapper.class);
        when(failingMapper.writeValueAsBytes(any())).thenThrow(new RuntimeException("serialize boom"));
        GatewayErrorResponseWriter failingWriter = new GatewayErrorResponseWriter(failingMapper);

        ServerHttpResponse response = mock(ServerHttpResponse.class);
        when(response.isCommitted()).thenReturn(false);
        HttpHeaders headers = new HttpHeaders();
        when(response.getHeaders()).thenReturn(headers);
        when(response.bufferFactory()).thenReturn(new DefaultDataBufferFactory());
        when(response.writeWith(any())).thenReturn(Mono.error(new RuntimeException("fallback boom")));

        ServerWebExchange exchange = mock(ServerWebExchange.class);
        when(exchange.getResponse()).thenReturn(response);
        when(exchange.getRequest()).thenReturn(MockServerHttpRequest.get("/api/example/resource").build());

        StepVerifier.create(failingWriter.write(
                        exchange,
                        ResolvedError.of(HttpStatus.BAD_GATEWAY, "BAD_GATEWAY", "Request could not be completed")))
                .expectErrorMatches(error -> error instanceof RuntimeException
                        && "fallback boom".equals(error.getMessage()))
                .verify();
    }

    private static MockServerWebExchange exchangeWithCorrelation(String correlationId) {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer secret-token")
                        .header("Cookie", "session=secret")
                        .queryParam("password", "secret")
                        .build());
        exchange.getAttributes().put(CorrelationIdWebFilter.CORRELATION_ID_ATTRIBUTE, correlationId);
        exchange.getResponse().getHeaders().set(HttpHeaderNames.CORRELATION_ID, correlationId);
        return exchange;
    }

    private static String responseBody(MockServerWebExchange exchange) {
        String body = exchange.getResponse().getBodyAsString().block();
        return body == null ? "" : body;
    }
}
