package com.generic.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.generic.gateway.properties.GatewayProperties;
import com.generic.gateway.security.TokenTypeLocation;
import com.generic.gateway.testsupport.TestJwtFactory;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import reactor.test.StepVerifier;

class GatewayJwtDecoderFactoryTest {

    private static final String SECRET = "01234567890123456789012345678901";

    @Test
    void decodesTokenWithAudienceAndTokenTypeValidators() {
        GatewayProperties properties = new GatewayProperties();
        GatewayProperties.Jwt jwt = properties.getSecurity().getJwt();
        jwt.setSharedSecret(SECRET);
        jwt.setIssuer("auth-service");
        jwt.setAudiences(List.of("gateway"));
        jwt.setTokenTypeLocation(TokenTypeLocation.CLAIM);
        jwt.setTokenTypeClaim("token_type");
        jwt.setRequiredTokenType("access");

        Instant now = Instant.now();
        String token = TestJwtFactory.token(
                SECRET,
                "auth-service",
                "user-1",
                "user@example.com",
                List.of("USER"),
                now,
                now.plusSeconds(300),
                List.of("gateway"),
                "access");

        StepVerifier.create(new GatewayJwtDecoderFactory().create(properties).decode(token))
                .assertNext(decoded -> assertThat(decoded.getSubject()).isEqualTo("user-1"))
                .verifyComplete();
    }

    @Test
    void decodesValidHmacToken() {
        GatewayProperties properties = new GatewayProperties();
        properties.getSecurity().getJwt().setSharedSecret(SECRET);
        properties.getSecurity().getJwt().setIssuer("auth-service");

        Instant now = Instant.now();
        String token = TestJwtFactory.token(
                SECRET,
                "auth-service",
                "user-1",
                "user@example.com",
                List.of("USER"),
                now,
                now.plusSeconds(300),
                List.of(),
                null);

        StepVerifier.create(new GatewayJwtDecoderFactory().create(properties).decode(token))
                .assertNext(jwt -> assertThat(jwt.getSubject()).isEqualTo("user-1"))
                .verifyComplete();
    }

    @Test
    void buildsJwksDecoderWhenAlgorithmListIsEmpty() {
        GatewayProperties properties = new GatewayProperties();
        GatewayProperties.Jwt jwt = properties.getSecurity().getJwt();
        jwt.setMode(GatewayProperties.JwtMode.JWKS);
        jwt.setJwkSetUri("https://issuer.example.com/.well-known/jwks.json");
        jwt.setJwsAlgorithms(List.of());

        assertThatCode(() -> new GatewayJwtDecoderFactory().create(properties)).doesNotThrowAnyException();
    }

    @Test
    void rejectsUnsupportedJwsAlgorithmAtDecoderBuildTime() {
        GatewayProperties properties = new GatewayProperties();
        GatewayProperties.Jwt jwt = properties.getSecurity().getJwt();
        jwt.setMode(GatewayProperties.JwtMode.JWKS);
        jwt.setJwkSetUri("https://issuer.example.com/.well-known/jwks.json");
        jwt.setJwsAlgorithms(List.of("NOT-A-REAL-ALG"));

        assertThatThrownBy(() -> new GatewayJwtDecoderFactory().create(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("unsupported signature algorithm");
    }
}
