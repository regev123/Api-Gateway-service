package com.generic.gateway.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.http.HttpHeaderLists;
import com.generic.gateway.http.HttpHeaderNames;
import com.generic.gateway.properties.GatewayProperties;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.web.cors.CorsConfiguration;

class GatewayCorsConfigurationTest {

    @Test
    void buildsCorsConfigurationWithMandatoryHeaders() {
        GatewayProperties.Cors cors = new GatewayProperties.Cors();
        cors.setAllowedHeaders(List.of("Content-Type"));
        cors.setExposedHeaders(List.of("Content-Type"));

        CorsConfiguration configuration = GatewayCorsConfiguration.toCorsConfiguration(cors);

        assertThat(configuration.getAllowedHeaders())
                .containsExactly("Content-Type", HttpHeaders.AUTHORIZATION);
        assertThat(configuration.getExposedHeaders())
                .containsExactly("Content-Type", HttpHeaderNames.CORRELATION_ID);
    }

    @Test
    void doesNotMutateConfiguredLists() {
        List<String> configuredHeaders = new ArrayList<>(List.of("authorization", "Authorization", "Content-Type"));
        GatewayProperties.Cors cors = new GatewayProperties.Cors();
        cors.setAllowedHeaders(configuredHeaders);
        cors.setExposedHeaders(new ArrayList<>(List.of("Content-Type")));

        GatewayCorsConfiguration.toCorsConfiguration(cors);

        assertThat(configuredHeaders).containsExactly("authorization", "Authorization", "Content-Type");
    }

    @Test
    void preservesConfiguredOriginsMethodsAndCredentials() {
        GatewayProperties.Cors cors = new GatewayProperties.Cors();
        cors.setAllowedOrigins(List.of("https://app.example.com"));
        cors.setAllowedMethods(List.of("GET", "POST"));
        cors.setAllowedHeaders(List.of("Content-Type"));
        cors.setExposedHeaders(List.of("Content-Type"));
        cors.setAllowCredentials(true);

        CorsConfiguration configuration = GatewayCorsConfiguration.toCorsConfiguration(cors);

        assertThat(configuration.getAllowedOrigins()).containsExactly("https://app.example.com");
        assertThat(configuration.getAllowedMethods()).containsExactly("GET", "POST");
        assertThat(configuration.getAllowCredentials()).isTrue();
        assertThat(configuration.getAllowedHeaders()).contains(HttpHeaders.AUTHORIZATION);
        assertThat(configuration.getExposedHeaders()).contains(HttpHeaderNames.CORRELATION_ID);
    }

    @Test
    void ensurePresentAppendsMandatoryHeaderWhenMissing() {
        assertThat(HttpHeaderLists.ensurePresent(List.of("Content-Type"), HttpHeaders.AUTHORIZATION))
                .containsExactly("Content-Type", HttpHeaders.AUTHORIZATION);
    }

    @Test
    void ensurePresentKeepsFirstSpellingAndRemovesCaseInsensitiveDuplicates() {
        assertThat(HttpHeaderLists.ensurePresent(
                        List.of("authorization", "Authorization", "Content-Type"),
                        HttpHeaders.AUTHORIZATION))
                .containsExactly("authorization", "Content-Type");
    }

    @Test
    void ensurePresentDoesNotMutateConfiguredList() {
        List<String> configuredHeaders = new ArrayList<>(List.of("Content-Type"));

        List<String> result = HttpHeaderLists.ensurePresent(configuredHeaders, HttpHeaders.AUTHORIZATION);

        assertThat(configuredHeaders).containsExactly("Content-Type");
        assertThat(result).containsExactly("Content-Type", HttpHeaders.AUTHORIZATION);
    }

    @Test
    void ensurePresentReturnsImmutableList() {
        List<String> result = HttpHeaderLists.ensurePresent(List.of("Content-Type"), HttpHeaders.AUTHORIZATION);

        assertThat(result).isUnmodifiable();
    }
}
