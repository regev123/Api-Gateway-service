package com.generic.gateway.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AuthenticatedIdentityTest {

    @Test
    void validIdentityCanBeCreated() {
        AuthenticatedIdentity identity =
                new AuthenticatedIdentity("user-1", "user@example.com", List.of("USER"));

        assertThat(identity.userId()).isEqualTo("user-1");
        assertThat(identity.email()).isEqualTo("user@example.com");
        assertThat(identity.roles()).containsExactly("USER");
    }

    @Test
    void blankUserIdIsRejected() {
        assertThatThrownBy(() -> new AuthenticatedIdentity("  ", "user@example.com", List.of("USER")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Authenticated identity userId must not be blank");
    }

    @Test
    void nullUserIdIsRejected() {
        assertThatThrownBy(() -> new AuthenticatedIdentity(null, "user@example.com", List.of("USER")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Authenticated identity userId must not be blank");
    }

    @Test
    void nullRolesListIsRejected() {
        assertThatThrownBy(() -> new AuthenticatedIdentity("user-1", "user@example.com", null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("Authenticated identity roles must not be null");
    }

    @Test
    void emptyRolesListIsAccepted() {
        AuthenticatedIdentity identity = new AuthenticatedIdentity("user-1", "user@example.com", List.of());

        assertThat(identity.roles()).isEmpty();
    }

    @Test
    void nullRoleElementIsRejected() {
        List<String> roles = new ArrayList<>();
        roles.add(null);

        assertThatThrownBy(() -> new AuthenticatedIdentity("user-1", "user@example.com", roles))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Authenticated identity roles must not contain null or blank values");
    }

    @Test
    void emptyRoleElementIsRejected() {
        assertThatThrownBy(() -> new AuthenticatedIdentity("user-1", "user@example.com", List.of("")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Authenticated identity roles must not contain null or blank values");
    }

    @Test
    void blankRoleElementIsRejected() {
        assertThatThrownBy(() -> new AuthenticatedIdentity("user-1", "user@example.com", List.of("  ")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Authenticated identity roles must not contain null or blank values");
    }

    @Test
    void blankNonNullEmailIsRejected() {
        assertThatThrownBy(() -> new AuthenticatedIdentity("user-1", "  ", List.of("USER")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Authenticated identity email must not be blank");
    }

    @Test
    void nullEmailIsAccepted() {
        AuthenticatedIdentity identity = new AuthenticatedIdentity("user-1", null, List.of("USER"));

        assertThat(identity.email()).isNull();
    }

    @Test
    void ordinaryUnicodeUserIdAndEmailAreAccepted() {
        AuthenticatedIdentity identity = new AuthenticatedIdentity(
                "user-régev_42", "régev@例え.example", List.of("USER"));

        assertThat(identity.userId()).isEqualTo("user-régev_42");
        assertThat(identity.email()).isEqualTo("régev@例え.example");
    }

    @Test
    void userIdWithCarriageReturnIsRejected() {
        assertThatThrownBy(() -> new AuthenticatedIdentity("user\r1", "user@example.com", List.of("USER")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Authenticated identity userId must not contain control characters");
    }

    @Test
    void userIdWithLineFeedIsRejected() {
        assertThatThrownBy(() -> new AuthenticatedIdentity("user\n1", "user@example.com", List.of("USER")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Authenticated identity userId must not contain control characters");
    }

    @Test
    void userIdWithTabIsRejected() {
        assertThatThrownBy(() -> new AuthenticatedIdentity("user\t1", "user@example.com", List.of("USER")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Authenticated identity userId must not contain control characters");
    }

    @Test
    void userIdWithNullCharacterIsRejected() {
        assertThatThrownBy(() -> new AuthenticatedIdentity("user\u00001", "user@example.com", List.of("USER")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Authenticated identity userId must not contain control characters");
    }

    @Test
    void emailWithCarriageReturnIsRejected() {
        assertThatThrownBy(() -> new AuthenticatedIdentity("user-1", "user\r@example.com", List.of("USER")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Authenticated identity email must not contain control characters");
    }

    @Test
    void emailWithLineFeedIsRejected() {
        assertThatThrownBy(() -> new AuthenticatedIdentity("user-1", "user\n@example.com", List.of("USER")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Authenticated identity email must not contain control characters");
    }

    @Test
    void emailWithTabIsRejected() {
        assertThatThrownBy(() -> new AuthenticatedIdentity("user-1", "user\t@example.com", List.of("USER")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Authenticated identity email must not contain control characters");
    }

    @Test
    void emailWithNullCharacterIsRejected() {
        assertThatThrownBy(() -> new AuthenticatedIdentity("user-1", "user\u0000@example.com", List.of("USER")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Authenticated identity email must not contain control characters");
    }

    @Test
    void mutatingOriginalRolesListDoesNotChangeRecord() {
        List<String> roles = new ArrayList<>(List.of("USER"));
        AuthenticatedIdentity identity = new AuthenticatedIdentity("user-1", "user@example.com", roles);

        roles.add("AUTH_ADMIN");

        assertThat(identity.roles()).containsExactly("USER");
    }

    @Test
    void returnedRolesListCannotBeModified() {
        AuthenticatedIdentity identity =
                new AuthenticatedIdentity("user-1", "user@example.com", List.of("USER"));

        assertThatThrownBy(() -> identity.roles().add("AUTH_ADMIN"))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
