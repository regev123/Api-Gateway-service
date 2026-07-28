package com.generic.gateway.properties;

import com.generic.gateway.security.JwsSignatureAlgorithmSupport;
import com.generic.gateway.security.TokenTypeLocation;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.util.StringUtils;

/**
 * Validates JWT and claims configuration: mode separation, secrets, JWKS URI, algorithms,
 * audiences, claims and token-type combinations.
 */
final class JwtPropertiesValidator {

    private JwtPropertiesValidator() {}

    static void validate(GatewayProperties properties) {
        GatewayProperties.Jwt jwt = properties.getSecurity().getJwt();
        ConfigurationValidationSupport.requireCanonicalConfiguredValue(
                jwt.getIssuer(),
                "gateway.security.jwt.issuer");
        validateAudiences(jwt.getAudiences());
        validateTokenTypeConfiguration(jwt);
        validateClaims(properties);
        validateMode(jwt);
    }

    private static void validateMode(GatewayProperties.Jwt jwt) {
        if (jwt.getMode() == GatewayProperties.JwtMode.HMAC) {
            if (!StringUtils.hasText(jwt.getSharedSecret())) {
                throw new IllegalStateException(
                        "gateway.security.jwt.shared-secret must be provided for HMAC mode");
            }
            int minimumSecretBytes = jwt.getHmacAlgorithm().minimumSecretBytes();
            if (jwt.getSharedSecret().getBytes(StandardCharsets.UTF_8).length < minimumSecretBytes) {
                throw new IllegalStateException(
                        "gateway.security.jwt.shared-secret must be at least "
                                + minimumSecretBytes
                                + " bytes for "
                                + jwt.getHmacAlgorithm().name());
            }
            if (StringUtils.hasText(jwt.getJwkSetUri())) {
                throw new IllegalStateException("gateway.security.jwt.jwk-set-uri must not be set in HMAC mode");
            }
            return;
        }

        if (!StringUtils.hasText(jwt.getJwkSetUri())) {
            throw new IllegalStateException("gateway.security.jwt.jwk-set-uri must be provided for JWKS mode");
        }
        requireJwksUri(jwt.getJwkSetUri());
        if (StringUtils.hasText(jwt.getSharedSecret())) {
            throw new IllegalStateException("gateway.security.jwt.shared-secret must not be set in JWKS mode");
        }
        if (jwt.getJwsAlgorithms() == null || jwt.getJwsAlgorithms().isEmpty()) {
            throw new IllegalStateException("gateway.security.jwt.jws-algorithms must not be empty in JWKS mode");
        }
        Set<String> uniqueAlgorithms = new HashSet<>();
        for (String algorithm : jwt.getJwsAlgorithms()) {
            JwsSignatureAlgorithmSupport.requireSupportedAlgorithm(
                    algorithm,
                    "gateway.security.jwt.jws-algorithms");
            if (!uniqueAlgorithms.add(algorithm)) {
                throw new IllegalStateException(
                        "gateway.security.jwt.jws-algorithms must not contain duplicates");
            }
        }
    }

    /**
     * Validates {@code gateway.security.jwt.audiences}. Empty lists are allowed. Null, blank,
     * whitespace-padded and duplicate entries (exact case-sensitive match) are rejected. Values are
     * never trimmed.
     */
    private static void validateAudiences(List<String> audiences) {
        if (audiences == null) {
            throw new IllegalStateException("gateway.security.jwt.audiences must not be null");
        }
        Set<String> uniqueAudiences = new HashSet<>();
        for (String audience : audiences) {
            if (audience == null || audience.isEmpty()) {
                throw new IllegalStateException(
                        "gateway.security.jwt.audiences must not contain null or blank values");
            }
            if (!audience.equals(audience.trim())) {
                throw new IllegalStateException(
                        "gateway.security.jwt.audiences must not contain leading or trailing whitespace");
            }
            if (audience.isBlank()) {
                throw new IllegalStateException(
                        "gateway.security.jwt.audiences must not contain null or blank values");
            }
            if (!uniqueAudiences.add(audience)) {
                throw new IllegalStateException("gateway.security.jwt.audiences must not contain duplicates");
            }
        }
    }

    private static void validateClaims(GatewayProperties properties) {
        GatewayProperties.Claims claims = properties.getSecurity().getClaims();
        ConfigurationValidationSupport.requireCanonicalConfiguredValue(
                claims.getUserId(),
                "gateway.security.claims.user-id");
        ConfigurationValidationSupport.requireCanonicalConfiguredValue(
                claims.getRoles(),
                "gateway.security.claims.roles");
        if (claims.isRequireEmail()) {
            ConfigurationValidationSupport.requireCanonicalConfiguredValue(
                    claims.getEmail(),
                    "gateway.security.claims.email");
        } else if (claims.getEmail() != null && !claims.getEmail().isEmpty()) {
            ConfigurationValidationSupport.requireCanonicalConfiguredValue(
                    claims.getEmail(),
                    "gateway.security.claims.email");
        }

        GatewayProperties.Jwt jwt = properties.getSecurity().getJwt();
        if (jwt.getTokenTypeLocation() == TokenTypeLocation.CLAIM
                && StringUtils.hasText(jwt.getTokenTypeClaim())) {
            ConfigurationValidationSupport.requireCanonicalConfiguredValue(
                    jwt.getTokenTypeClaim(),
                    "gateway.security.jwt.token-type-claim");
        }
    }

    private static void validateTokenTypeConfiguration(GatewayProperties.Jwt jwt) {
        TokenTypeLocation location = jwt.getTokenTypeLocation();
        boolean hasRequiredTokenType = StringUtils.hasText(jwt.getRequiredTokenType());
        if (location == TokenTypeLocation.NONE) {
            if (hasRequiredTokenType) {
                throw new IllegalStateException(
                        "gateway.security.jwt.required-token-type must not be set when "
                                + "gateway.security.jwt.token-type-location is NONE");
            }
            return;
        }
        if (!hasRequiredTokenType) {
            throw new IllegalStateException(
                    "gateway.security.jwt.required-token-type must be configured when "
                            + "gateway.security.jwt.token-type-location is "
                            + location.name());
        }
        ConfigurationValidationSupport.requireCanonicalConfiguredValue(
                jwt.getRequiredTokenType(),
                "gateway.security.jwt.required-token-type");
        if (location == TokenTypeLocation.CLAIM && !StringUtils.hasText(jwt.getTokenTypeClaim())) {
            throw new IllegalStateException(
                    "gateway.security.jwt.token-type-claim must be configured when "
                            + "gateway.security.jwt.token-type-location is CLAIM");
        }
        if (location == TokenTypeLocation.HEADER
                && StringUtils.hasText(jwt.getTokenTypeClaim())
                && !"token_type".equals(jwt.getTokenTypeClaim())) {
            throw new IllegalStateException(
                    "gateway.security.jwt.token-type-claim must not be configured when "
                            + "gateway.security.jwt.token-type-location is HEADER");
        }
    }

    /**
     * Validates a JWKS URI. HTTP is permitted for local development; production JWKS endpoints should
     * use HTTPS. Does not perform DNS or network access.
     */
    private static void requireJwksUri(String value) {
        String property = "gateway.security.jwt.jwk-set-uri";
        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException ex) {
            throw new IllegalStateException(property + " must be a valid absolute HTTP or HTTPS URI");
        }
        if (!uri.isAbsolute()) {
            throw new IllegalStateException(property + " must be a valid absolute HTTP or HTTPS URI");
        }
        String scheme = uri.getScheme();
        if (scheme == null
                || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
            throw new IllegalStateException(property + " must be a valid absolute HTTP or HTTPS URI");
        }
        if (!StringUtils.hasText(uri.getHost())) {
            throw new IllegalStateException(property + " must include a host");
        }
        if (uri.getUserInfo() != null) {
            throw new IllegalStateException(property + " must not contain user info");
        }
        if (uri.getRawFragment() != null) {
            throw new IllegalStateException(property + " must not contain a fragment");
        }
    }
}
