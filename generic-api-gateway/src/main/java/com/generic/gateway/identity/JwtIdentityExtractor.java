package com.generic.gateway.identity;

import com.generic.gateway.properties.GatewayProperties;
import com.generic.gateway.security.JwtClaimNames;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Extracts configured user ID, optional email, and roles claims from an authenticated JWT,
 * creates an immutable {@link AuthenticatedIdentity}, and converts trusted roles to Spring Security
 * {@link GrantedAuthority} values.
 */
@Component
@RequiredArgsConstructor
public class JwtIdentityExtractor {

    private final GatewayProperties gatewayProperties;

    public AuthenticatedIdentity extract(Jwt jwt) {
        Objects.requireNonNull(jwt, "jwt must not be null");
        GatewayProperties.Claims claims = gatewayProperties.getSecurity().getClaims();
        String userId = readUserId(jwt, claims);
        String email = readEmail(jwt, claims);
        List<String> roles = JwtRolesClaim.readRoles(jwt.getClaims().get(claims.getRoles()));
        return new AuthenticatedIdentity(userId, email, roles);
    }

    public List<GrantedAuthority> extractAuthorities(Jwt jwt) {
        return toAuthorities(extract(jwt));
    }

    public List<GrantedAuthority> toAuthorities(AuthenticatedIdentity identity) {
        Objects.requireNonNull(identity, "identity must not be null");
        return identity.roles().stream()
                .<GrantedAuthority>map(SimpleGrantedAuthority::new)
                .toList();
    }

    private String readUserId(Jwt jwt, GatewayProperties.Claims claims) {
        if (JwtClaimNames.SUBJECT.equals(claims.getUserId())) {
            return jwt.getSubject();
        }
        return jwt.getClaimAsString(claims.getUserId());
    }

    private String readEmail(Jwt jwt, GatewayProperties.Claims claims) {
        if (!StringUtils.hasText(claims.getEmail())) {
            return null;
        }
        return jwt.getClaimAsString(claims.getEmail());
    }
}
