package com.generic.gateway.properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.generic.gateway.security.TokenTypeLocation;
import java.util.List;
import org.junit.jupiter.api.Test;

class JwtPropertiesValidatorTest {

    private static final String VALID_SECRET = "01234567890123456789012345678901";

    @Test
    void acceptsValidHmacConfiguration() {
        assertThatCode(() -> JwtPropertiesValidator.validate(validHmac())).doesNotThrowAnyException();
    }

    @Test
    void rejectsMissingSharedSecretInHmacMode() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getJwt().setSharedSecret(null);

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.shared-secret must be provided for HMAC mode");
    }

    @Test
    void rejectsShortSharedSecretInHmacMode() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getJwt().setSharedSecret("short");

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.shared-secret must be at least");
    }

    @Test
    void rejectsJwkSetUriInHmacMode() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getJwt().setJwkSetUri("https://issuer.example.com/jwks.json");

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.jwk-set-uri must not be set in HMAC mode");
    }

    @Test
    void rejectsJwksModeWithoutUri() {
        GatewayProperties properties = validJwks();
        properties.getSecurity().getJwt().setJwkSetUri(null);

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.jwk-set-uri must be provided for JWKS mode");
    }

    @Test
    void rejectsInvalidJwksUriSyntax() {
        GatewayProperties properties = validJwks();
        properties.getSecurity().getJwt().setJwkSetUri("not-a-uri");

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.jwk-set-uri must be a valid absolute HTTP or HTTPS URI");
    }

    @Test
    void rejectsRelativeJwksUri() {
        GatewayProperties properties = validJwks();
        properties.getSecurity().getJwt().setJwkSetUri("/jwks.json");

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.jwk-set-uri must be a valid absolute HTTP or HTTPS URI");
    }

    @Test
    void rejectsUnsupportedJwksUriScheme() {
        GatewayProperties properties = validJwks();
        properties.getSecurity().getJwt().setJwkSetUri("ftp://issuer.example.com/jwks.json");

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.jwk-set-uri must be a valid absolute HTTP or HTTPS URI");
    }

    @Test
    void rejectsSharedSecretInJwksMode() {
        GatewayProperties properties = validJwks();
        properties.getSecurity().getJwt().setSharedSecret(VALID_SECRET);

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.shared-secret must not be set in JWKS mode");
    }

    @Test
    void rejectsEmptyJwsAlgorithmsInJwksMode() {
        GatewayProperties properties = validJwks();
        properties.getSecurity().getJwt().setJwsAlgorithms(List.of());

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.jws-algorithms must not be empty in JWKS mode");
    }

    @Test
    void rejectsDuplicateJwsAlgorithms() {
        GatewayProperties properties = validJwks();
        properties.getSecurity().getJwt().setJwsAlgorithms(List.of("RS256", "RS256"));

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.jws-algorithms must not contain duplicates");
    }

    @Test
    void rejectsNullAudiencesList() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getJwt().setAudiences(null);

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.audiences must not be null");
    }

    @Test
    void rejectsNullAudienceElement() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getJwt().setAudiences(java.util.Arrays.asList("gateway", null));

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.audiences must not contain null or blank values");
    }

    @Test
    void rejectsBlankAudienceElement() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getJwt().setAudiences(List.of(""));

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.audiences must not contain null or blank values");
    }

    @Test
    void rejectsRequiredTokenTypeWhenLocationIsNone() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getJwt().setTokenTypeLocation(TokenTypeLocation.NONE);
        properties.getSecurity().getJwt().setRequiredTokenType("access");

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.required-token-type must not be set");
    }

    @Test
    void rejectsMissingRequiredTokenTypeWhenLocationIsClaim() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getJwt().setTokenTypeLocation(TokenTypeLocation.CLAIM);
        properties.getSecurity().getJwt().setTokenTypeClaim("token_type");
        properties.getSecurity().getJwt().setRequiredTokenType(null);

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.required-token-type must be configured");
    }

    @Test
    void validatesOptionalEmailClaimNameWhenConfigured() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getClaims().setRequireEmail(false);
        properties.getSecurity().getClaims().setEmail("email");

        assertThatCode(() -> JwtPropertiesValidator.validate(properties)).doesNotThrowAnyException();
    }

    @Test
    void validatesTokenTypeClaimWhenClaimLocationIsConfigured() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getJwt().setTokenTypeLocation(TokenTypeLocation.CLAIM);
        properties.getSecurity().getJwt().setRequiredTokenType("access");
        properties.getSecurity().getJwt().setTokenTypeClaim("token_type");

        assertThatCode(() -> JwtPropertiesValidator.validate(properties)).doesNotThrowAnyException();
    }

    @Test
    void rejectsJwksUriWithInvalidSyntax() {
        GatewayProperties properties = validJwks();
        properties.getSecurity().getJwt().setJwkSetUri("http://exa mple.com/jwks.json");

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.jwk-set-uri must be a valid absolute HTTP or HTTPS URI");
    }

    @Test
    void rejectsNullJwsAlgorithmsList() {
        GatewayProperties properties = validJwks();
        properties.getSecurity().getJwt().setJwsAlgorithms(null);

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.jws-algorithms must not be empty in JWKS mode");
    }

    @Test
    void rejectsAudienceThatIsBlankButNotEmpty() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getJwt().setAudiences(List.of("\u2003"));

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.audiences must not contain null or blank values");
    }

    @Test
    void rejectsOptionalEmailClaimWithSurroundingWhitespace() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getClaims().setRequireEmail(false);
        properties.getSecurity().getClaims().setEmail(" email ");

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.claims.email must not contain leading or trailing whitespace");
    }

    @Test
    void rejectsMissingTokenTypeClaimWhenLocationIsClaim() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getJwt().setTokenTypeLocation(TokenTypeLocation.CLAIM);
        properties.getSecurity().getJwt().setRequiredTokenType("access");
        properties.getSecurity().getJwt().setTokenTypeClaim(" ");

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.token-type-claim must be configured");
    }

    @Test
    void rejectsTokenTypeClaimWhenLocationIsHeader() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getJwt().setTokenTypeLocation(TokenTypeLocation.HEADER);
        properties.getSecurity().getJwt().setRequiredTokenType("JWT");
        properties.getSecurity().getJwt().setTokenTypeClaim("custom");

        assertThatThrownBy(() -> JwtPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.security.jwt.token-type-claim must not be configured");
    }

    @Test
    void validatesOptionalEmailClaimWhenConfigured() {
        GatewayProperties properties = validHmac();
        properties.getSecurity().getClaims().setRequireEmail(false);
        properties.getSecurity().getClaims().setEmail("email");

        assertThatCode(() -> JwtPropertiesValidator.validate(properties)).doesNotThrowAnyException();
    }

    private static GatewayProperties validHmac() {
        GatewayProperties properties = new GatewayProperties();
        GatewayProperties.Jwt jwt = properties.getSecurity().getJwt();
        jwt.setMode(GatewayProperties.JwtMode.HMAC);
        jwt.setSharedSecret(VALID_SECRET);
        jwt.setIssuer("auth-service");
        jwt.setAudiences(List.of());
        return properties;
    }

    private static GatewayProperties validJwks() {
        GatewayProperties properties = validHmac();
        GatewayProperties.Jwt jwt = properties.getSecurity().getJwt();
        jwt.setMode(GatewayProperties.JwtMode.JWKS);
        jwt.setSharedSecret(null);
        jwt.setJwkSetUri("https://issuer.example.com/.well-known/jwks.json");
        jwt.setJwsAlgorithms(List.of("RS256"));
        return properties;
    }
}
