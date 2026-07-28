package com.generic.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.identity.JwtRolesClaim;
import com.generic.gateway.properties.GatewayProperties;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

class GatewayJwtValidatorsTest {

    @Test
    void issuerValidatorUsesDefaultWhenIssuerBlank() {
        Jwt token = jwt(Map.of("sub", "user-1"));
        OAuth2TokenValidatorResult result = GatewayJwtValidators.issuerValidator(" ").validate(token);
        assertThat(result.hasErrors()).isFalse();
    }

    @Test
    void audienceValidatorRejectsUnexpectedAudience() {
        Jwt token = jwt(Map.of("aud", "other"));

        OAuth2TokenValidatorResult result =
                GatewayJwtValidators.audienceValidator(List.of("gateway")).validate(token);

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void tokenTypeValidatorRejectsMissingAndUnexpectedTypes() {
        GatewayProperties.Jwt jwt = new GatewayProperties.Jwt();
        jwt.setTokenTypeClaim("token_type");
        Jwt missing = jwt(Map.of("sub", "user-1"));

        assertThat(GatewayJwtValidators.tokenTypeValidator(jwt, TokenTypeLocation.CLAIM, "access")
                        .validate(missing)
                        .hasErrors())
                .isTrue();

        Jwt wrong = jwt(Map.of("token_type", "refresh"));
        assertThat(GatewayJwtValidators.tokenTypeValidator(jwt, TokenTypeLocation.CLAIM, "access")
                        .validate(wrong)
                        .hasErrors())
                .isTrue();
    }

    @Test
    void tokenTypeValidatorReadsHeaderTypWhenPresent() {
        GatewayProperties.Jwt jwt = new GatewayProperties.Jwt();
        Jwt token = new Jwt(
                "token",
                Instant.now(),
                Instant.now().plusSeconds(60),
                Map.of("typ", "JWT"),
                Map.of("sub", "user-1", "roles", List.of("USER")));

        OAuth2TokenValidatorResult result = GatewayJwtValidators
                .tokenTypeValidator(jwt, TokenTypeLocation.HEADER, "JWT")
                .validate(token);

        assertThat(result.hasErrors()).isFalse();
    }

    @Test
    void tokenTypeValidatorRejectsMissingHeaderTyp() {
        GatewayProperties.Jwt jwt = new GatewayProperties.Jwt();
        Jwt token = jwt(Map.of("sub", "user-1"));

        OAuth2TokenValidatorResult result = GatewayJwtValidators
                .tokenTypeValidator(jwt, TokenTypeLocation.HEADER, "JWT")
                .validate(token);

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void requiredClaimsValidatorUsesCustomUserIdClaim() {
        GatewayProperties.Claims claims = new GatewayProperties.Claims();
        claims.setUserId("user_id");
        Jwt token = jwt(Map.of("user_id", "user-42", "roles", List.of("USER")));

        OAuth2TokenValidatorResult result = GatewayJwtValidators.requiredClaimsValidator(claims).validate(token);

        assertThat(result.hasErrors()).isFalse();
    }

    @Test
    void requiredClaimsValidatorRejectsMissingRequiredEmail() {
        GatewayProperties.Claims claims = new GatewayProperties.Claims();
        claims.setRequireEmail(true);
        claims.setEmail("email");
        Jwt token = jwt(Map.of("sub", "user-1", "roles", List.of("USER")));

        OAuth2TokenValidatorResult result = GatewayJwtValidators.requiredClaimsValidator(claims).validate(token);

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void requiredClaimsValidatorRejectsNonStringOptionalEmail() {
        GatewayProperties.Claims claims = new GatewayProperties.Claims();
        claims.setEmail("email");
        Jwt token = jwt(Map.of("sub", "user-1", "roles", List.of("USER"), "email", 42));

        OAuth2TokenValidatorResult result = GatewayJwtValidators.requiredClaimsValidator(claims).validate(token);

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void tokenTypeValidatorRejectsMissingTypeForNoneLocation() {
        GatewayProperties.Jwt jwt = new GatewayProperties.Jwt();
        Jwt token = jwt(Map.of("sub", "user-1"));

        OAuth2TokenValidatorResult result = GatewayJwtValidators
                .tokenTypeValidator(jwt, TokenTypeLocation.NONE, "access")
                .validate(token);

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void audienceValidatorAcceptsAnyConfiguredAudienceMatch() {
        Jwt token = jwt(Map.of("aud", "gateway"));

        OAuth2TokenValidatorResult result =
                GatewayJwtValidators.audienceValidator(List.of("gateway", "other")).validate(token);

        assertThat(result.hasErrors()).isFalse();
    }

    @Test
    void audienceValidatorAcceptsStringAudienceClaim() {
        Jwt token = jwt(Map.of("aud", "gateway"));

        OAuth2TokenValidatorResult result =
                GatewayJwtValidators.audienceValidator(List.of("gateway")).validate(token);

        assertThat(result.hasErrors()).isFalse();
    }

    @Test
    void audienceValidatorRejectsMissingAudience() {
        Jwt token = jwt(Map.of("sub", "user-1"));

        OAuth2TokenValidatorResult result =
                GatewayJwtValidators.audienceValidator(List.of("gateway")).validate(token);

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void rolesValidatorAcceptsEmptyRoleList() {
        OAuth2TokenValidatorResult result = JwtRolesClaim.validate(List.of());

        assertThat(result.hasErrors()).isFalse();
    }

    @Test
    void rolesValidatorRejectsMissingRolesClaim() {
        OAuth2TokenValidatorResult result = JwtRolesClaim.validate(null);

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void rolesValidatorRejectsStringRolesClaim() {
        OAuth2TokenValidatorResult result = JwtRolesClaim.validate("USER");

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void rolesValidatorRejectsBlankRoleValues() {
        OAuth2TokenValidatorResult result = JwtRolesClaim.validate(List.of("USER", " "));

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void rolesValidatorRejectsNonStringRoleValues() {
        OAuth2TokenValidatorResult result = JwtRolesClaim.validate(List.of("USER", 1));

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void requiredClaimsValidatorRejectsMissingSubject() {
        GatewayProperties.Claims claims = new GatewayProperties.Claims();
        Jwt token = jwt(Map.of("roles", List.of("USER")));

        OAuth2TokenValidatorResult result = GatewayJwtValidators.requiredClaimsValidator(claims).validate(token);

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void tokenTypeValidatorReadsClaimLocation() {
        GatewayProperties.Jwt jwt = new GatewayProperties.Jwt();
        jwt.setTokenTypeClaim("token_type");
        Jwt token = jwt(Map.of("token_type", "access"));

        OAuth2TokenValidatorResult result = GatewayJwtValidators
                .tokenTypeValidator(jwt, TokenTypeLocation.CLAIM, "access")
                .validate(token);

        assertThat(result.hasErrors()).isFalse();
    }

    @Test
    void tokenTypeValidatorReadsHeaderLocation() {
        GatewayProperties.Jwt jwt = new GatewayProperties.Jwt();
        Jwt token = new Jwt(
                "token",
                Instant.now(),
                Instant.now().plusSeconds(60),
                Map.of("typ", "JWT"),
                Map.of("sub", "user-1", "roles", List.of("USER")));

        OAuth2TokenValidatorResult result = GatewayJwtValidators
                .tokenTypeValidator(jwt, TokenTypeLocation.HEADER, "JWT")
                .validate(token);

        assertThat(result.hasErrors()).isFalse();
    }

    private static Jwt jwt(Map<String, Object> claims) {
        return new Jwt(
                "token",
                Instant.now(),
                Instant.now().plusSeconds(60),
                Map.of("alg", "HS256"),
                claims);
    }
}
