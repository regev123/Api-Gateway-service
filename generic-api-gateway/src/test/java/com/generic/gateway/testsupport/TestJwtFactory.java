package com.generic.gateway.testsupport;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jose.util.Base64URL;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

public final class TestJwtFactory {

    private TestJwtFactory() {}

    public static String token(
            String secret,
            String issuer,
            String subject,
            String email,
            List<String> roles,
            Instant issuedAt,
            Instant expiresAt,
            List<String> audience,
            String tokenType) {
        return token(secret, issuer, subject, email, roles, issuedAt, expiresAt, audience, tokenType, JWSAlgorithm.HS256);
    }

    public static String token(
            String secret,
            String issuer,
            String subject,
            String email,
            List<String> roles,
            Instant issuedAt,
            Instant expiresAt,
            List<String> audience,
            String tokenType,
            JWSAlgorithm algorithm) {
        try {
            JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
                    .issuer(issuer)
                    .subject(subject)
                    .issueTime(Date.from(issuedAt))
                    .expirationTime(Date.from(expiresAt))
                    .claim("email", email);

            if (roles != null) {
                builder.claim("roles", roles);
            }

            if (audience != null && !audience.isEmpty()) {
                if (audience.size() == 1) {
                    builder.audience(audience.get(0));
                } else {
                    builder.audience(audience);
                }
            }
            if (tokenType != null) {
                builder.claim("token_type", tokenType);
            }

            SignedJWT jwt = new SignedJWT(new JWSHeader(algorithm), builder.build());
            OctetSequenceKey signingKey = new OctetSequenceKey.Builder(secret.getBytes(StandardCharsets.UTF_8))
                    .algorithm(algorithm)
                    .build();
            jwt.sign(new MACSigner(signingKey));
            return jwt.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static String tokenWithHeaderType(
            String secret,
            String issuer,
            String subject,
            String email,
            List<String> roles,
            Instant issuedAt,
            Instant expiresAt,
            String headerType) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(issuer)
                    .subject(subject)
                    .issueTime(Date.from(issuedAt))
                    .expirationTime(Date.from(expiresAt))
                    .claim("email", email)
                    .claim("roles", roles)
                    .build();

            SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.HS256).type(new JOSEObjectType(headerType)).build(),
                    claims);
            jwt.sign(new MACSigner(secret.getBytes()));
            return jwt.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static String validUserToken(String secret, String issuer) {
        Instant now = Instant.now();
        return token(secret, issuer, UUID.randomUUID().toString(), "user@example.com",
                List.of("USER"), now, now.plusSeconds(300), List.of("gateway"), null);
    }

    public static String withHeaderAlgorithm(String token, JWSAlgorithm algorithm) {
        try {
            SignedJWT signedJwt = SignedJWT.parse(token);
            String headerJson = "{\"alg\":\"" + algorithm.getName() + "\",\"typ\":\"JWT\"}";
            String payload = signedJwt.getPayload().toString();
            return Base64URL.encode(headerJson) + "." + Base64URL.encode(payload) + "." + signedJwt.getSignature();
        } catch (java.text.ParseException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
