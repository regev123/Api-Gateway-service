package com.generic.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RoleNamesTest {

    @ParameterizedTest
    @ValueSource(strings = {"USER", "AUTH_ADMIN", "order-manager", "a.b:c_1-2", "A"})
    void acceptsValidRoleNames(String role) {
        assertThat(RoleNames.isValid(role)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", " USER", "USER ", "USER ADMIN", "FOO,BAR", "café", "role\tname"})
    void rejectsInvalidRoleNames(String role) {
        assertThat(RoleNames.isValid(role)).isFalse();
    }

    @Test
    void requireValidThrowsWithoutEchoingValue() {
        assertThatThrownBy(() -> RoleNames.requireValid("bad role"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid role name")
                .hasMessageNotContaining("bad");
    }
}
