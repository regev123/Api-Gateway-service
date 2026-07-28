package com.generic.gateway.security;

import com.generic.gateway.identity.JwtIdentityExtractor;
import com.generic.gateway.properties.GatewayProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationConverter implements Converter<Jwt, Mono<AbstractAuthenticationToken>> {

    private final JwtIdentityExtractor jwtIdentityExtractor;

    @Override
    public Mono<AbstractAuthenticationToken> convert(Jwt jwt) {
        var identity = jwtIdentityExtractor.extract(jwt);
        return Mono.just(new JwtAuthenticationToken(
                jwt,
                jwtIdentityExtractor.toAuthorities(identity),
                identity.userId()));
    }
}
