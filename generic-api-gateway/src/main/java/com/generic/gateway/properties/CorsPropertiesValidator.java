package com.generic.gateway.properties;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpMethod;
import org.springframework.util.StringUtils;

/**
 * Validates CORS configuration: origins, methods and header names. Credentials/wildcard-origin
 * combinations are enforced by {@link com.generic.gateway.validation.ValidCorsCredentialsOrigins}.
 */
final class CorsPropertiesValidator {

    private static final Set<String> SUPPORTED_CORS_METHODS = Set.of(
            HttpMethod.GET.name(),
            HttpMethod.HEAD.name(),
            HttpMethod.POST.name(),
            HttpMethod.PUT.name(),
            HttpMethod.PATCH.name(),
            HttpMethod.DELETE.name(),
            HttpMethod.OPTIONS.name());

    private CorsPropertiesValidator() {}

    static void validate(GatewayProperties properties) {
        GatewayProperties.Cors cors = properties.getCors();
        validateCorsOrigins(cors.getAllowedOrigins(), "gateway.cors.allowed-origins");
        validateCorsMethods(cors.getAllowedMethods(), "gateway.cors.allowed-methods");
        validateHeaderNames(cors.getAllowedHeaders(), "gateway.cors.allowed-headers", true);
        validateHeaderNames(cors.getExposedHeaders(), "gateway.cors.exposed-headers", true);
    }

    /**
     * Validates CORS origins as exact origin strings. Trailing {@code /} is rejected (not normalized).
     * Exact {@code *} is accepted here; the credentials/wildcard rule is enforced separately.
     * Duplicates are rejected with exact case-sensitive matching; values are never trimmed.
     */
    private static void validateCorsOrigins(List<String> origins, String property) {
        Set<String> uniqueOrigins = new HashSet<>();
        for (String origin : origins) {
            if (origin == null || origin.isEmpty()) {
                throw new IllegalStateException(property + " must not contain null or blank values");
            }
            if (!origin.equals(origin.trim()) || origin.isBlank()) {
                throw new IllegalStateException(
                        property + " must not contain leading or trailing whitespace");
            }
            if ("*".equals(origin)) {
                if (!uniqueOrigins.add(origin)) {
                    throw new IllegalStateException(property + " must not contain duplicates");
                }
                continue;
            }
            requireAbsoluteHttpOrigin(origin, property);
            if (!uniqueOrigins.add(origin)) {
                throw new IllegalStateException(property + " must not contain duplicates");
            }
        }
    }

    private static void requireAbsoluteHttpOrigin(String origin, String property) {
        URI uri;
        try {
            uri = new URI(origin);
        } catch (URISyntaxException ex) {
            throw new IllegalStateException(property + " must contain valid absolute HTTP or HTTPS origins");
        }
        String scheme = uri.getScheme();
        if (scheme == null
                || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
            throw new IllegalStateException(property + " must contain valid absolute HTTP or HTTPS origins");
        }
        if (!StringUtils.hasText(uri.getHost())) {
            throw new IllegalStateException(property + " must contain valid absolute HTTP or HTTPS origins");
        }
        if (uri.getUserInfo() != null) {
            throw new IllegalStateException(property + " must not contain username or password");
        }
        requireValidOriginPort(uri, property);
        String path = uri.getPath();
        if (path != null && !path.isEmpty()) {
            throw new IllegalStateException(property + " must not contain a path, query or fragment");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalStateException(property + " must not contain a path, query or fragment");
        }
    }

    private static void requireValidOriginPort(URI uri, String property) {
        String authority = uri.getRawAuthority();
        if (authority != null && authority.endsWith(":")) {
            throw new IllegalStateException(property + " contains an invalid origin port");
        }
        int port = uri.getPort();
        if (port == -1) {
            return;
        }
        if (port < 1 || port > 65535) {
            throw new IllegalStateException(property + " contains an invalid origin port");
        }
    }

    /**
     * Requires exact uppercase canonical methods. Duplicates are rejected with exact matching.
     */
    private static void validateCorsMethods(List<String> methods, String property) {
        Set<String> uniqueMethods = new HashSet<>();
        for (String method : methods) {
            if (method == null || method.isEmpty()) {
                throw new IllegalStateException(property + " must not contain null or blank values");
            }
            if (!SUPPORTED_CORS_METHODS.contains(method)) {
                throw new IllegalStateException(property + " contains an unsupported HTTP method");
            }
            if (!uniqueMethods.add(method)) {
                throw new IllegalStateException(property + " must not contain duplicates");
            }
        }
    }

    private static void validateHeaderNames(List<String> headers, String property, boolean allowWildcard) {
        Set<String> normalizedHeaders = new HashSet<>();
        for (String header : headers) {
            ConfigurationValidationSupport.requireHttpHeaderName(header, property, allowWildcard);
            String normalized = header.toLowerCase(Locale.ROOT);
            if (!normalizedHeaders.add(normalized)) {
                throw new IllegalStateException(property + " must not contain duplicate header names");
            }
        }
    }
}
