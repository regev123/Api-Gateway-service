package com.generic.gateway.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ApiExceptionTest {

    @Test
    void storesValidValues() {
        ApiException exception = new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "bad input");

        assertThat(exception.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(exception.getCode()).isEqualTo("INVALID_REQUEST");
        assertThat(exception.getMessage()).isEqualTo("bad input");
    }

    @Test
    void rejectsNullStatus() {
        assertThatThrownBy(() -> new ApiException(null, "INVALID_REQUEST", "bad input"))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("status must not be null");
    }

    @Test
    void rejectsNullCode() {
        assertThatThrownBy(() -> new ApiException(HttpStatus.BAD_REQUEST, null, "bad input"))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("code must not be null");
    }

    @Test
    void rejectsNullMessage() {
        assertThatThrownBy(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("message must not be null");
    }
}
