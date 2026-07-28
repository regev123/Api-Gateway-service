package com.generic.gateway.exception;

import java.util.Objects;
import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * Domain/API exception mapped to a consistent {@link ErrorResponse} by each service's exception handler.
 */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(Objects.requireNonNull(message, "message must not be null"));
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.code = Objects.requireNonNull(code, "code must not be null");
    }
}
