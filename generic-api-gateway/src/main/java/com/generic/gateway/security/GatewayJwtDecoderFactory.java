package com.generic.gateway.security;

import com.generic.gateway.properties.GatewayProperties;
import io.netty.channel.ChannelOption;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

@Component
public class GatewayJwtDecoderFactory {

    public ReactiveJwtDecoder create(GatewayProperties gatewayProperties) {
        GatewayProperties.Jwt jwt = gatewayProperties.getSecurity().getJwt();
        NimbusReactiveJwtDecoder decoder = switch (jwt.getMode()) {
            case HMAC -> createHmacDecoder(jwt);
            case JWKS -> createJwksDecoder(jwt);
        };
        decoder.setJwtValidator(buildValidator(gatewayProperties));
        return decoder;
    }

    private static NimbusReactiveJwtDecoder createHmacDecoder(GatewayProperties.Jwt jwt) {
        JwtHmacAlgorithm algorithm = jwt.getHmacAlgorithm();
        SecretKey key = new SecretKeySpec(jwt.getSharedSecret().getBytes(StandardCharsets.UTF_8), algorithm.jcaName());
        return NimbusReactiveJwtDecoder.withSecretKey(key)
                .macAlgorithm(algorithm.macAlgorithm())
                .build();
    }

    private static NimbusReactiveJwtDecoder createJwksDecoder(GatewayProperties.Jwt jwt) {
        HttpClient httpClient = HttpClient.create()
                .responseTimeout(jwt.getJwkSetReadTimeout())
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, Math.toIntExact(jwt.getJwkSetConnectTimeout().toMillis()));

        WebClient webClient = WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();

        NimbusReactiveJwtDecoder.JwkSetUriReactiveJwtDecoderBuilder builder =
                NimbusReactiveJwtDecoder.withJwkSetUri(jwt.getJwkSetUri())
                        .webClient(webClient);

        Set<SignatureAlgorithm> algorithms = jwt.getJwsAlgorithms().stream()
                .map(algorithm -> {
                    SignatureAlgorithm parsed = SignatureAlgorithm.from(algorithm);
                    if (parsed == null) {
                        throw new IllegalStateException(
                                "gateway.security.jwt.jws-algorithms contains an unsupported signature algorithm");
                    }
                    return parsed;
                })
                .collect(Collectors.toUnmodifiableSet());
        if (!algorithms.isEmpty()) {
            builder.jwsAlgorithms(allowedAlgorithms -> {
                allowedAlgorithms.clear();
                allowedAlgorithms.addAll(algorithms);
            });
        }
        return builder.build();
    }

    private static OAuth2TokenValidator<Jwt> buildValidator(GatewayProperties gatewayProperties) {
        GatewayProperties.Jwt jwt = gatewayProperties.getSecurity().getJwt();
        GatewayProperties.Claims claims = gatewayProperties.getSecurity().getClaims();
        TokenTypeLocation tokenTypeLocation = jwt.getTokenTypeLocation();

        List<OAuth2TokenValidator<Jwt>> validators = new ArrayList<>();
        validators.add(GatewayJwtValidators.issuerValidator(jwt.getIssuer()));

        if (jwt.getAudiences() != null && !jwt.getAudiences().isEmpty()) {
            validators.add(GatewayJwtValidators.audienceValidator(jwt.getAudiences()));
        }

        if (tokenTypeLocation != TokenTypeLocation.NONE && StringUtils.hasText(jwt.getRequiredTokenType())) {
            validators.add(GatewayJwtValidators.tokenTypeValidator(jwt, tokenTypeLocation, jwt.getRequiredTokenType()));
        }

        validators.add(GatewayJwtValidators.requiredClaimsValidator(claims));
        return new DelegatingOAuth2TokenValidator<>(validators);
    }
}
