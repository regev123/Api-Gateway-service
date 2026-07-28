package com.generic.gateway.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.generic.gateway.exception.ApiException;
import com.generic.gateway.exception.CommonErrorCodes;
import com.generic.gateway.exception.CommonErrorMessages;
import com.generic.gateway.exception.ResolvedError;
import com.generic.gateway.filter.CorrelationIdWebFilter;
import com.generic.gateway.http.HttpHeaderNames;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class GatewayErrorWebExceptionHandlerTest {

    @Mock
    private GatewayExceptionMapper exceptionMapper;

    @Mock
    private GatewayErrorResponseWriter errorResponseWriter;

    private GatewayErrorWebExceptionHandler handler;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        handler = new GatewayErrorWebExceptionHandler(exceptionMapper, errorResponseWriter);

        Logger logger = (Logger) LoggerFactory.getLogger(GatewayErrorWebExceptionHandler.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        logger.addAppender(logAppender);
        logger.setLevel(Level.DEBUG);
    }

    @AfterEach
    void tearDown() {
        Logger logger = (Logger) LoggerFactory.getLogger(GatewayErrorWebExceptionHandler.class);
        logger.detachAppender(logAppender);
    }

    @Test
    void mapsExceptionOnceAndPassesResolvedErrorToWriter() {
        MockServerWebExchange exchange = exchangeWithCorrelation("corr-map-once");
        RuntimeException failure = new RuntimeException("internal detail");
        ResolvedError resolvedError = ResolvedError.of(
                HttpStatus.BAD_GATEWAY, CommonErrorCodes.BAD_GATEWAY, "Request could not be completed");
        when(exceptionMapper.map(failure)).thenReturn(resolvedError);
        when(errorResponseWriter.write(exchange, resolvedError)).thenReturn(Mono.empty());

        StepVerifier.create(handler.handle(exchange, failure)).verifyComplete();

        verify(exceptionMapper, times(1)).map(failure);
        verify(errorResponseWriter).write(exchange, resolvedError);
    }

    @Test
    void committedResponsePropagatesOriginalExceptionWithoutWriting() {
        MockServerWebExchange exchange = exchangeWithCorrelation("corr-committed");
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.OK);
        var committed = new DefaultDataBufferFactory()
                .wrap("{\"already\":\"written\"}".getBytes(StandardCharsets.UTF_8));
        StepVerifier.create(response.writeWith(Flux.just(committed))).verifyComplete();
        assertThat(response.isCommitted()).isTrue();

        RuntimeException failure = new RuntimeException("already committed");

        StepVerifier.create(handler.handle(exchange, failure))
                .expectErrorMatches(error -> error == failure)
                .verify();

        verify(exceptionMapper, never()).map(any());
        verify(errorResponseWriter, never()).write(any(), any(ResolvedError.class));
    }

    @ParameterizedTest
    @MethodSource("clientErrorStatuses")
    void clientErrorsUseDebugWithoutStackTraceOrRawMessage(HttpStatus status, String code) {
        MockServerWebExchange exchange = exchangeWithCorrelation("corr-" + status.value());
        ResponseStatusException failure = new ResponseStatusException(status, "client-controlled-detail-" + status.value());
        ResolvedError resolvedError = ResolvedError.of(status, code, status.getReasonPhrase());
        when(exceptionMapper.map(failure)).thenReturn(resolvedError);
        when(errorResponseWriter.write(exchange, resolvedError)).thenReturn(Mono.empty());

        StepVerifier.create(handler.handle(exchange, failure)).verifyComplete();

        ILoggingEvent event = singleLogEvent();
        assertThat(event.getLevel()).isEqualTo(Level.DEBUG);
        assertThat(event.getFormattedMessage()).contains("Gateway client error");
        assertThat(event.getFormattedMessage()).contains("corr-" + status.value());
        assertThat(event.getFormattedMessage()).contains(code);
        assertThat(event.getFormattedMessage()).contains(String.valueOf(status.value()));
        assertThat(event.getThrowableProxy()).isNull();
        assertThat(event.getFormattedMessage()).doesNotContain("client-controlled-detail");
    }

    static Stream<Arguments> clientErrorStatuses() {
        return Stream.of(
                Arguments.of(HttpStatus.BAD_REQUEST, "BAD_REQUEST"),
                Arguments.of(HttpStatus.UNAUTHORIZED, CommonErrorCodes.UNAUTHORIZED),
                Arguments.of(HttpStatus.FORBIDDEN, CommonErrorCodes.FORBIDDEN),
                Arguments.of(HttpStatus.NOT_FOUND, "NOT_FOUND"),
                Arguments.of(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED"),
                Arguments.of(HttpStatus.CONFLICT, "CONFLICT"),
                Arguments.of(HttpStatus.PAYLOAD_TOO_LARGE, GatewayErrorCodes.REQUEST_BODY_TOO_LARGE),
                Arguments.of(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE"),
                Arguments.of(HttpStatus.UNPROCESSABLE_ENTITY, "UNPROCESSABLE_ENTITY"),
                Arguments.of(HttpStatus.TOO_MANY_REQUESTS, CommonErrorCodes.TOO_MANY_REQUESTS));
    }

    @ParameterizedTest
    @MethodSource("upstreamErrorStatuses")
    void upstreamErrorsUseWarnWithoutStackTrace(HttpStatus status, String code) {
        MockServerWebExchange exchange = exchangeWithCorrelation("corr-" + status.value());
        RuntimeException failure = new RuntimeException("upstream detail " + status.value());
        ResolvedError resolvedError = ResolvedError.of(status, code, "upstream failure");
        when(exceptionMapper.map(failure)).thenReturn(resolvedError);
        when(errorResponseWriter.write(exchange, resolvedError)).thenReturn(Mono.empty());

        StepVerifier.create(handler.handle(exchange, failure)).verifyComplete();

        ILoggingEvent event = singleLogEvent();
        assertThat(event.getLevel()).isEqualTo(Level.WARN);
        assertThat(event.getFormattedMessage()).contains("Gateway dependency error");
        assertThat(event.getFormattedMessage()).contains(code);
        assertThat(event.getThrowableProxy()).isNull();
        assertThat(event.getFormattedMessage()).doesNotContain("upstream detail");
    }

    static Stream<Arguments> upstreamErrorStatuses() {
        return Stream.of(
                Arguments.of(HttpStatus.BAD_GATEWAY, CommonErrorCodes.BAD_GATEWAY),
                Arguments.of(HttpStatus.SERVICE_UNAVAILABLE, GatewayErrorCodes.UPSTREAM_UNAVAILABLE),
                Arguments.of(HttpStatus.GATEWAY_TIMEOUT, GatewayErrorCodes.UPSTREAM_TIMEOUT));
    }

    @Test
    void unexpectedInternalServerErrorUsesErrorWithStackTrace() {
        MockServerWebExchange exchange = exchangeWithCorrelation("corr-internal");
        RuntimeException failure = new RuntimeException("database exploded");
        ResolvedError resolvedError = ResolvedError.of(
                HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR", "Internal Server Error");
        when(exceptionMapper.map(failure)).thenReturn(resolvedError);
        when(errorResponseWriter.write(exchange, resolvedError)).thenReturn(Mono.empty());

        StepVerifier.create(handler.handle(exchange, failure)).verifyComplete();

        ILoggingEvent event = singleLogEvent();
        assertThat(event.getLevel()).isEqualTo(Level.ERROR);
        assertThat(event.getFormattedMessage()).contains("Gateway internal error");
        assertThat(event.getThrowableProxy()).isNotNull();
        assertThat(event.getThrowableProxy().getClassName()).isEqualTo(RuntimeException.class.getName());
        assertThat(event.getFormattedMessage()).contains("corr-internal");
        assertThat(event.getFormattedMessage()).doesNotContain("database exploded");
    }

    @Test
    void unusualNonClientOrServerStatusUsesWarn() {
        MockServerWebExchange exchange = exchangeWithCorrelation("corr-unusual");
        RuntimeException failure = new RuntimeException("redirect detail");
        ResolvedError resolvedError = ResolvedError.of(
                HttpStatus.MOVED_PERMANENTLY, "MOVED_PERMANENTLY", "Moved Permanently");
        when(exceptionMapper.map(failure)).thenReturn(resolvedError);
        when(errorResponseWriter.write(exchange, resolvedError)).thenReturn(Mono.empty());

        StepVerifier.create(handler.handle(exchange, failure)).verifyComplete();

        ILoggingEvent event = singleLogEvent();
        assertThat(event.getLevel()).isEqualTo(Level.WARN);
        assertThat(event.getFormattedMessage()).contains("Gateway unusual error");
        assertThat(event.getFormattedMessage()).contains("301");
        assertThat(event.getThrowableProxy()).isNull();
        assertThat(event.getFormattedMessage()).doesNotContain("redirect detail");
    }

    @Test
    void correlationIdIsResolvedFromTrustedExchangeAttribute() {
        MockServerWebExchange exchange = exchangeWithCorrelation("trusted-corr-id");
        RuntimeException failure = new RuntimeException("boom");
        ResolvedError resolvedError = ResolvedError.of(
                HttpStatus.BAD_GATEWAY, CommonErrorCodes.BAD_GATEWAY, "Request could not be completed");
        when(exceptionMapper.map(failure)).thenReturn(resolvedError);
        when(errorResponseWriter.write(exchange, resolvedError)).thenReturn(Mono.empty());

        StepVerifier.create(handler.handle(exchange, failure)).verifyComplete();

        assertThat(singleLogEvent().getFormattedMessage()).contains("trusted-corr-id");
    }

    @Test
    void writerReceivesSameResolvedErrorInstanceFromMapping() {
        MockServerWebExchange exchange = exchangeWithCorrelation("corr-same-instance");
        RuntimeException failure = new RuntimeException("boom");
        ResolvedError resolvedError = ResolvedError.of(
                HttpStatus.GATEWAY_TIMEOUT, GatewayErrorCodes.UPSTREAM_TIMEOUT, "Upstream service timed out");
        when(exceptionMapper.map(failure)).thenReturn(resolvedError);
        when(errorResponseWriter.write(any(), any(ResolvedError.class))).thenReturn(Mono.empty());

        StepVerifier.create(handler.handle(exchange, failure)).verifyComplete();

        ArgumentCaptor<ResolvedError> errorCaptor = ArgumentCaptor.forClass(ResolvedError.class);
        verify(errorResponseWriter).write(eq(exchange), errorCaptor.capture());
        assertThat(errorCaptor.getValue()).isSameAs(resolvedError);
    }

    @Test
    void unknownExceptionUsesMappedSafeResponse() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource").build());
        RuntimeException failure = new IllegalStateException("sensitive internal detail");
        GatewayExceptionMapper realMapper = new GatewayExceptionMapper();
        GatewayErrorResponseWriter writer = mock(GatewayErrorResponseWriter.class);
        GatewayErrorWebExceptionHandler realHandler =
                new GatewayErrorWebExceptionHandler(realMapper, writer);

        ResolvedError expected = realMapper.map(failure);
        when(writer.write(exchange, expected)).thenReturn(Mono.empty());

        StepVerifier.create(realHandler.handle(exchange, failure)).verifyComplete();

        verify(writer).write(exchange, expected);
        assertThat(expected.status()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(expected.code()).isEqualTo(CommonErrorCodes.INTERNAL_ERROR);
        assertThat(expected.message()).isEqualTo(CommonErrorMessages.UNEXPECTED_ERROR);

        ILoggingEvent event = singleLogEvent();
        assertThat(event.getLevel()).isEqualTo(Level.ERROR);
        assertThat(event.getFormattedMessage()).doesNotContain("sensitive internal detail");
    }

    @Test
    void apiExceptionClientErrorDoesNotLogRawMessage() {
        MockServerWebExchange exchange = exchangeWithCorrelation("corr-api");
        ApiException failure = new ApiException(
                HttpStatus.FORBIDDEN, CommonErrorCodes.FORBIDDEN, "client-controlled-forbidden-detail");
        ResolvedError resolvedError = ResolvedError.from(failure);
        when(exceptionMapper.map(failure)).thenReturn(resolvedError);
        when(errorResponseWriter.write(exchange, resolvedError)).thenReturn(Mono.empty());

        StepVerifier.create(handler.handle(exchange, failure)).verifyComplete();

        ILoggingEvent event = singleLogEvent();
        assertThat(event.getLevel()).isEqualTo(Level.DEBUG);
        assertThat(event.getThrowableProxy()).isNull();
        assertThat(event.getFormattedMessage()).doesNotContain("client-controlled-forbidden-detail");
    }

    private static MockServerWebExchange exchangeWithCorrelation(String correlationId) {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource").build());
        exchange.getAttributes().put(CorrelationIdWebFilter.CORRELATION_ID_ATTRIBUTE, correlationId);
        exchange.getResponse().getHeaders().set(HttpHeaderNames.CORRELATION_ID, correlationId);
        return exchange;
    }

    private ILoggingEvent singleLogEvent() {
        List<ILoggingEvent> events = logAppender.list;
        assertThat(events).hasSize(1);
        return events.get(0);
    }
}
