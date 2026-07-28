package com.generic.gateway.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class JwsSignatureAlgorithmSupportTest {

    @Test
    void acceptsSupportedAsymmetricAlgorithm() {
        assertThatCode(() -> JwsSignatureAlgorithmSupport.requireSupportedAlgorithm(
                        "RS256", "gateway.security.jwt.jws-algorithms"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsUnknownAlgorithm() {
        assertThatThrownBy(() -> JwsSignatureAlgorithmSupport.requireSupportedAlgorithm(
                        "UNKNOWN", "gateway.security.jwt.jws-algorithms"))
                .hasMessageContaining("gateway.security.jwt.jws-algorithms")
                .hasMessageContaining("unsupported signature algorithm");
    }

    @Test
    void rejectsBlankAlgorithm() {
        assertThatThrownBy(() -> JwsSignatureAlgorithmSupport.requireSupportedAlgorithm(
                        " ", "gateway.security.jwt.jws-algorithms"))
                .hasMessageContaining("must not contain blank values");
    }

    @Test
    void rejectsNoneAlgorithm() {
        assertThatThrownBy(() -> JwsSignatureAlgorithmSupport.requireSupportedAlgorithm(
                        "none", "gateway.security.jwt.jws-algorithms"))
                .hasMessageContaining("must not contain the 'none' algorithm");
    }

    @Test
    void rejectsHmacAlgorithmInJwksMode() {
        assertThatThrownBy(() -> JwsSignatureAlgorithmSupport.requireSupportedAlgorithm(
                        "HS256", "gateway.security.jwt.jws-algorithms"))
                .hasMessageContaining("must not contain HMAC algorithms in JWKS mode");
    }
}
