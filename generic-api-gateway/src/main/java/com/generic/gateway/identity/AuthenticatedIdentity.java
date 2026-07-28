package com.generic.gateway.identity;

import java.util.List;
import java.util.Objects;

/**
 * Immutable authenticated identity snapshot.
 * <p>
 * {@code userId} is required and non-blank without ISO control characters; {@code email} is optional,
 * non-blank when present, and must not contain ISO control characters; {@code roles} is a non-null
 * immutable list of non-blank role names.
 */
public record AuthenticatedIdentity(
        String userId,
        String email,
        List<String> roles) {

    public AuthenticatedIdentity {
        requireNonBlank(userId, "userId");
        requireNoIsoControlCharacters(userId, "userId");

        if (email != null) {
            requireNonBlank(email, "email");
            requireNoIsoControlCharacters(email, "email");
        }

        roles = validateAndCopyRoles(roles);
    }

    private static void requireNonBlank(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Authenticated identity " + fieldName + " must not be blank");
        }
    }

    private static void requireNoIsoControlCharacters(String value, String fieldName) {
        for (int index = 0; index < value.length(); index++) {
            if (Character.isISOControl(value.charAt(index))) {
                throw new IllegalArgumentException(
                        "Authenticated identity " + fieldName + " must not contain control characters");
            }
        }
    }

    private static List<String> validateAndCopyRoles(List<String> roles) {
        Objects.requireNonNull(roles, "Authenticated identity roles must not be null");
        for (String role : roles) {
            if (role == null || role.isBlank()) {
                throw new IllegalArgumentException(
                        "Authenticated identity roles must not contain null or blank values");
            }
        }
        return List.copyOf(roles);
    }
}
