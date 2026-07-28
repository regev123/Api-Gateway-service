package com.generic.gateway.security;

import com.generic.gateway.security.JwtClaimNames;
import com.generic.gateway.identity.JwtRolesClaim;
import com.generic.gateway.properties.GatewayProperties;
import java.util.Collection;
import java.util.List;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.util.StringUtils;

/**
 * JWT claim and metadata validators shared by the reactive resource-server decoder.
 */
public final class GatewayJwtValidators {

    private GatewayJwtValidators() {}

    public static OAuth2TokenValidator<Jwt> issuerValidator(String issuer) {
        return StringUtils.hasText(issuer)
                ? JwtValidators.createDefaultWithIssuer(issuer)
                : JwtValidators.createDefault();
    }

    public static OAuth2TokenValidator<Jwt> audienceValidator(Collection<String> allowedAudiences) {
        return token -> {
            List<String> tokenAudiences = token.getAudience();
            if (tokenAudiences == null || tokenAudiences.isEmpty()) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Missing audience claim", null));
            }
            boolean matches = tokenAudiences.stream().anyMatch(allowedAudiences::contains);
            return matches
                    ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(
                            new OAuth2Error("invalid_token", "Unexpected audience", null));
        };
    }

    public static OAuth2TokenValidator<Jwt> tokenTypeValidator(
            GatewayProperties.Jwt jwt,
            TokenTypeLocation location,
            String requiredTokenType) {
        return token -> {
            String actualType = readTokenType(token, jwt, location);
            if (!StringUtils.hasText(actualType)) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Missing token type", null));
            }
            return requiredTokenType.equals(actualType)
                    ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(
                            new OAuth2Error("invalid_token", "Unexpected token type", null));
        };
    }

    public static OAuth2TokenValidator<Jwt> requiredClaimsValidator(GatewayProperties.Claims claims) {
        return token -> validateRequiredClaims(token, claims);
    }

    private static String readTokenType(Jwt token, GatewayProperties.Jwt jwt, TokenTypeLocation location) {
        return switch (location) {
            case CLAIM -> token.getClaimAsString(jwt.getTokenTypeClaim());
            case HEADER -> {
                Object typ = token.getHeaders().get("typ");
                yield typ == null ? null : typ.toString();
            }
            case NONE -> null;
        };
    }

    private static OAuth2TokenValidatorResult validateRequiredClaims(Jwt token, GatewayProperties.Claims claims) {
        String userId = JwtClaimNames.SUBJECT.equals(claims.getUserId())
                ? token.getSubject()
                : token.getClaimAsString(claims.getUserId());
        if (!StringUtils.hasText(userId)) {
            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Missing required user identifier claim", null));
        }

        OAuth2TokenValidatorResult rolesResult =
                JwtRolesClaim.validate(token.getClaims().get(claims.getRoles()));
        if (rolesResult.hasErrors()) {
            return rolesResult;
        }

        if (claims.isRequireEmail()) {
            String email = token.getClaimAsString(claims.getEmail());
            if (!StringUtils.hasText(email)) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Missing required email claim", null));
            }
        } else if (StringUtils.hasText(claims.getEmail())) {
            Object email = token.getClaims().get(claims.getEmail());
            if (email != null && !(email instanceof String)) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Invalid email claim", null));
            }
        }

        return OAuth2TokenValidatorResult.success();
    }
}
