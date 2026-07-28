package com.generic.gateway.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.generic.gateway.exception.CommonErrorMessages;
import com.generic.gateway.exception.GatewayErrorCodes;
import com.generic.gateway.exception.GatewayErrorResponseWriter;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class PayloadTooLargeResponseGlobalFilterTest {

    @Mock
    private GatewayErrorResponseWriter errorResponseWriter;

    @Mock
    private GatewayFilterChain chain;

    private PayloadTooLargeResponseGlobalFilter filter;

    @BeforeEach
    void setUp() {
        filter = new PayloadTooLargeResponseGlobalFilter(errorResponseWriter);
    }

    @Test
    void normalResponseSetCompleteIsNotRewritten() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource").build());
        when(chain.filter(any())).thenAnswer(invocation -> {
            ServerWebExchange downstream = invocation.getArgument(0);
            downstream.getResponse().setStatusCode(HttpStatus.OK);
            return downstream.getResponse().setComplete();
        });

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        verify(errorResponseWriter, never()).write(any(), any(HttpStatus.class), any(), any());
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(exchange.getResponse().getHeaders().containsKey(PayloadTooLargeResponseGlobalFilter.REQUEST_SIZE_ERROR_HEADER))
                .isFalse();
    }

    @Test
    void downstream413WithoutErrorMessageIsPassedThrough() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/example/resource").build());
        when(chain.filter(any())).thenAnswer(invocation -> {
            ServerWebExchange downstream = invocation.getArgument(0);
            downstream.getResponse().setStatusCode(HttpStatus.PAYLOAD_TOO_LARGE);
            return downstream.getResponse().setComplete();
        });

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        verify(errorResponseWriter, never()).write(any(), any(HttpStatus.class), any(), any());
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
    }

    @Test
    void nativeRequestSizeMarkerIsRewrittenToGatewayJsonContract() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/example/resource").build());
        when(errorResponseWriter.write(
                        eq(exchange),
                        eq(HttpStatus.PAYLOAD_TOO_LARGE),
                        eq(GatewayErrorCodes.REQUEST_BODY_TOO_LARGE),
                        eq(CommonErrorMessages.REQUEST_TOO_LARGE)))
                .thenReturn(Mono.empty());
        when(chain.filter(any())).thenAnswer(invocation -> {
            ServerWebExchange downstream = invocation.getArgument(0);
            downstream.getResponse().setStatusCode(HttpStatus.PAYLOAD_TOO_LARGE);
            downstream.getResponse().getHeaders().add(
                    PayloadTooLargeResponseGlobalFilter.REQUEST_SIZE_ERROR_HEADER,
                    "Request size is larger than permissible limit.");
            downstream.getResponse().getHeaders().add(HttpHeaders.CONTENT_LENGTH, "0");
            downstream.getResponse().getHeaders().add(HttpHeaders.TRANSFER_ENCODING, "chunked");
            return downstream.getResponse().setComplete();
        });

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        verify(errorResponseWriter).write(
                exchange,
                HttpStatus.PAYLOAD_TOO_LARGE,
                GatewayErrorCodes.REQUEST_BODY_TOO_LARGE,
                CommonErrorMessages.REQUEST_TOO_LARGE);
        assertThat(exchange.getResponse().getHeaders().containsKey(PayloadTooLargeResponseGlobalFilter.REQUEST_SIZE_ERROR_HEADER))
                .isFalse();
        assertThat(exchange.getResponse().getHeaders().containsKey(HttpHeaders.CONTENT_LENGTH)).isFalse();
        assertThat(exchange.getResponse().getHeaders().containsKey(HttpHeaders.TRANSFER_ENCODING)).isFalse();
    }

    @Test
    void errorMessageIsStrippedFromNon413Responses() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource").build());
        when(chain.filter(any())).thenAnswer(invocation -> {
            ServerWebExchange downstream = invocation.getArgument(0);
            downstream.getResponse().setStatusCode(HttpStatus.OK);
            downstream.getResponse().getHeaders().add(
                    PayloadTooLargeResponseGlobalFilter.REQUEST_SIZE_ERROR_HEADER,
                    "should not leak");
            return downstream.getResponse().setComplete();
        });

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        verify(errorResponseWriter, never()).write(any(), any(HttpStatus.class), any(), any());
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(exchange.getResponse().getHeaders().containsKey(PayloadTooLargeResponseGlobalFilter.REQUEST_SIZE_ERROR_HEADER))
                .isFalse();
    }

    @Test
    void errorMessageIsStrippedFromDownstreamResponsesWrittenWithBody() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource").build());
        byte[] body = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
        when(chain.filter(any())).thenAnswer(invocation -> {
            ServerWebExchange downstream = invocation.getArgument(0);
            downstream.getResponse().setStatusCode(HttpStatus.OK);
            downstream.getResponse().getHeaders().setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
            downstream.getResponse().getHeaders().add(
                    PayloadTooLargeResponseGlobalFilter.REQUEST_SIZE_ERROR_HEADER,
                    "should not leak");
            return downstream.getResponse()
                    .writeWith(Flux.just(new DefaultDataBufferFactory().wrap(body)));
        });

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        verify(errorResponseWriter, never()).write(any(), any(HttpStatus.class), any(), any());
        assertThat(((MockServerWebExchange) exchange).getResponse().getBodyAsString().block())
                .isEqualTo("{\"ok\":true}");
        assertThat(exchange.getResponse().getHeaders().containsKey(PayloadTooLargeResponseGlobalFilter.REQUEST_SIZE_ERROR_HEADER))
                .isFalse();
    }

    @Test
    void committedResponseWithRequestSizeMarkerIsNotRewritten() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/example/resource").build());
        when(chain.filter(any())).thenAnswer(invocation -> {
            ServerWebExchange downstream = invocation.getArgument(0);
            downstream.getResponse().setStatusCode(HttpStatus.PAYLOAD_TOO_LARGE);
            downstream.getResponse().getHeaders().add(
                    PayloadTooLargeResponseGlobalFilter.REQUEST_SIZE_ERROR_HEADER,
                    "Request size is larger than permissible limit.");
            return downstream.getResponse()
                    .writeWith(Flux.just(new DefaultDataBufferFactory().wrap(new byte[] {1})));
        });

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        verify(errorResponseWriter, never()).write(any(), any(HttpStatus.class), any(), any());
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(exchange.getResponse().getHeaders().containsKey(PayloadTooLargeResponseGlobalFilter.REQUEST_SIZE_ERROR_HEADER))
                .isFalse();
    }

    @Test
    void rewriteInProgressPreventsRecursiveInterception() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/example/resource").build());
        exchange.getAttributes().put(PayloadTooLargeResponseGlobalFilter.REWRITE_IN_PROGRESS_ATTRIBUTE, Boolean.TRUE);

        assertThat(PayloadTooLargeResponseGlobalFilter.shouldRewritePayloadTooLarge(
                exchange, exchange.getResponse())).isFalse();
    }

    @Test
    void shouldRewriteUsesNullSafeStatusComparison() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/example/resource").build());
        org.springframework.http.server.reactive.ServerHttpResponse response =
                mock(org.springframework.http.server.reactive.ServerHttpResponse.class);
        when(response.getStatusCode()).thenReturn(null);

        assertThat(PayloadTooLargeResponseGlobalFilter.shouldRewritePayloadTooLarge(exchange, response))
                .isFalse();
    }
}
