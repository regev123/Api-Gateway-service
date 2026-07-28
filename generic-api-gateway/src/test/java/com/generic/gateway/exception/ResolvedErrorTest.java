package com.generic.gateway.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ResolvedErrorTest {

    @Test
    void storesValidValues() {
        ResolvedError error = ResolvedError.of(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "bad input");

        assertThat(error.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(error.code()).isEqualTo("INVALID_REQUEST");
        assertThat(error.message()).isEqualTo("bad input");
    }

    @Test
    void rejectsNullStatus() {
        assertThatThrownBy(() -> ResolvedError.of(null, "INVALID_REQUEST", "bad input"))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("status must not be null");
    }

    @Test
    void rejectsNullCode() {
        assertThatThrownBy(() -> ResolvedError.of(HttpStatus.BAD_REQUEST, null, "bad input"))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("code must not be null");
    }

    @Test
    void rejectsNullMessage() {
        assertThatThrownBy(() -> ResolvedError.of(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("message must not be null");
    }

    @Test
    void fromRejectsNullApiException() {
        assertThatThrownBy(() -> ResolvedError.from(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("ex must not be null");
    }

    @Test
    void fromApiExceptionPreservesStatusCodeAndMessage() {
        ApiException exception = new ApiException(
                HttpStatus.FORBIDDEN, CommonErrorCodes.FORBIDDEN, CommonErrorMessages.ACCESS_DENIED);

        ResolvedError error = ResolvedError.from(exception);

        assertThat(error.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(error.code()).isEqualTo(CommonErrorCodes.FORBIDDEN);
        assertThat(error.message()).isEqualTo(CommonErrorMessages.ACCESS_DENIED);
    }
}
