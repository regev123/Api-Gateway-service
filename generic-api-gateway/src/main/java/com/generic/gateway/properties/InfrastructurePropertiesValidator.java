package com.generic.gateway.properties;

import com.generic.gateway.ratelimit.TrustedProxyCidrSupport;
import java.util.List;

/**
 * Validates infrastructure configuration that is not route-, JWT-, CORS- or identity-specific:
 * resilience cross-field rules and trusted-proxy CIDRs.
 * <p>
 * Simple field constraints such as {@code @PositiveDuration}, {@code @Min} and {@code @NotNull}
 * are enforced by Jakarta Bean Validation on {@link GatewayProperties}.
 */
final class InfrastructurePropertiesValidator {

    private InfrastructurePropertiesValidator() {}

    static void validate(GatewayProperties properties) {
        validateResilience(properties);
        validateTrustedProxy(properties);
    }

    private static void validateResilience(GatewayProperties properties) {
        GatewayProperties.Resilience resilience = properties.getResilience();
        if (resilience.getCircuitBreakerMinimumNumberOfCalls() > resilience.getCircuitBreakerSlidingWindowSize()) {
            throw new IllegalStateException(
                    "gateway.resilience.circuit-breaker-minimum-number-of-calls must be less than or equal to "
                            + "gateway.resilience.circuit-breaker-sliding-window-size");
        }
    }

    private static void validateTrustedProxy(GatewayProperties properties) {
        List<String> trustedCidrs = properties.getTrustedProxy().getTrustedCidrs();
        for (String cidr : trustedCidrs) {
            TrustedProxyCidrSupport.requireValidCidr(cidr, "gateway.trusted-proxy.trusted-cidrs");
        }
    }
}
