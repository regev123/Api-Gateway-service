package com.generic.gateway.security;

import java.util.Locale;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

/**
 * Allowlist for JWKS signature algorithms supported by the gateway JWT decoder.
 */
public final class JwsSignatureAlgorithmSupport {

    private JwsSignatureAlgorithmSupport() {}

    public static void requireSupportedAlgorithm(String algorithm, String property) {
        if (algorithm == null || algorithm.isBlank()) {
            throw new IllegalStateException(property + " must not contain blank values");
        }
        if (!algorithm.equals(algorithm.trim())) {
            throw new IllegalStateException(
                    property + " must not contain leading or trailing whitespace");
        }
        if ("none".equalsIgnoreCase(algorithm)) {
            throw new IllegalStateException(property + " must not contain the 'none' algorithm");
        }
        if (algorithm.toUpperCase(Locale.ROOT).startsWith("HS")) {
            throw new IllegalStateException(
                    property + " must not contain HMAC algorithms in JWKS mode");
        }
        try {
            SignatureAlgorithm parsed = SignatureAlgorithm.from(algorithm);
            if (parsed == null) {
                throw new IllegalArgumentException("unsupported");
            }
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(property + " contains an unsupported signature algorithm");
        }
    }
}
