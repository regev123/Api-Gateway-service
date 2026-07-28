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
    void rejectsSurroundingWhitespaceWithoutNormalizing() {
        assertThatThrownBy(() -> JwsSignatureAlgorithmSupport.requireSupportedAlgorithm(
                        " RS256 ", "gateway.security.jwt.jws-algorithms"))
                .hasMessageContaining("gateway.security.jwt.jws-algorithms")
                .hasMessageContaining("leading or trailing whitespace");
    }
}
