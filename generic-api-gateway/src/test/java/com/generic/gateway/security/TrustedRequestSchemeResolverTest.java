package com.generic.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.properties.GatewayProperties;
import com.generic.gateway.ratelimit.ClientIpResolver;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

class TrustedRequestSchemeResolverTest {

    private GatewayProperties gatewayProperties;
    private TrustedRequestSchemeResolver resolver;

    @BeforeEach
    void setUp() {
        gatewayProperties = new GatewayProperties();
        resolver = new TrustedRequestSchemeResolver(new ClientIpResolver(gatewayProperties));
    }

    @Test
    void directHttpsRequestIsSecure() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.method(
                                HttpMethod.GET,
                                URI.create("https://gateway.example.com/api/example/resource"))
                        .build());

        assertThat(resolver.isSecure(exchange)).isTrue();
    }

    @Test
    void localHttpRequestIsNotSecure() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource").build());

        assertThat(resolver.isSecure(exchange)).isFalse();
    }

    @Test
    void trustedForwardedHttpsIsSecure() {
        gatewayProperties.getTrustedProxy().setTrustedCidrs(List.of("127.0.0.1"));
        resolver = new TrustedRequestSchemeResolver(new ClientIpResolver(gatewayProperties));
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header("X-Forwarded-Proto", "https")
                        .remoteAddress(new InetSocketAddress("127.0.0.1", 54321))
                        .build());

        assertThat(resolver.isSecure(exchange)).isTrue();
    }

    @Test
    void untrustedForwardedHttpsIsNotSecure() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header("X-Forwarded-Proto", "https")
                        .remoteAddress(new InetSocketAddress("203.0.113.10", 54321))
                        .build());

        assertThat(resolver.isSecure(exchange)).isFalse();
    }

    @Test
    void trustedForwardedHttpIsNotSecure() {
        gatewayProperties.getTrustedProxy().setTrustedCidrs(List.of("127.0.0.1"));
        resolver = new TrustedRequestSchemeResolver(new ClientIpResolver(gatewayProperties));
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header("X-Forwarded-Proto", "http")
                        .remoteAddress(new InetSocketAddress("127.0.0.1", 54321))
                        .build());

        assertThat(resolver.isSecure(exchange)).isFalse();
    }

    @Test
    void trustedProxyWithoutForwardedProtoIsNotSecure() {
        gatewayProperties.getTrustedProxy().setTrustedCidrs(List.of("127.0.0.1"));
        resolver = new TrustedRequestSchemeResolver(new ClientIpResolver(gatewayProperties));
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .remoteAddress(new InetSocketAddress("127.0.0.1", 54321))
                        .build());

        assertThat(resolver.isSecure(exchange)).isFalse();
    }
}
