package com.generic.gateway.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.netty.handler.timeout.ReadTimeoutException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.server.ResponseStatusException;

class GatewayExceptionMapperTest {

    private GatewayExceptionMapper mapper;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        mapper = new GatewayExceptionMapper();

        Logger logger = (Logger) LoggerFactory.getLogger(GatewayExceptionMapper.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        logger.addAppender(logAppender);
        logger.setLevel(Level.WARN);
    }

    @AfterEach
    void tearDown() {
        Logger logger = (Logger) LoggerFactory.getLogger(GatewayExceptionMapper.class);
        logger.detachAppender(logAppender);
    }

    @Test
    void mapsApiException() {
        ApiException ex = new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, GatewayErrorCodes.REQUEST_BODY_TOO_LARGE, "too big");

        ResolvedError mapping = mapper.map(ex);

        assertThat(mapping.status()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(mapping.code()).isEqualTo(GatewayErrorCodes.REQUEST_BODY_TOO_LARGE);
        assertThat(mapping.message()).isEqualTo("too big");
    }

    @Test
    void genericBadRequestUsesInvalidRequestMessage() {
        ResponseStatusException ex = new ResponseStatusException(HttpStatus.BAD_REQUEST, "sensitive validation detail");

        ResolvedError mapping = mapper.map(ex);

        assertThat(mapping.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(mapping.code()).isEqualTo(CommonErrorCodes.BAD_REQUEST);
        assertThat(mapping.message()).isEqualTo(CommonErrorMessages.INVALID_REQUEST);
        assertThat(mapping.message()).doesNotContain(CommonErrorMessages.MALFORMED_BODY);
        assertThat(mapping.message()).doesNotContain("sensitive validation detail");
    }

    @Test
    void malformedBodyApiExceptionPreservesDedicatedMessage() {
        ApiException ex = new ApiException(
                HttpStatus.BAD_REQUEST, CommonErrorCodes.BAD_REQUEST, CommonErrorMessages.MALFORMED_BODY);

        ResolvedError mapping = mapper.map(ex);

        assertThat(mapping.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(mapping.code()).isEqualTo(CommonErrorCodes.BAD_REQUEST);
        assertThat(mapping.message()).isEqualTo(CommonErrorMessages.MALFORMED_BODY);
    }

    @Test
    void gatewayRateLimitApiExceptionMapsToRateLimitExceeded() {
        ApiException ex = new ApiException(
                HttpStatus.TOO_MANY_REQUESTS,
                GatewayErrorCodes.RATE_LIMIT_EXCEEDED,
                CommonErrorMessages.TOO_MANY_REQUESTS);

        ResolvedError mapping = mapper.map(ex);

        assertThat(mapping.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(mapping.code()).isEqualTo(GatewayErrorCodes.RATE_LIMIT_EXCEEDED);
        assertThat(mapping.message()).isEqualTo(CommonErrorMessages.TOO_MANY_REQUESTS);
    }

    @Test
    void unrelatedTooManyRequestsIsNotMislabeledAsGatewayRateLimit() {
        ResponseStatusException ex = new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "upstream quota exceeded");

        ResolvedError mapping = mapper.map(ex);

        assertThat(mapping.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(mapping.code()).isEqualTo(CommonErrorCodes.TOO_MANY_REQUESTS);
        assertThat(mapping.code()).isNotEqualTo(GatewayErrorCodes.RATE_LIMIT_EXCEEDED);
        assertThat(mapping.message()).isEqualTo(CommonErrorMessages.TOO_MANY_REQUESTS);
        assertThat(mapping.message()).doesNotContain("upstream quota exceeded");
    }

    @Test
    void mapsWrappedUnknownHost() {
        Throwable wrapped = new RuntimeException(new UnknownHostException("nonexistent.invalid"));

        ResolvedError mapping = mapper.map(wrapped);

        assertThat(mapping.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(mapping.code()).isEqualTo(GatewayErrorCodes.UPSTREAM_UNAVAILABLE);
    }

    @Test
    void mapsConfirmedUpstreamReadTimeout() {
        ResolvedError mapping = mapper.map(ReadTimeoutException.INSTANCE);

        assertThat(mapping.status()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
        assertThat(mapping.code()).isEqualTo(GatewayErrorCodes.UPSTREAM_TIMEOUT);
        assertThat(mapping.message()).isEqualTo(GatewayErrorMessages.UPSTREAM_TIMED_OUT);
    }

    @Test
    void genericTimeoutExceptionDoesNotMapToUpstreamTimeout() {
        ResolvedError mapping = mapper.map(new TimeoutException("redis operation timed out"));

        assertThat(mapping.status()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(mapping.code()).isEqualTo(CommonErrorCodes.INTERNAL_ERROR);
        assertThat(mapping.message()).isEqualTo(CommonErrorMessages.UNEXPECTED_ERROR);
        assertThat(mapping.message()).doesNotContain("redis");
    }

    @Test
    void mapsCircuitBreakerOpen() {
        CallNotPermittedException ex = CallNotPermittedException.createCallNotPermittedException(
                CircuitBreaker.ofDefaults("test"));

        assertThat(mapper.map(ex).code()).isEqualTo(GatewayErrorCodes.CIRCUIT_BREAKER_OPEN);
        assertThat(mapper.map(ex).status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(mapper.map(ex).message()).isEqualTo(GatewayErrorMessages.UPSTREAM_TEMPORARILY_UNAVAILABLE);
    }

    @Test
    void mapsConnectException() {
        ResolvedError mapping = mapper.map(new ConnectException("refused"));

        assertThat(mapping.code()).isEqualTo(GatewayErrorCodes.UPSTREAM_UNAVAILABLE);
        assertThat(mapping.message()).isEqualTo(GatewayErrorMessages.UPSTREAM_UNAVAILABLE);
    }

    @Test
    void apiExceptionOnCauseChainIsMappedBeforeOtherClassifiers() {
        ApiException apiException = new ApiException(
                HttpStatus.FORBIDDEN, CommonErrorCodes.FORBIDDEN, CommonErrorMessages.ACCESS_DENIED);

        ResolvedError mapping = mapper.map(new RuntimeException("wrapper", apiException));

        assertThat(mapping.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(mapping.code()).isEqualTo(CommonErrorCodes.FORBIDDEN);
        assertThat(mapping.message()).isEqualTo(CommonErrorMessages.ACCESS_DENIED);
    }

    @Test
    void responseStatusGatewayTimeoutUsesSharedUpstreamTimedOutMessage() {
        ResolvedError mapping = mapper.map(new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "slow upstream"));

        assertThat(mapping.status()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
        assertThat(mapping.code()).isEqualTo(CommonErrorCodes.GATEWAY_TIMEOUT);
        assertThat(mapping.message()).isEqualTo(GatewayErrorMessages.UPSTREAM_TIMED_OUT);
        assertThat(mapping.message()).doesNotContain("slow upstream");
    }

    @Test
    void responseStatusBadGatewayUsesRequestCouldNotBeCompletedMessage() {
        ResolvedError mapping = mapper.map(new ResponseStatusException(HttpStatus.BAD_GATEWAY, "proxy failure"));

        assertThat(mapping.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(mapping.code()).isEqualTo(CommonErrorCodes.BAD_GATEWAY);
        assertThat(mapping.message()).isEqualTo(GatewayErrorMessages.REQUEST_COULD_NOT_BE_COMPLETED);
        assertThat(mapping.message()).doesNotContain("proxy failure");
    }

    @Test
    void unknownNullPointerExceptionMapsToSafeInternalError() {
        ResolvedError mapping = mapper.map(new NullPointerException("sensitive-null-detail"));

        assertThat(mapping.status()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(mapping.code()).isEqualTo(CommonErrorCodes.INTERNAL_ERROR);
        assertThat(mapping.message()).isEqualTo(CommonErrorMessages.UNEXPECTED_ERROR);
        assertThat(mapping.message()).doesNotContain("sensitive-null-detail");
    }

    @Test
    void unknownIllegalStateExceptionMapsToSafeInternalError() {
        ResolvedError mapping = mapper.map(new IllegalStateException("boom"));

        assertThat(mapping.status()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(mapping.code()).isEqualTo(CommonErrorCodes.INTERNAL_ERROR);
        assertThat(mapping.message()).isEqualTo(CommonErrorMessages.UNEXPECTED_ERROR);
        assertThat(mapping.message()).doesNotContain("boom");
    }

    @Test
    void responseStatusExceptionReasonIsNotExposed() {
        ResponseStatusException ex = new ResponseStatusException(HttpStatus.FORBIDDEN, "sensitive client reason");

        ResolvedError mapping = mapper.map(ex);

        assertThat(mapping.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(mapping.code()).isEqualTo(CommonErrorCodes.FORBIDDEN);
        assertThat(mapping.message()).isEqualTo(CommonErrorMessages.ACCESS_DENIED);
        assertThat(mapping.message()).doesNotContain("sensitive client reason");
    }

    @Test
    void unsupportedHttpStatusMapsToSafeInternalError() {
        ResponseStatusException ex = new ResponseStatusException(
                HttpStatusCode.valueOf(999), "unsupported status detail");

        ResolvedError mapping = mapper.map(ex);

        assertThat(mapping.status()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(mapping.code()).isEqualTo(CommonErrorCodes.INTERNAL_ERROR);
        assertThat(mapping.message()).isEqualTo(CommonErrorMessages.UNEXPECTED_ERROR);
        assertThat(mapping.message()).doesNotContain("unsupported status detail");
    }

    @Test
    void causeCycleTerminatesWithoutStackOverflow() {
        CyclicThrowable first = new CyclicThrowable("first");
        CyclicThrowable second = new CyclicThrowable("second");
        first.link(second);
        second.link(first);

        assertThatCode(() -> mapper.map(first)).doesNotThrowAnyException();

        ResolvedError mapping = mapper.map(first);
        assertThat(mapping.status()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(mapping.code()).isEqualTo(CommonErrorCodes.INTERNAL_ERROR);
    }

    @Test
    void mapNeverThrowsForNullThrowable() {
        assertThatCode(() -> mapper.map(null)).doesNotThrowAnyException();
        assertThat(mapper.map(null).status()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @Test
    void mapsUnauthorizedResponseStatus() {
        ResolvedError mapping = mapper.map(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "secret"));

        assertThat(mapping.status()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(mapping.code()).isEqualTo(CommonErrorCodes.UNAUTHORIZED);
        assertThat(mapping.message()).isEqualTo(CommonErrorMessages.AUTHENTICATION_REQUIRED);
    }

    @Test
    void mapsNotFoundConflictPayloadTooLargeAndServiceUnavailable() {
        assertThat(mapper.map(new ResponseStatusException(HttpStatus.NOT_FOUND, "x")).code())
                .isEqualTo(CommonErrorCodes.NOT_FOUND);
        assertThat(mapper.map(new ResponseStatusException(HttpStatus.CONFLICT, "x")).code())
                .isEqualTo(CommonErrorCodes.CONFLICT);
        assertThat(mapper.map(new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "x")).code())
                .isEqualTo(GatewayErrorCodes.REQUEST_BODY_TOO_LARGE);
        assertThat(mapper.map(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "x")).code())
                .isEqualTo(CommonErrorCodes.SERVICE_UNAVAILABLE);
    }

    @Test
    void mapsOtherClientAndServerErrorsUsingStatusName() {
        ResolvedError mapping = mapper.map(new ResponseStatusException(HttpStatus.I_AM_A_TEAPOT, "x"));

        assertThat(mapping.status()).isEqualTo(HttpStatus.I_AM_A_TEAPOT);
        assertThat(mapping.code()).isEqualTo(HttpStatus.I_AM_A_TEAPOT.name());
    }

    @Test
    void nonErrorStatusFallsBackToInternalError() {
        ResolvedError mapping = mapper.map(new ResponseStatusException(HttpStatus.ACCEPTED, "x"));

        assertThat(mapping.status()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(mapping.code()).isEqualTo(CommonErrorCodes.INTERNAL_ERROR);
    }

    @Test
    void classifierFailureIsLoggedAndMappingContinuesSafely() {
        ResponseStatusException malformed = new ResponseStatusException(HttpStatus.BAD_REQUEST, "reason") {
            @Override
            public org.springframework.http.HttpStatusCode getStatusCode() {
                throw new RuntimeException("broken status");
            }
        };

        assertThatCode(() -> mapper.map(malformed)).doesNotThrowAnyException();
        assertThat(mapper.map(malformed).status()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);

        List<ILoggingEvent> events = logAppender.list;
        assertThat(events).isNotEmpty();
        ILoggingEvent event = events.get(events.size() - 1);
        assertThat(event.getLevel()).isEqualTo(Level.WARN);
        assertThat(event.getFormattedMessage()).contains("classifier=responseStatus");
        assertThat(event.getFormattedMessage()).contains("exceptionType=");
        assertThat(event.getThrowableProxy()).isNotNull();
        assertThat(event.getThrowableProxy().getClassName()).isEqualTo(RuntimeException.class.getName());
        assertThat(event.getFormattedMessage()).doesNotContain("broken status");
    }

    private static final class CyclicThrowable extends RuntimeException {

        private CyclicThrowable partner;

        private CyclicThrowable(String message) {
            super(message);
        }

        private void link(CyclicThrowable other) {
            partner = other;
        }

        @Override
        public Throwable getCause() {
            return partner;
        }
    }
}
