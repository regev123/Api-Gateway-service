package com.generic.gateway.security;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;

/**
 * Approved HMAC algorithms for {@link com.generic.gateway.properties.GatewayProperties.JwtMode#HMAC}.
 */
public enum JwtHmacAlgorithm {

    HS256(MacAlgorithm.HS256, "HmacSHA256", 32),
    HS384(MacAlgorithm.HS384, "HmacSHA384", 48),
    HS512(MacAlgorithm.HS512, "HmacSHA512", 64);

    private final MacAlgorithm macAlgorithm;
    private final String jcaName;
    private final int minimumSecretBytes;

    JwtHmacAlgorithm(MacAlgorithm macAlgorithm, String jcaName, int minimumSecretBytes) {
        this.macAlgorithm = macAlgorithm;
        this.jcaName = jcaName;
        this.minimumSecretBytes = minimumSecretBytes;
    }

    public MacAlgorithm macAlgorithm() {
        return macAlgorithm;
    }

    public String jcaName() {
        return jcaName;
    }

    public int minimumSecretBytes() {
        return minimumSecretBytes;
    }
}
