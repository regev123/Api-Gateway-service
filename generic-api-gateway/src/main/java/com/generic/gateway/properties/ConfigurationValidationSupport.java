package com.generic.gateway.properties;

import java.util.Objects;
import org.springframework.http.HttpMethod;

/**
 * Shared configuration validation helpers used by focused {@code GatewayProperties} validators.
 * Intentionally limited to HTTP field-name rules, canonical configured strings, and route keys.
 */
final class ConfigurationValidationSupport {

    private ConfigurationValidationSupport() {}

    static String methodPathKey(HttpMethod method, String path) {
        Objects.requireNonNull(method, "method must not be null");
        Objects.requireNonNull(path, "path must not be null");
        return method.name() + ":" + path;
    }

    /**
     * Requires a non-blank configured value with no leading or trailing whitespace.
     * Does not trim or otherwise normalize the value.
     */
    static void requireCanonicalConfiguredValue(String value, String property) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(property + " must be configured");
        }
        if (!value.equals(value.strip())) {
            throw new IllegalStateException(property + " must not contain leading or trailing whitespace");
        }
    }

    /**
     * Validates configured HTTP header names. {@code *} is accepted only as the complete configured
     * value when {@code allowWildcard} is {@code true}; partial wildcard header names are rejected by
     * this configuration policy.
     */
    static void requireHttpHeaderName(String header, String property, boolean allowWildcard) {
        if (header == null || header.isEmpty()) {
            throw new IllegalStateException(property + " must not contain null or blank header names");
        }
        if ("*".equals(header)) {
            if (allowWildcard) {
                return;
            }
            throw new IllegalStateException(property + " contains an invalid HTTP header name");
        }
        for (int index = 0; index < header.length(); index++) {
            char character = header.charAt(index);
            if (!isTchar(character) || character == '*') {
                throw new IllegalStateException(property + " contains an invalid HTTP header name");
            }
        }
    }

    private static boolean isTchar(char character) {
        if (character >= 'A' && character <= 'Z') {
            return true;
        }
        if (character >= 'a' && character <= 'z') {
            return true;
        }
        if (character >= '0' && character <= '9') {
            return true;
        }
        return character == '!'
                || character == '#'
                || character == '$'
                || character == '%'
                || character == '&'
                || character == '\''
                || character == '*'
                || character == '+'
                || character == '-'
                || character == '.'
                || character == '^'
                || character == '_'
                || character == '`'
                || character == '|'
                || character == '~';
    }
}
