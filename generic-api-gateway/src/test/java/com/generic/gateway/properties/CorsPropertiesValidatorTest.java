package com.generic.gateway.properties;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class CorsPropertiesValidatorTest {

    @Test
    void acceptsValidConfiguration() {
        GatewayProperties properties = validProperties();
        assertThatCode(() -> CorsPropertiesValidator.validate(properties)).doesNotThrowAnyException();
    }

    @Test
    void rejectsNullOriginElement() {
        GatewayProperties properties = validProperties();
        properties.getCors().setAllowedOrigins(java.util.Arrays.asList(null, "http://localhost:3000"));

        assertThatThrownBy(() -> CorsPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.cors.allowed-origins must not contain null or blank values");
    }

    @Test
    void rejectsInvalidOriginUriSyntax() {
        GatewayProperties properties = validProperties();
        properties.getCors().setAllowedOrigins(List.of("http://[broken"));

        assertThatThrownBy(() -> CorsPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.cors.allowed-origins must contain valid absolute HTTP or HTTPS origins");
    }

    @Test
    void rejectsOriginWithoutHost() {
        GatewayProperties properties = validProperties();
        properties.getCors().setAllowedOrigins(List.of("http:///path"));

        assertThatThrownBy(() -> CorsPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.cors.allowed-origins must contain valid absolute HTTP or HTTPS origins");
    }

    @Test
    void rejectsOriginWithQueryString() {
        GatewayProperties properties = validProperties();
        properties.getCors().setAllowedOrigins(List.of("http://localhost:3000?tab=1"));

        assertThatThrownBy(() -> CorsPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.cors.allowed-origins must not contain a path, query or fragment");
    }

    @Test
    void rejectsNullMethodElement() {
        GatewayProperties properties = validProperties();
        properties.getCors().setAllowedMethods(java.util.Arrays.asList("GET", null));

        assertThatThrownBy(() -> CorsPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.cors.allowed-methods must not contain null or blank values");
    }

    @Test
    void rejectsBlankOriginElement() {
        GatewayProperties properties = validProperties();
        properties.getCors().setAllowedOrigins(List.of("\u2003"));

        assertThatThrownBy(() -> CorsPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.cors.allowed-origins must not contain leading or trailing whitespace");
    }

    @Test
    void rejectsDuplicateWildcardOrigin() {
        GatewayProperties properties = validProperties();
        properties.getCors().setAllowedOrigins(List.of("*", "*"));

        assertThatThrownBy(() -> CorsPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.cors.allowed-origins must not contain duplicates");
    }

    @Test
    void rejectsOriginPortOutOfRange() {
        GatewayProperties properties = validProperties();
        properties.getCors().setAllowedOrigins(List.of("http://localhost:70000"));

        assertThatThrownBy(() -> CorsPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.cors.allowed-origins contains an invalid origin port");
    }

    @Test
    void rejectsOriginWithTrailingColonAuthority() {
        GatewayProperties properties = validProperties();
        properties.getCors().setAllowedOrigins(List.of("http://localhost:"));

        assertThatThrownBy(() -> CorsPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.cors.allowed-origins contains an invalid origin port");
    }

    @Test
    void rejectsNullMethodElement() {
        GatewayProperties properties = validProperties();
        properties.getCors().setAllowedMethods(java.util.Arrays.asList("GET", null));

        assertThatThrownBy(() -> CorsPropertiesValidator.validate(properties))
                .hasMessageContaining("gateway.cors.allowed-methods must not contain null or blank values");
    }

    private static GatewayProperties validProperties() {
        GatewayProperties properties = new GatewayProperties();
        properties.getCors().setAllowedOrigins(List.of("http://localhost:3000"));
        properties.getCors().setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        properties.getCors().setAllowedHeaders(List.of("Content-Type"));
        properties.getCors().setExposedHeaders(List.of("X-Correlation-Id"));
        return properties;
    }
}
