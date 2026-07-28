package com.generic.gateway.exception;

import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Helpers to build {@link ErrorResponse} instances - and the {@link ResponseEntity} wrapping
 * them - consistently. Every service's {@code @RestControllerAdvice} tends to repeat the same
 * {@code ResponseEntity.status(status).body(ErrorResponses.of(status, ...))} shape per handler;
 * the {@code toResponse} overloads below exist so that repetition lives here once instead of in
 * every microservice's copy-pasted exception handler.
 */
public final class ErrorResponses {

    private ErrorResponses() {}

    public static ErrorResponse of(HttpStatus status, String code, String message, String path) {
        return of(status.value(), code, message, path, List.of());
    }

    public static ErrorResponse of(int status, String code, String message, String path) {
        return of(status, code, message, path, List.of());
    }

    public static ErrorResponse of(
            HttpStatus status,
            String code,
            String message,
            String path,
            List<ErrorResponse.FieldErrorDetail> fieldErrors) {
        return of(status.value(), code, message, path, fieldErrors);
    }

    public static ErrorResponse of(
            int status,
            String code,
            String message,
            String path,
            List<ErrorResponse.FieldErrorDetail> fieldErrors) {
        return new ErrorResponse(Instant.now(), status, code, message, path, fieldErrors);
    }

    public static ErrorResponse of(ResolvedError error, String path) {
        return of(error.status(), error.code(), error.message(), path);
    }

    public static ErrorResponse from(ApiException ex, String path) {
        return of(ResolvedError.from(ex), path);
    }

    public static ResponseEntity<ErrorResponse> toResponse(
            HttpStatus status, String code, String message, String path) {
        return ResponseEntity.status(status).body(of(status, code, message, path));
    }

    public static ResponseEntity<ErrorResponse> toResponse(
            HttpStatus status,
            String code,
            String message,
            String path,
            List<ErrorResponse.FieldErrorDetail> fieldErrors) {
        return ResponseEntity.status(status).body(of(status, code, message, path, fieldErrors));
    }

    public static ResponseEntity<ErrorResponse> toResponse(ApiException ex, String path) {
        return toResponse(ResolvedError.from(ex), path);
    }

    public static ResponseEntity<ErrorResponse> toResponse(ResolvedError error, String path) {
        return ResponseEntity.status(error.status()).body(of(error, path));
    }
}
