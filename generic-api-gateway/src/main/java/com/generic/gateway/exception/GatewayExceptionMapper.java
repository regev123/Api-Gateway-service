package com.generic.gateway.exception;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.netty.handler.timeout.ReadTimeoutException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Maps thrown exceptions to a stable {@link ResolvedError}.
 * New exception types can be supported by adding a classifier without changing the HTTP handler.
 */
@Slf4j
@Component
public class GatewayExceptionMapper {

    private static final ResolvedError DEFAULT_MAPPING = ResolvedError.of(
            HttpStatus.INTERNAL_SERVER_ERROR,
            CommonErrorCodes.INTERNAL_ERROR,
            CommonErrorMessages.UNEXPECTED_ERROR);

    private record ExceptionClassifier(
            String name,
            Function<Throwable, Optional<ResolvedError>> mapper) {}

    private final List<ExceptionClassifier> classifiers = List.of(
            new ExceptionClassifier("apiException", this::mapApiException),
            new ExceptionClassifier("circuitBreakerOpen", this::mapCircuitBreakerOpen),
            new ExceptionClassifier("upstreamTimeout", this::mapUpstreamTimeout),
            new ExceptionClassifier("upstreamUnavailable", this::mapUpstreamUnavailable),
            new ExceptionClassifier("responseStatus", this::mapResponseStatus));

    public ResolvedError map(Throwable throwable) {
        if (throwable == null) {
            return DEFAULT_MAPPING;
        }

        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (!visited.add(current)) {
                break;
            }
            Optional<ResolvedError> mapping = classify(current);
            if (mapping.isPresent()) {
                return mapping.get();
            }
        }
        return DEFAULT_MAPPING;
    }

    private Optional<ResolvedError> classify(Throwable ex) {
        for (ExceptionClassifier classifier : classifiers) {
            try {
                Optional<ResolvedError> mapping = classifier.mapper().apply(ex);
                if (mapping.isPresent()) {
                    return mapping;
                }
            } catch (RuntimeException classifierFailure) {
                log.warn(
                        "Gateway exception classifier failed: classifier={}, exceptionType={}",
                        classifier.name(),
                        ex.getClass().getName(),
                        classifierFailure);
            }
        }
        return Optional.empty();
    }

    private Optional<ResolvedError> mapApiException(Throwable ex) {
        if (!(ex instanceof ApiException apiException)) {
            return Optional.empty();
        }
        return Optional.of(ResolvedError.from(apiException));
    }

    private Optional<ResolvedError> mapCircuitBreakerOpen(Throwable ex) {
        if (!(ex instanceof CallNotPermittedException)) {
            return Optional.empty();
        }
        return Optional.of(ResolvedError.of(
                HttpStatus.SERVICE_UNAVAILABLE,
                GatewayErrorCodes.CIRCUIT_BREAKER_OPEN,
                GatewayErrorMessages.UPSTREAM_TEMPORARILY_UNAVAILABLE));
    }

    private Optional<ResolvedError> mapUpstreamTimeout(Throwable ex) {
        if (!(ex instanceof ReadTimeoutException)) {
            return Optional.empty();
        }
        return Optional.of(ResolvedError.of(
                HttpStatus.GATEWAY_TIMEOUT,
                GatewayErrorCodes.UPSTREAM_TIMEOUT,
                GatewayErrorMessages.UPSTREAM_TIMED_OUT));
    }

    private Optional<ResolvedError> mapUpstreamUnavailable(Throwable ex) {
        if (!(ex instanceof ConnectException || ex instanceof UnknownHostException)) {
            return Optional.empty();
        }
        return Optional.of(ResolvedError.of(
                HttpStatus.SERVICE_UNAVAILABLE,
                GatewayErrorCodes.UPSTREAM_UNAVAILABLE,
                GatewayErrorMessages.UPSTREAM_UNAVAILABLE));
    }

    private Optional<ResolvedError> mapResponseStatus(Throwable ex) {
        if (!(ex instanceof ResponseStatusException statusException)) {
            return Optional.empty();
        }
        HttpStatus status = HttpStatus.resolve(statusException.getStatusCode().value());
        if (status == null) {
            return Optional.of(DEFAULT_MAPPING);
        }
        return Optional.of(toSafeResponseStatusError(status));
    }

    private static ResolvedError toSafeResponseStatusError(HttpStatus status) {
        return switch (status) {
            case BAD_REQUEST -> ResolvedError.of(
                    status, CommonErrorCodes.BAD_REQUEST, CommonErrorMessages.INVALID_REQUEST);
            case UNAUTHORIZED -> ResolvedError.of(
                    status, CommonErrorCodes.UNAUTHORIZED, CommonErrorMessages.AUTHENTICATION_REQUIRED);
            case FORBIDDEN -> ResolvedError.of(
                    status, CommonErrorCodes.FORBIDDEN, CommonErrorMessages.ACCESS_DENIED);
            case NOT_FOUND -> ResolvedError.of(
                    status, CommonErrorCodes.NOT_FOUND, status.getReasonPhrase());
            case CONFLICT -> ResolvedError.of(
                    status, CommonErrorCodes.CONFLICT, status.getReasonPhrase());
            case PAYLOAD_TOO_LARGE -> ResolvedError.of(
                    status, GatewayErrorCodes.REQUEST_BODY_TOO_LARGE, CommonErrorMessages.REQUEST_TOO_LARGE);
            case TOO_MANY_REQUESTS -> ResolvedError.of(
                    status, CommonErrorCodes.TOO_MANY_REQUESTS, CommonErrorMessages.TOO_MANY_REQUESTS);
            case BAD_GATEWAY -> ResolvedError.of(
                    status, CommonErrorCodes.BAD_GATEWAY, GatewayErrorMessages.REQUEST_COULD_NOT_BE_COMPLETED);
            case SERVICE_UNAVAILABLE -> ResolvedError.of(
                    status, CommonErrorCodes.SERVICE_UNAVAILABLE, status.getReasonPhrase());
            case GATEWAY_TIMEOUT -> ResolvedError.of(
                    status, CommonErrorCodes.GATEWAY_TIMEOUT, GatewayErrorMessages.UPSTREAM_TIMED_OUT);
            default -> {
                if (status.is4xxClientError() || status.is5xxServerError()) {
                    yield ResolvedError.of(status, status.name(), status.getReasonPhrase());
                }
                yield DEFAULT_MAPPING;
            }
        };
    }
}
