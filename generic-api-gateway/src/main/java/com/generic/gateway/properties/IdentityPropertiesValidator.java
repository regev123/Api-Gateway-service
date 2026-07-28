package com.generic.gateway.properties;

import com.generic.gateway.http.HttpHeaderNames;
import com.generic.gateway.identity.TrustedIdentityHeaders;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpHeaders;

/**
 * Validates identity propagation configuration, including internal header names and reserved headers.
 */
final class IdentityPropertiesValidator {

    private IdentityPropertiesValidator() {}

    static void validate(GatewayProperties properties) {
        List<String> internalHeaders = properties.getIdentity().getInternalHeaders();
        Set<String> normalizedHeaders = new HashSet<>();
        for (String header : internalHeaders) {
            ConfigurationValidationSupport.requireHttpHeaderName(
                    header,
                    "gateway.identity.internal-headers",
                    false);
            String normalized = header.toLowerCase(Locale.ROOT);
            if (!normalizedHeaders.add(normalized)) {
                throw new IllegalStateException(
                        "gateway.identity.internal-headers must not contain duplicate header names");
            }
            if (HttpHeaders.AUTHORIZATION.equalsIgnoreCase(header)) {
                throw new IllegalStateException(
                        "gateway.identity.internal-headers must not contain Authorization; "
                                + "use gateway.identity.forward-authorization-header instead");
            }
            for (String sanitizedHeader : TrustedIdentityHeaders.SANITIZED_HEADERS) {
                if (sanitizedHeader.equalsIgnoreCase(header)) {
                    throw new IllegalStateException(
                            "gateway.identity.internal-headers must not contain " + sanitizedHeader);
                }
            }
            if (HttpHeaderNames.CORRELATION_ID.equalsIgnoreCase(header)) {
                throw new IllegalStateException(
                        "gateway.identity.internal-headers must not contain "
                                + HttpHeaderNames.CORRELATION_ID);
            }
        }
    }
}
