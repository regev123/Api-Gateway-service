package com.generic.gateway.configuration;

import com.generic.gateway.http.HttpHeaderLists;
import com.generic.gateway.http.HttpHeaderNames;
import com.generic.gateway.properties.GatewayProperties;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

/**
 * Single source of gateway CORS configuration via {@link CorsWebFilter}.
 * <p>
 * {@link HttpHeaders#AUTHORIZATION} is always accepted as a CORS request header.
 * {@link HttpHeaderNames#CORRELATION_ID} is always exposed to browser clients.
 */
@Configuration(proxyBeanMethods = false)
public class GatewayCorsConfiguration {

    @Bean
    CorsWebFilter corsWebFilter(GatewayProperties gatewayProperties) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", toCorsConfiguration(gatewayProperties.getCors()));
        return new CorsWebFilter(source);
    }

    static CorsConfiguration toCorsConfiguration(GatewayProperties.Cors cors) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.copyOf(cors.getAllowedOrigins()));
        configuration.setAllowedMethods(List.copyOf(cors.getAllowedMethods()));
        configuration.setAllowedHeaders(
                HttpHeaderLists.ensurePresent(cors.getAllowedHeaders(), HttpHeaders.AUTHORIZATION));
        configuration.setExposedHeaders(
                HttpHeaderLists.ensurePresent(cors.getExposedHeaders(), HttpHeaderNames.CORRELATION_ID));
        configuration.setAllowCredentials(cors.isAllowCredentials());
        return configuration;
    }
}
