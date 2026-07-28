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
    void intStatusOverloadBuildsResponse() {
        ErrorResponse response = ErrorResponses.of(404, CommonErrorCodes.NOT_FOUND, "missing", "/path");

        assertThat(response.status()).isEqualTo(404);
        assertThat(response.path()).isEqualTo("/path");
    }

    @Test
    void httpStatusOverloadWithFieldErrorsBuildsResponseEntity() {
        List<ErrorResponse.FieldErrorDetail> fields =
                List.of(new ErrorResponse.FieldErrorDetail("field", "bad"));
        ResponseEntity<ErrorResponse> entity = ErrorResponses.toResponse(
                HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_ERROR, "bad", "/path", fields);

        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(entity.getBody()).isNotNull();
        assertThat(entity.getBody().fieldErrors()).hasSize(1);
    }

    @Test
    void resolvedErrorHelpersBuildResponseAndEntity() {
        ResolvedError resolved = ResolvedError.of(HttpStatus.BAD_GATEWAY, "BAD_GATEWAY", "failed");
        ErrorResponse response = ErrorResponses.of(resolved, "/path");
        ResponseEntity<ErrorResponse> entity = ErrorResponses.toResponse(resolved, "/path");

        assertThat(response.code()).isEqualTo("BAD_GATEWAY");
        assertThat(entity.getBody()).isNotNull();
        assertThat(entity.getBody().message()).isEqualTo("failed");
    }

    @Test
    void fromApiExceptionBuildsErrorResponse() {
        ApiException ex = new ApiException(HttpStatus.CONFLICT, CommonErrorCodes.CONFLICT, "exists");
        ErrorResponse response = ErrorResponses.from(ex, "/path");

        assertThat(response.status()).isEqualTo(409);
        assertThat(response.message()).isEqualTo("exists");
    }

    @Test
    void toResponseFromHttpStatusBuildsEntity() {
        ResponseEntity<ErrorResponse> entity =
                ErrorResponses.toResponse(HttpStatus.NOT_FOUND, CommonErrorCodes.NOT_FOUND, "missing", "/path");

        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(entity.getBody()).isNotNull();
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
