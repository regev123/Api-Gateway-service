package com.generic.gateway.exception;

import java.util.Objects;
import org.springframework.http.HttpStatus;

/**
 * Normalized HTTP error descriptor: status, machine-readable code, and client message.
 * Independent of the response-writing mechanism; can be adapted by servlet handlers
 * ({@link ErrorResponses#toResponse}) or reactive writers in the consuming app.
 */
public record ResolvedError(HttpStatus status, String code, String message) {

    public ResolvedError {
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(code, "code must not be null");
        Objects.requireNonNull(message, "message must not be null");
    }

    public static ResolvedError of(HttpStatus status, String code, String message) {
        return new ResolvedError(status, code, message);
    }

    public static ResolvedError from(ApiException ex) {
        Objects.requireNonNull(ex, "ex must not be null");
        return new ResolvedError(ex.getStatus(), ex.getCode(), ex.getMessage());
    }
}
