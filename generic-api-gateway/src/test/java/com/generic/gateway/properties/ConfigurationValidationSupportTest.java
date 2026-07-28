package com.generic.gateway.properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

class ConfigurationValidationSupportTest {

    private static final String PROPERTY = "gateway.test.property";

    @Test
    void methodPathKeyUsesStableMethodNameFormat() {
        assertThat(ConfigurationValidationSupport.methodPathKey(HttpMethod.GET, "/api/example"))
                .isEqualTo("GET:/api/example");
    }

    @Test
    void methodPathKeyRejectsNullMethod() {
        assertThatThrownBy(() -> ConfigurationValidationSupport.methodPathKey(null, "/api/example"))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("method must not be null");
    }

    @Test
    void methodPathKeyRejectsNullPath() {
        assertThatThrownBy(() -> ConfigurationValidationSupport.methodPathKey(HttpMethod.GET, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("path must not be null");
    }

    @Test
    void requireCanonicalConfiguredValueAcceptsNonBlankValue() {
        ConfigurationValidationSupport.requireCanonicalConfiguredValue("auth-service", PROPERTY);
    }

    @Test
    void requireCanonicalConfiguredValueRejectsNull() {
        assertThatThrownBy(() -> ConfigurationValidationSupport.requireCanonicalConfiguredValue(null, PROPERTY))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " must be configured");
    }

    @Test
    void requireCanonicalConfiguredValueRejectsEmptyValue() {
        assertThatThrownBy(() -> ConfigurationValidationSupport.requireCanonicalConfiguredValue("", PROPERTY))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " must be configured");
    }

    @Test
    void requireCanonicalConfiguredValueRejectsUnicodeBlankValue() {
        assertThatThrownBy(() -> ConfigurationValidationSupport.requireCanonicalConfiguredValue("\u2003", PROPERTY))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " must be configured");
    }

    @Test
    void requireCanonicalConfiguredValueRejectsAsciiLeadingOrTrailingWhitespace() {
        assertThatThrownBy(() -> ConfigurationValidationSupport.requireCanonicalConfiguredValue(" auth-service", PROPERTY))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " must not contain leading or trailing whitespace");

        assertThatThrownBy(() -> ConfigurationValidationSupport.requireCanonicalConfiguredValue("auth-service ", PROPERTY))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " must not contain leading or trailing whitespace");
    }

    @Test
    void requireCanonicalConfiguredValueRejectsUnicodeLeadingOrTrailingWhitespace() {
        assertThatThrownBy(() -> ConfigurationValidationSupport.requireCanonicalConfiguredValue("\u2003auth-service", PROPERTY))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " must not contain leading or trailing whitespace");
    }

    @Test
    void requireHttpHeaderNameAcceptsValidTcharNames() {
        ConfigurationValidationSupport.requireHttpHeaderName("Content-Type", PROPERTY, false);
        ConfigurationValidationSupport.requireHttpHeaderName("X-Correlation-Id", PROPERTY, false);
        ConfigurationValidationSupport.requireHttpHeaderName("Authorization", PROPERTY, false);
    }

    @Test
    void requireHttpHeaderNameRejectsSpacesColonAndControlCharacters() {
        assertThatThrownBy(() -> ConfigurationValidationSupport.requireHttpHeaderName("Auth Header", PROPERTY, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " contains an invalid HTTP header name");

        assertThatThrownBy(() -> ConfigurationValidationSupport.requireHttpHeaderName("Auth:Header", PROPERTY, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " contains an invalid HTTP header name");

        assertThatThrownBy(() -> ConfigurationValidationSupport.requireHttpHeaderName("Auth\rHeader", PROPERTY, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " contains an invalid HTTP header name");
    }

    @Test
    void requireHttpHeaderNameRejectsUnicodeCharacters() {
        assertThatThrownBy(() -> ConfigurationValidationSupport.requireHttpHeaderName("X-Authé", PROPERTY, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " contains an invalid HTTP header name");
    }

    @Test
    void requireHttpHeaderNameAllowsStandaloneWildcardWhenEnabled() {
        ConfigurationValidationSupport.requireHttpHeaderName("*", PROPERTY, true);
    }

    @Test
    void requireHttpHeaderNameRejectsStandaloneWildcardWhenDisabled() {
        assertThatThrownBy(() -> ConfigurationValidationSupport.requireHttpHeaderName("*", PROPERTY, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " contains an invalid HTTP header name");
    }

    @Test
    void requireHttpHeaderNameRejectsPartialWildcardValuesInBothModes() {
        assertThatThrownBy(() -> ConfigurationValidationSupport.requireHttpHeaderName("X-*", PROPERTY, true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " contains an invalid HTTP header name");

        assertThatThrownBy(() -> ConfigurationValidationSupport.requireHttpHeaderName("*-Auth", PROPERTY, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " contains an invalid HTTP header name");
    }

    @Test
    void requireHttpHeaderNameRejectsNullAndEmptyValues() {
        assertThatThrownBy(() -> ConfigurationValidationSupport.requireHttpHeaderName(null, PROPERTY, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " must not contain null or blank header names");

        assertThatThrownBy(() -> ConfigurationValidationSupport.requireHttpHeaderName("", PROPERTY, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(PROPERTY + " must not contain null or blank header names");
    }

    @Test
    void requireHttpHeaderNameAcceptsSpecialTcharCharacters() {
        ConfigurationValidationSupport.requireHttpHeaderName("X-Auth!Token", PROPERTY, false);
    }
}
