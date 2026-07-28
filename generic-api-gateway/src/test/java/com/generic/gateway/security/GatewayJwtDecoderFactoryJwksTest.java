package com.generic.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.properties.GatewayProperties;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import reactor.test.StepVerifier;

class GatewayJwtDecoderFactoryJwksTest {

    @Test
    void decodesAndValidatesTokenFromConfiguredJwksEndpoint() throws Exception {
        RSAKey signingKey = new RSAKeyGenerator(2048)
                .keyID("test-key")
                .generate();
        try (MockWebServer jwksServer = new MockWebServer()) {
            jwksServer.enqueue(new MockResponse()
                    .setHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                    .setBody(new JWKSet(signingKey.toPublicJWK()).toString()));
            jwksServer.start();

            GatewayProperties properties = jwksProperties(
                    jwksServer.url("/.well-known/jwks.json").toString());
            String token = signedToken(signingKey);

            StepVerifier.create(new GatewayJwtDecoderFactory().create(properties).decode(token))
                    .assertNext(jwt -> assertValidClaims(jwt))
                    .verifyComplete();

            assertThat(jwksServer.getRequestCount()).isEqualTo(1);
        }
    }

    private static GatewayProperties jwksProperties(String jwksUri) {
        GatewayProperties properties = new GatewayProperties();
        GatewayProperties.Jwt jwt = properties.getSecurity().getJwt();
        jwt.setMode(GatewayProperties.JwtMode.JWKS);
        jwt.setSharedSecret(null);
        jwt.setIssuer("https://issuer.example");
        jwt.setJwkSetUri(jwksUri);
        jwt.setJwsAlgorithms(List.of("RS256"));
        jwt.setJwkSetConnectTimeout(Duration.ofSeconds(2));
        jwt.setJwkSetReadTimeout(Duration.ofSeconds(2));
        return properties;
    }

    private static String signedToken(RSAKey signingKey) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer("https://issuer.example")
                .subject("user-42")
                .claim("email", "user@example.com")
                .claim("roles", List.of("USER"))
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .build();
        SignedJWT token = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(signingKey.getKeyID())
                        .build(),
                claims);
        token.sign(new RSASSASigner(signingKey));
        return token.serialize();
    }

    private static void assertValidClaims(Jwt jwt) {
        assertThat(jwt.getSubject()).isEqualTo("user-42");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("USER");
    }
}
