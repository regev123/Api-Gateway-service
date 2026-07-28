package com.generic.gateway.exception;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Standard API error body shared across Generic services.
 */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String code,
        String message,
        String path,
        List<FieldErrorDetail> fieldErrors) {

    public ErrorResponse {
        timestamp = Objects.requireNonNull(timestamp, "timestamp must not be null");
        if (status < 100 || status > 599) {
            throw new IllegalArgumentException("status must be between 100 and 599, inclusive");
        }
        code = Objects.requireNonNull(code, "code must not be null");
        message = Objects.requireNonNull(message, "message must not be null");
        path = Objects.requireNonNull(path, "path must not be null");
        fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
    }

    public record FieldErrorDetail(String field, String message) {
        public FieldErrorDetail {
            Objects.requireNonNull(field, "field must not be null");
            Objects.requireNonNull(message, "message must not be null");
        }
    }
}
