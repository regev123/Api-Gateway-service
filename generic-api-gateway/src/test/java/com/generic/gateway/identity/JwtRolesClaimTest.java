package com.generic.gateway.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;

class JwtRolesClaimTest {

    @Test
    void validateReturnsInvalidTokenForMissingRolesClaim() {
        OAuth2TokenValidatorResult result = JwtRolesClaim.validate(null);

        assertThat(result.hasErrors()).isTrue();
        assertThat(result.getErrors()).singleElement().satisfies(error -> {
            assertThat(error.getErrorCode()).isEqualTo(OAuth2ErrorCodes.INVALID_TOKEN);
            assertThat(error.getDescription()).isEqualTo("Missing roles claim");
        });
    }

    @Test
    void validateReturnsInvalidTokenForMalformedRolesClaim() {
        OAuth2TokenValidatorResult result = JwtRolesClaim.validate("USER");

        assertThat(result.hasErrors()).isTrue();
        assertThat(result.getErrors()).singleElement().satisfies(error -> {
            assertThat(error.getErrorCode()).isEqualTo(OAuth2ErrorCodes.INVALID_TOKEN);
            assertThat(error.getDescription()).isEqualTo("Invalid roles claim");
            assertThat(error.getDescription()).doesNotContain("USER");
        });
    }

    @Test
    void validateUsesDistinctDescriptionsForMissingAndMalformedClaims() {
        String missingDescription = JwtRolesClaim.validate(null).getErrors().iterator().next().getDescription();
        String malformedDescription = JwtRolesClaim.validate("USER").getErrors().iterator().next().getDescription();

        assertThat(missingDescription).isEqualTo("Missing roles claim");
        assertThat(malformedDescription).isEqualTo("Invalid roles claim");
        assertThat(missingDescription).isNotEqualTo(malformedDescription);
    }

    @Test
    void acceptsValidAsciiRolesIncludingColonAndDot() {
        OAuth2TokenValidatorResult result =
                JwtRolesClaim.validate(List.of("USER", "AUTH_ADMIN", "order:read", "service.role"));

        assertThat(result.hasErrors()).isFalse();
        assertThat(JwtRolesClaim.readRoles(List.of("USER", "AUTH_ADMIN", "order:read", "service.role")))
                .containsExactly("USER", "AUTH_ADMIN", "order:read", "service.role");
    }

    @Test
    void emptyRoleListIsValidAuthenticatedPrincipalWithNoAuthorities() {
        OAuth2TokenValidatorResult result = JwtRolesClaim.validate(List.of());

        assertThat(result.hasErrors()).isFalse();
        assertThat(JwtRolesClaim.readRoles(List.of())).isEmpty();
    }

    @Test
    void duplicateRolesPreserveFirstOccurrenceOrder() {
        assertThat(JwtRolesClaim.readRoles(List.of("USER", "AUTH_ADMIN", "USER")))
                .containsExactly("USER", "AUTH_ADMIN");
    }

    @Test
    void roleMatchingIsCaseSensitive() {
        assertThat(JwtRolesClaim.readRoles(List.of("USER", "user", "User")))
                .containsExactly("USER", "user", "User");
    }

    @Test
    void rejectsStringRolesClaim() {
        OAuth2TokenValidatorResult result = JwtRolesClaim.validate("USER");

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void validateRejectsNullRoleElements() {
        List<Object> roles = new ArrayList<>();
        roles.add("USER");
        roles.add(null);

        assertThat(JwtRolesClaim.validate(roles).hasErrors()).isTrue();
    }

    @Test
    void validateRejectsNonStringRoleElements() {
        List<Object> roles = new ArrayList<>();
        roles.add("USER");
        roles.add(1);

        assertThat(JwtRolesClaim.validate(roles).hasErrors()).isTrue();
    }

    @Test
    void validateRejectsEmptyRole() {
        assertThat(JwtRolesClaim.validate(List.of("")).hasErrors()).isTrue();
    }

    @Test
    void validateRejectsLeadingOrTrailingWhitespace() {
        assertThat(JwtRolesClaim.validate(List.of(" USER")).hasErrors()).isTrue();
        assertThat(JwtRolesClaim.validate(List.of("USER ")).hasErrors()).isTrue();
    }

    @Test
    void validateRejectsSpaceInsideRole() {
        assertThat(JwtRolesClaim.validate(List.of("AUTH ADMIN")).hasErrors()).isTrue();
    }

    @Test
    void validateRejectsComma() {
        assertThat(JwtRolesClaim.validate(List.of("USER,ADMIN")).hasErrors()).isTrue();
    }

    @Test
    void validateRejectsCrLfAndTabs() {
        assertThat(JwtRolesClaim.validate(List.of("USER\nADMIN")).hasErrors()).isTrue();
        assertThat(JwtRolesClaim.validate(List.of("USER\rADMIN")).hasErrors()).isTrue();
        assertThat(JwtRolesClaim.validate(List.of("USER\tADMIN")).hasErrors()).isTrue();
    }

    @Test
    void validateRejectsUnicodeAndEmoji() {
        assertThat(JwtRolesClaim.validate(List.of("USÉR")).hasErrors()).isTrue();
        assertThat(JwtRolesClaim.validate(List.of("ADMIN😀")).hasErrors()).isTrue();
    }

    @Test
    void readRolesFailsClosedForMalformedClaimsWithoutExposingValues() {
        assertThatThrownBy(() -> JwtRolesClaim.readRoles("USER"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid roles claim")
                .hasMessageNotContaining("USER");

        List<Object> withNull = new ArrayList<>();
        withNull.add("USER");
        withNull.add(null);
        assertThatThrownBy(() -> JwtRolesClaim.readRoles(withNull))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid roles claim");

        List<Object> withNumber = new ArrayList<>();
        withNumber.add("USER");
        withNumber.add(1);
        assertThatThrownBy(() -> JwtRolesClaim.readRoles(withNumber))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid roles claim");

        assertThatThrownBy(() -> JwtRolesClaim.readRoles(List.of("AUTH ADMIN")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid roles claim")
                .hasMessageNotContaining("AUTH ADMIN");
    }

    @Test
    void readRolesReturnsImmutableList() {
        List<String> roles = JwtRolesClaim.readRoles(List.of("USER"));

        assertThat(roles).isUnmodifiable();
    }

    @Test
    void formatRolesHeaderUsesCommaSeparatedContract() {
        assertThat(TrustedIdentityHeaders.formatRolesHeader(List.of("USER", "AUTH_ADMIN")))
                .isEqualTo("USER,AUTH_ADMIN");
    }

    @Test
    void requireConfiguredRoleNameAcceptsValidRole() {
        com.generic.gateway.identity.JwtRolesClaim.requireConfiguredRoleName(
                "AUTH_ADMIN", "gateway.security.authorization-rules roles");
    }

    @Test
    void requireConfiguredRoleNameRejectsInvalidRoleWithoutExposingValue() {
        assertThatThrownBy(() -> com.generic.gateway.identity.JwtRolesClaim.requireConfiguredRoleName(
                        "AUTH ADMIN", "gateway.security.authorization-rules roles"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("contains an invalid role name")
                .hasMessageNotContaining("AUTH ADMIN");
    }
}
