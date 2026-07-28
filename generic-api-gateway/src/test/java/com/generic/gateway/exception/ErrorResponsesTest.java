package com.generic.gateway.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class ErrorResponsesTest {

    @Test
    void ofNormalizesNullFieldErrorsToEmptyList() {
        ErrorResponse response = ErrorResponses.of(
                HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_ERROR, "bad", "/path", null);

        assertThat(response.fieldErrors()).isEmpty();
        assertThat(response.status()).isEqualTo(400);
        assertThat(response.code()).isEqualTo(CommonErrorCodes.VALIDATION_ERROR);
    }

    @Test
    void toResponseFromApiException() {
        ApiException ex = new ApiException(HttpStatus.NOT_FOUND, CommonErrorCodes.NOT_FOUND, "missing");
        ResponseEntity<ErrorResponse> entity = ErrorResponses.toResponse(ex, "/api/x");

        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(entity.getBody()).isNotNull();
        assertThat(entity.getBody().path()).isEqualTo("/api/x");
        assertThat(entity.getBody().message()).isEqualTo("missing");
    }

    @Test
    void resolvedErrorFromApiException() {
        ApiException ex = new ApiException(HttpStatus.FORBIDDEN, CommonErrorCodes.FORBIDDEN, "nope");
        ResolvedError resolved = ResolvedError.from(ex);

        assertThat(resolved.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(resolved.code()).isEqualTo(CommonErrorCodes.FORBIDDEN);
        assertThat(resolved.message()).isEqualTo("nope");
    }

    @Test
    void fieldErrorsAreCopied() {
        List<ErrorResponse.FieldErrorDetail> fields =
                List.of(new ErrorResponse.FieldErrorDetail("email", "required"));
        ErrorResponse response = ErrorResponses.of(
                HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_ERROR, "bad", "/path", fields);

        assertThat(response.fieldErrors()).containsExactly(
                new ErrorResponse.FieldErrorDetail("email", "required"));
    }
}
