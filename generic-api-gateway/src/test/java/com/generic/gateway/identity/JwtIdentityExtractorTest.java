package com.generic.gateway.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.generic.gateway.properties.GatewayProperties;
import com.generic.gateway.security.JwtClaimNames;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class JwtIdentityExtractorTest {

    private GatewayProperties gatewayProperties;
    private JwtIdentityExtractor extractor;

    @BeforeEach
    void setUp() {
        gatewayProperties = new GatewayProperties();
        extractor = new JwtIdentityExtractor(gatewayProperties);
    }

    @Test
    void extractsStandardSubUserId() {
        Jwt jwt = jwtWithClaims(Map.of("sub", "user-1", "roles", List.of("USER")));

        AuthenticatedIdentity identity = extractor.extract(jwt);

        assertThat(identity.userId()).isEqualTo("user-1");
    }

    @Test
    void extractsCustomUserIdClaim() {
        gatewayProperties.getSecurity().getClaims().setUserId("user_id");
        Jwt jwt = jwtWithClaims(Map.of("user_id", "custom-user-1", "roles", List.of("USER")));

        AuthenticatedIdentity identity = extractor.extract(jwt);

        assertThat(identity.userId()).isEqualTo("custom-user-1");
    }

    @Test
    void extractsConfiguredEmailClaim() {
        Jwt jwt = jwtWithClaims(Map.of(
                "sub", "user-1",
                "email", "user@example.com",
                "roles", List.of("USER")));

        AuthenticatedIdentity identity = extractor.extract(jwt);

        assertThat(identity.email()).isEqualTo("user@example.com");
    }

    @Test
    void blankEmailClaimConfigurationOmitsEmail() {
        gatewayProperties.getSecurity().getClaims().setEmail("   ");
        Jwt jwt = jwtWithClaims(Map.of(
                "sub", "user-1",
                JwtClaimNames.EMAIL, "user@example.com",
                "roles", List.of("USER")));

        AuthenticatedIdentity identity = extractor.extract(jwt);

        assertThat(identity.email()).isNull();
    }

    @Test
    void emptyEmailClaimConfigurationOmitsEmail() {
        gatewayProperties.getSecurity().getClaims().setEmail("");
        Jwt jwt = jwtWithClaims(Map.of(
                "sub", "user-1",
                JwtClaimNames.EMAIL, "user@example.com",
                "roles", List.of("USER")));

        AuthenticatedIdentity identity = extractor.extract(jwt);

        assertThat(identity.email()).isNull();
    }

    @Test
    void extractsDocumentedAuthServiceClaimsContract() {
        Jwt jwt = jwtWithClaims(Map.of(
                "sub", "user-1",
                "email", "user@example.com",
                "roles", List.of("USER", "AUTH_ADMIN")));

        AuthenticatedIdentity identity = extractor.extract(jwt);

        assertThat(identity.userId()).isEqualTo("user-1");
        assertThat(identity.email()).isEqualTo("user@example.com");
        assertThat(identity.roles()).containsExactly("USER", "AUTH_ADMIN");
    }

    @Test
    void extractAuthoritiesMapsRolesToGrantedAuthoritiesWithoutRolePrefix() {
        Jwt jwt = jwtWithClaims(Map.of("sub", "user-1", "roles", List.of("AUTH_ADMIN", "USER")));

        List<GrantedAuthority> authorities = extractor.extractAuthorities(jwt);

        assertThat(authorities).extracting(GrantedAuthority::getAuthority).containsExactly("AUTH_ADMIN", "USER");
        assertThat(authorities).extracting(GrantedAuthority::getAuthority).noneMatch(role -> role.startsWith("ROLE_"));
    }

    @Test
    void toAuthoritiesConvertsTrustedIdentityRoles() {
        AuthenticatedIdentity identity =
                new AuthenticatedIdentity("user-1", "user@example.com", List.of("USER", "AUTH_ADMIN"));

        List<GrantedAuthority> authorities = extractor.toAuthorities(identity);

        assertThat(authorities).extracting(GrantedAuthority::getAuthority).containsExactly("USER", "AUTH_ADMIN");
    }

    @Test
    void extractAuthoritiesUsesSameParsedRoleListAsIdentity() {
        Jwt jwt = jwtWithClaims(Map.of("sub", "user-1", "roles", List.of("USER", "AUTH_ADMIN", "USER")));

        AuthenticatedIdentity identity = extractor.extract(jwt);

        assertThat(extractor.extractAuthorities(jwt))
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyElementsOf(identity.roles());
    }

    @Test
    void jwtClaimAuthoritiesAndTrustedHeaderUseSameRoleStrings() {
        List<String> roles = List.of("USER", "AUTH_ADMIN", "order:read", "service.role");
        Jwt jwt = jwtWithClaims(Map.of("sub", "user-1", "roles", roles));

        AuthenticatedIdentity identity = extractor.extract(jwt);
        List<String> authorities = extractor.extractAuthorities(jwt).stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        assertThat(identity.roles()).containsExactlyElementsOf(roles);
        assertThat(authorities).containsExactlyElementsOf(roles);
        assertThat(TrustedIdentityHeaders.formatRolesHeader(identity.roles()))
                .isEqualTo("USER,AUTH_ADMIN,order:read,service.role");
        assertThat(authorities).noneMatch(role -> role.startsWith("ROLE_"));
    }

    @Test
    void extractRejectsNullJwt() {
        assertThatThrownBy(() -> extractor.extract(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("jwt must not be null");
    }

    @Test
    void extractAuthoritiesRejectsNullJwt() {
        assertThatThrownBy(() -> extractor.extractAuthorities(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("jwt must not be null");
    }

    @Test
    void toAuthoritiesRejectsNullIdentity() {
        assertThatThrownBy(() -> extractor.toAuthorities(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("identity must not be null");
    }

    private static Jwt jwtWithClaims(Map<String, Object> claims) {
        return new Jwt(
                "token",
                Instant.now(),
                Instant.now().plusSeconds(60),
                Map.of("alg", "HS256"),
                claims);
    }
}
