package com.generic.gateway.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class NonBlankHeaderElementsValidatorTest {

    private final NonBlankHeaderElementsValidator validator = new NonBlankHeaderElementsValidator();

    @Test
    void nullListIsValid() {
        assertThat(validator.isValid(null, null)).isTrue();
    }

    @Test
    void blankElementIsInvalid() {
        assertThat(validator.isValid(List.of("X-Trace", " "), null)).isFalse();
    }

    @Test
    void nonBlankElementsAreValid() {
        assertThat(validator.isValid(List.of("X-Trace"), null)).isTrue();
    }
}
