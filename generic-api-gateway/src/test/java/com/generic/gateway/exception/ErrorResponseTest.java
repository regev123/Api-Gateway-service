package com.generic.gateway.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ErrorResponseTest {

    private static final Instant TIMESTAMP = Instant.parse("2026-07-28T10:00:00Z");

    @Test
    void createsValidResponse() {
        List<ErrorResponse.FieldErrorDetail> fieldErrors =
                List.of(new ErrorResponse.FieldErrorDetail("email", "required"));

        ErrorResponse response = new ErrorResponse(
                TIMESTAMP, 400, "VALIDATION_ERROR", "bad request", "/api/users", fieldErrors);

        assertThat(response.timestamp()).isEqualTo(TIMESTAMP);
        assertThat(response.status()).isEqualTo(400);
        assertThat(response.code()).isEqualTo("VALIDATION_ERROR");
        assertThat(response.message()).isEqualTo("bad request");
        assertThat(response.path()).isEqualTo("/api/users");
        assertThat(response.fieldErrors()).containsExactly(new ErrorResponse.FieldErrorDetail("email", "required"));
    }

    @Test
    void normalizesNullFieldErrorsToEmptyList() {
        ErrorResponse response = new ErrorResponse(
                TIMESTAMP, 404, CommonErrorCodes.NOT_FOUND, "missing", "/api/x", null);

        assertThat(response.fieldErrors()).isEmpty();
    }

    @Test
    void defensivelyCopiesFieldErrors() {
        List<ErrorResponse.FieldErrorDetail> fieldErrors = new ArrayList<>();
        fieldErrors.add(new ErrorResponse.FieldErrorDetail("email", "required"));

        ErrorResponse response = new ErrorResponse(
                TIMESTAMP, 400, CommonErrorCodes.VALIDATION_ERROR, "bad", "/path", fieldErrors);

        fieldErrors.add(new ErrorResponse.FieldErrorDetail("name", "required"));

        assertThat(response.fieldErrors())
                .containsExactly(new ErrorResponse.FieldErrorDetail("email", "required"));
    }

    @Test
    void rejectsNullTimestamp() {
        assertThatThrownBy(() -> new ErrorResponse(
                        null, 400, CommonErrorCodes.VALIDATION_ERROR, "bad", "/path", null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("timestamp must not be null");
    }

    @Test
    void rejectsNullCode() {
        assertThatThrownBy(() -> new ErrorResponse(TIMESTAMP, 400, null, "bad", "/path", null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("code must not be null");
    }

    @Test
    void rejectsNullMessage() {
        assertThatThrownBy(() -> new ErrorResponse(
                        TIMESTAMP, 400, CommonErrorCodes.VALIDATION_ERROR, null, "/path", null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("message must not be null");
    }

    @Test
    void rejectsNullPath() {
        assertThatThrownBy(() -> new ErrorResponse(
                        TIMESTAMP, 400, CommonErrorCodes.VALIDATION_ERROR, "bad", null, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("path must not be null");
    }

    @Test
    void rejectsStatusBelowValidRange() {
        assertThatThrownBy(() -> new ErrorResponse(
                        TIMESTAMP, 99, CommonErrorCodes.VALIDATION_ERROR, "bad", "/path", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("status must be between 100 and 599, inclusive");
    }

    @Test
    void rejectsStatusAboveValidRange() {
        assertThatThrownBy(() -> new ErrorResponse(
                        TIMESTAMP, 600, CommonErrorCodes.VALIDATION_ERROR, "bad", "/path", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("status must be between 100 and 599, inclusive");
    }

    @Test
    void rejectsNullFieldErrorDetailField() {
        assertThatThrownBy(() -> new ErrorResponse.FieldErrorDetail(null, "required"))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("field must not be null");
    }

    @Test
    void rejectsNullFieldErrorDetailMessage() {
        assertThatThrownBy(() -> new ErrorResponse.FieldErrorDetail("email", null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("message must not be null");
    }
}
