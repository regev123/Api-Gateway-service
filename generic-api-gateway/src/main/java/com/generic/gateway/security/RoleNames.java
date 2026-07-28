package com.generic.gateway.security;

/**
 * Shared role-name contract for Auth Service persistence and Gateway JWT validation.
 * <p>
 * Allowed characters (conservative ASCII, case-sensitive):
 * {@code A-Z}, {@code a-z}, {@code 0-9}, {@code _}, {@code -}, {@code :}, {@code .}
 * <p>
 * Rejected: leading/trailing whitespace, spaces, tabs, control characters, commas, Unicode letters
 * and symbols, empty or blank values. Values are never trimmed by validators.
 * <p>
 * Authorities and route rules use the same string as the JWT {@code roles} claim (no automatic
 * {@code ROLE_} prefix).
 */
public final class RoleNames {

    private RoleNames() {}

    /**
     * Returns {@code true} when {@code role} is a non-empty ASCII role name using only
     * {@code [A-Za-z0-9_.:-]}. Does not trim; whitespace anywhere is invalid.
     */
    public static boolean isValid(String role) {
        if (role == null || role.isEmpty()) {
            return false;
        }
        for (int index = 0; index < role.length(); index++) {
            if (!isAllowedCharacter(role.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Validates a configured or persisted role name.
     *
     * @throws IllegalArgumentException if the role name is invalid; the message never includes the
     *     invalid value
     */
    public static void requireValid(String role) {
        if (!isValid(role)) {
            throw new IllegalArgumentException("Invalid role name");
        }
    }

    private static boolean isAllowedCharacter(char character) {
        if (character >= 'A' && character <= 'Z') {
            return true;
        }
        if (character >= 'a' && character <= 'z') {
            return true;
        }
        if (character >= '0' && character <= '9') {
            return true;
        }
        return character == '_' || character == '-' || character == ':' || character == '.';
    }
}
