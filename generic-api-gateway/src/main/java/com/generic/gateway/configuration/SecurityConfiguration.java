package com.generic.gateway.configuration;

import com.generic.gateway.properties.GatewayProperties;
import com.generic.gateway.security.GatewayAccessDeniedHandler;
import com.generic.gateway.security.GatewayAuthenticationEntryPoint;
import com.generic.gateway.security.GatewayJwtDecoderFactory;
import com.generic.gateway.security.JwtAuthenticationConverter;
import com.generic.gateway.security.RouteAuthorizationManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;

/**
 * Reactive resource-server security. Route authorization is enforced by {@link RouteAuthorizationManager};
 * method-security annotations are not used.
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

    @Bean
    SecurityWebFilterChain springSecurityFilterChain(
            ServerHttpSecurity http,
            RouteAuthorizationManager routeAuthorizationManager,
            GatewayAuthenticationEntryPoint authenticationEntryPoint,
            GatewayAccessDeniedHandler accessDeniedHandler,
            JwtAuthenticationConverter jwtAuthenticationConverter) {
        return http
                // API clients authenticate with Bearer tokens only; the Auth Service does not issue session cookies.
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .requestCache(ServerHttpSecurity.RequestCacheSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .authorizeExchange(exchange -> exchange
                        .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .anyExchange().access(routeAuthorizationManager))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)))
                .build();
    }

    @Bean
    ReactiveJwtDecoder reactiveJwtDecoder(
            GatewayJwtDecoderFactory jwtDecoderFactory,
            GatewayProperties gatewayProperties) {
        return jwtDecoderFactory.create(gatewayProperties);
    }
}
