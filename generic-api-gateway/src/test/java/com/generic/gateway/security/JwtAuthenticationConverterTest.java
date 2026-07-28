package com.generic.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.generic.gateway.identity.JwtIdentityExtractor;
import com.generic.gateway.properties.GatewayProperties;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;

class JwtAuthenticationConverterTest {

    private JwtAuthenticationConverter converter;

    @BeforeEach
    void setUp() {
        GatewayProperties gatewayProperties = new GatewayProperties();
        converter = new JwtAuthenticationConverter(new JwtIdentityExtractor(gatewayProperties));
    }

    @Test
    void mapsStringRoleArrayToAuthoritiesWithoutRolePrefix() {
        Jwt jwt = new Jwt(
                "token",
                Instant.now(),
                Instant.now().plusSeconds(60),
                Map.of("alg", "HS256"),
                Map.of("sub", "user-1", "roles", List.of("USER", "AUTH_ADMIN", "order:read", "service.role")));

        AbstractAuthenticationToken authentication = converter.convert(jwt).block();

        assertThat(authentication).isNotNull();
        assertThat(authentication.getAuthorities())
                .extracting(authority -> authority.getAuthority())
                .containsExactly("USER", "AUTH_ADMIN", "order:read", "service.role");
        assertThat(authentication.getAuthorities())
                .extracting(authority -> authority.getAuthority())
                .noneMatch(role -> role.startsWith("ROLE_"));
    }

    @Test
    void emptyRolesYieldNoAuthorities() {
        Jwt jwt = new Jwt(
                "token",
                Instant.now(),
                Instant.now().plusSeconds(60),
                Map.of("alg", "HS256"),
                Map.of("sub", "user-1", "roles", List.of()));

        AbstractAuthenticationToken authentication = converter.convert(jwt).block();

        assertThat(authentication).isNotNull();
        assertThat(authentication.getAuthorities()).isEmpty();
    }

    @Test
    void malformedNonListRolesClaimFailsClosed() {
        Jwt jwt = new Jwt(
                "token",
                Instant.now(),
                Instant.now().plusSeconds(60),
                Map.of("alg", "HS256"),
                Map.of("sub", "user-1", "roles", "USER"));

        assertThatThrownBy(() -> converter.convert(jwt).block())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid roles claim");
    }

    @Test
    void blankRoleValuesFailClosed() {
        Jwt jwt = new Jwt(
                "token",
                Instant.now(),
                Instant.now().plusSeconds(60),
                Map.of("alg", "HS256"),
                Map.of("sub", "user-1", "roles", List.of("USER", "  ")));

        assertThatThrownBy(() -> converter.convert(jwt).block())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid roles claim");
    }
}
