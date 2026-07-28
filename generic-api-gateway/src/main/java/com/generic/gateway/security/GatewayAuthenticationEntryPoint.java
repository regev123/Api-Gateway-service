package com.generic.gateway.security;

import com.generic.gateway.exception.CommonErrorCodes;
import com.generic.gateway.exception.CommonErrorMessages;
import com.generic.gateway.exception.GatewayErrorResponseWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class GatewayAuthenticationEntryPoint implements ServerAuthenticationEntryPoint {

    private final GatewayErrorResponseWriter errorResponseWriter;

    @Override
    public Mono<Void> commence(ServerWebExchange exchange, AuthenticationException ex) {
        return errorResponseWriter.write(
                exchange,
                HttpStatus.UNAUTHORIZED,
                CommonErrorCodes.UNAUTHORIZED,
                CommonErrorMessages.AUTHENTICATION_REQUIRED);
    }
}
