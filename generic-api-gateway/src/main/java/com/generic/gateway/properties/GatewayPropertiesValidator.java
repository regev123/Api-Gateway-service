package com.generic.gateway.properties;

/**
 * Startup orchestrator for {@link GatewayProperties} validation. Delegates to focused
 * package-private validators; field-level Jakarta constraints are applied separately via
 * {@code @Validated}.
 */
final class GatewayPropertiesValidator {

    private GatewayPropertiesValidator() {}

    static void validate(GatewayProperties properties) {
        RoutePropertiesValidator.validate(properties);
        JwtPropertiesValidator.validate(properties);
        CorsPropertiesValidator.validate(properties);
        IdentityPropertiesValidator.validate(properties);
        InfrastructurePropertiesValidator.validate(properties);
    }
}
