package com.generic.gateway.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TrustedIdentityHeadersTest {

    private static final String INVALID_ROLES_HEADER_VALUE =
            "Trusted identity roles must not contain null or invalid role values";

    @Test
    void formatsSingleRole() {
        assertThat(TrustedIdentityHeaders.formatRolesHeader(List.of("USER"))).isEqualTo("USER");
    }

    @Test
    void formatsMultipleRolesInOriginalOrder() {
        assertThat(TrustedIdentityHeaders.formatRolesHeader(List.of("USER", "AUTH_ADMIN", "order:read")))
                .isEqualTo("USER,AUTH_ADMIN,order:read");
    }

    @Test
    void emptyListProducesEmptyHeaderValue() {
        assertThat(TrustedIdentityHeaders.formatRolesHeader(List.of())).isEmpty();
    }

    @Test
    void acceptsValidRoleNamesBoundaryCases() {
        assertThat(TrustedIdentityHeaders.formatRolesHeader(List.of("USER", "order:read", "service.role")))
                .isEqualTo("USER,order:read,service.role");
    }

    @Test
    void rejectsNullRolesList() {
        assertThatThrownBy(() -> TrustedIdentityHeaders.formatRolesHeader(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("roles must not be null");
    }

    @Test
    void rejectsNullRoleElement() {
        List<String> roles = new ArrayList<>();
        roles.add("USER");
        roles.add(null);

        assertThatThrownBy(() -> TrustedIdentityHeaders.formatRolesHeader(roles))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(INVALID_ROLES_HEADER_VALUE);
    }

    @Test
    void rejectsBlankRoleElement() {
        assertThatThrownBy(() -> TrustedIdentityHeaders.formatRolesHeader(List.of("USER", "  ")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(INVALID_ROLES_HEADER_VALUE)
                .hasMessageNotContaining("  ");
    }

    @Test
    void rejectsCommaContainingRole() {
        assertThatThrownBy(() -> TrustedIdentityHeaders.formatRolesHeader(List.of("USER,ADMIN")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(INVALID_ROLES_HEADER_VALUE)
                .hasMessageNotContaining("USER,ADMIN");
    }

    @Test
    void rejectsControlCharactersInRole() {
        assertThatThrownBy(() -> TrustedIdentityHeaders.formatRolesHeader(List.of("USER\nADMIN")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(INVALID_ROLES_HEADER_VALUE)
                .hasMessageNotContaining("USER\nADMIN");

        assertThatThrownBy(() -> TrustedIdentityHeaders.formatRolesHeader(List.of("USER\rADMIN")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(INVALID_ROLES_HEADER_VALUE)
                .hasMessageNotContaining("USER\rADMIN");
    }

    @Test
    void sanitizedHeadersAreStable() {
        assertThat(TrustedIdentityHeaders.SANITIZED_HEADERS)
                .containsExactly(
                        TrustedIdentityHeaders.USER_ID,
                        TrustedIdentityHeaders.USER_EMAIL,
                        TrustedIdentityHeaders.USER_ROLES);
    }
}
