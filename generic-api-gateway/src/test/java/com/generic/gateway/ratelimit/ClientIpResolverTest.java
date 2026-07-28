package com.generic.gateway.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.properties.GatewayProperties;
import java.net.InetSocketAddress;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

class ClientIpResolverTest {

    private ClientIpResolver resolver;

    @BeforeEach
    void setUp() {
        GatewayProperties properties = new GatewayProperties();
        properties.getTrustedProxy().setTrustedCidrs(List.of("10.0.0.0/8", "192.168.0.0/16"));
        resolver = new ClientIpResolver(properties);
    }

    @Test
    void ignoresForwardedHeaderFromUntrustedRemoteAddress() {
        MockServerWebExchange exchange = exchange("203.0.113.10", "198.51.100.20");

        assertThat(resolver.resolve(exchange)).isEqualTo("203.0.113.10");
    }

    @Test
    void resolvesClientThroughTrustedProxyChainFromRightToLeft() {
        MockServerWebExchange exchange =
                exchange("10.0.0.5", "198.51.100.20, 192.168.1.10");

        assertThat(resolver.resolve(exchange)).isEqualTo("198.51.100.20");
    }

    @Test
    void ignoresSpoofedLeftmostAddressAppendedByAnUntrustedClient() {
        MockServerWebExchange exchange =
                exchange("10.0.0.5", "203.0.113.99, 198.51.100.20");

        assertThat(resolver.resolve(exchange)).isEqualTo("198.51.100.20");
    }

    @Test
    void fallsBackToTrustedRemoteWhenForwardingChainContainsInvalidValue() {
        MockServerWebExchange exchange =
                exchange("10.0.0.5", "attacker-controlled, 192.168.1.10");

        assertThat(resolver.resolve(exchange)).isEqualTo("10.0.0.5");
    }

    @Test
    void resolvesUnknownWhenRemoteAddressMissing() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/example").build());

        assertThat(resolver.resolve(exchange)).isEqualTo("unknown");
        assertThat(resolver.isTrustedProxyRequest(exchange)).isFalse();
    }

    private static MockServerWebExchange exchange(String remoteIp, String forwardedFor) {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/example")
                .remoteAddress(new InetSocketAddress(remoteIp, 443))
                .header("X-Forwarded-For", forwardedFor)
                .build();
        return MockServerWebExchange.from(request);
    }
}
