package com.generic.gateway.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.generic.gateway.properties.GatewayProperties;
import com.generic.gateway.ratelimit.ClientIpResolver;
import com.generic.gateway.security.GatewayAntPathMatcher;
import com.generic.gateway.security.TrustedRequestSchemeResolver;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

@ExtendWith(MockitoExtension.class)
class SecureResponseHeadersFilterTest {

    @Mock
    private TrustedRequestSchemeResolver schemeResolver;

    private GatewayProperties gatewayProperties;
    private SecureResponseHeadersFilter filter;

    @BeforeEach
    void setUp() {
        gatewayProperties = new GatewayProperties();
        gatewayProperties.getSecurity().setNoStorePaths(List.of("/api/v1/auth/**", "/api/users/me"));
        gatewayProperties.getSecurity().getResponseHeaders().setHstsEnabled(true);
        gatewayProperties.getSecurity().getResponseHeaders().setHstsMaxAge(31536000);
        gatewayProperties.getSecurity().getResponseHeaders().setHstsIncludeSubdomains(true);
        filter = new SecureResponseHeadersFilter(
                gatewayProperties, new GatewayAntPathMatcher(), schemeResolver);
    }

    @Test
    void appliesGlobalSecurityHeadersOnNormalResponse() {
        MockServerWebExchange exchange = exchange("/api/example/resource");

        filter.applyHeaders(exchange);

        HttpHeaders headers = exchange.getResponse().getHeaders();
        assertThat(headers.getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(headers.getFirst("X-Frame-Options")).isEqualTo("DENY");
        assertThat(headers.getFirst("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(headers.getCacheControl()).isNull();
        assertThat(headers.getPragma()).isNull();
    }

    @Test
    void sensitiveAuthPathReceivesNoStore() {
        MockServerWebExchange exchange = exchange("/api/v1/auth/login");

        filter.applyHeaders(exchange);

        assertThat(exchange.getResponse().getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(exchange.getResponse().getHeaders().getPragma()).isEqualTo("no-cache");
    }

    @Test
    void sensitivePathOverridesDownstreamCacheHeaders() {
        MockServerWebExchange exchange = exchange("/api/v1/auth/refresh");
        exchange.getResponse().getHeaders().setCacheControl("public, max-age=3600");

        filter.applyHeaders(exchange);

        assertThat(exchange.getResponse().getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(exchange.getResponse().getHeaders().getPragma()).isEqualTo("no-cache");
    }

    @Test
    void normalResponsePreservesDownstreamCacheControl() {
        MockServerWebExchange exchange = exchange("/api/example/public");
        exchange.getResponse().getHeaders().setCacheControl("public, max-age=3600");

        filter.applyHeaders(exchange);

        assertThat(exchange.getResponse().getHeaders().getCacheControl()).isEqualTo("public, max-age=3600");
        assertThat(exchange.getResponse().getHeaders().getPragma()).isNull();
    }

    @Test
    void hstsDisabledRemovesDownstreamProvidedHeader() {
        gatewayProperties.getSecurity().getResponseHeaders().setHstsEnabled(false);
        MockServerWebExchange exchange = exchange("/api/example/resource");
        exchange.getResponse().getHeaders().set("Strict-Transport-Security", "max-age=99999");

        filter.applyHeaders(exchange);

        assertThat(exchange.getResponse().getHeaders().getFirst("Strict-Transport-Security")).isNull();
    }

    @Test
    void hstsEnabledOverHttpDoesNotExposeHeaderEvenWhenDownstreamProvidedIt() {
        when(schemeResolver.isSecure(any())).thenReturn(false);
        MockServerWebExchange exchange = exchange("/api/example/resource");
        exchange.getResponse().getHeaders().set("Strict-Transport-Security", "max-age=99999");

        filter.applyHeaders(exchange);

        assertThat(exchange.getResponse().getHeaders().getFirst("Strict-Transport-Security")).isNull();
    }

    @Test
    void hstsAbsentInLocalHttpMode() {
        MockServerWebExchange exchange = exchange("/api/example/resource");
        when(schemeResolver.isSecure(exchange)).thenReturn(false);

        filter.applyHeaders(exchange);

        assertThat(exchange.getResponse().getHeaders().getFirst("Strict-Transport-Security")).isNull();
    }

    @Test
    void hstsPresentOnDirectHttpsRequestWithoutForwardedProto() {
        TrustedRequestSchemeResolver directSchemeResolver =
                new TrustedRequestSchemeResolver(mock(ClientIpResolver.class));
        SecureResponseHeadersFilter directHttpsFilter = new SecureResponseHeadersFilter(
                gatewayProperties, new GatewayAntPathMatcher(), directSchemeResolver);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.method(
                                HttpMethod.GET,
                                URI.create("https://gateway.example.com/api/example/resource"))
                        .build());

        directHttpsFilter.applyHeaders(exchange);

        assertThat(exchange.getResponse().getHeaders().getFirst("Strict-Transport-Security"))
                .isEqualTo("max-age=31536000; includeSubDomains");
    }

    @Test
    void hstsPresentWhenHttpsAndEnabled() {
        when(schemeResolver.isSecure(any())).thenReturn(true);

        MockServerWebExchange exchange = exchange("/api/example/resource");
        filter.applyHeaders(exchange);

        assertThat(exchange.getResponse().getHeaders().getFirst("Strict-Transport-Security"))
                .isEqualTo("max-age=31536000; includeSubDomains");
    }

    @Test
    void hstsOmitsIncludeSubdomainsWhenDisabled() {
        gatewayProperties.getSecurity().getResponseHeaders().setHstsIncludeSubdomains(false);
        when(schemeResolver.isSecure(any())).thenReturn(true);

        MockServerWebExchange exchange = exchange("/api/example/resource");
        filter.applyHeaders(exchange);

        assertThat(exchange.getResponse().getHeaders().getFirst("Strict-Transport-Security"))
                .isEqualTo("max-age=31536000");
    }

    @Test
    void hstsEnabledReplacesDownstreamProvidedValueOnVerifiedHttps() {
        when(schemeResolver.isSecure(any())).thenReturn(true);
        MockServerWebExchange exchange = exchange("/api/example/resource");
        exchange.getResponse().getHeaders().set("Strict-Transport-Security", "max-age=99999");

        filter.applyHeaders(exchange);

        assertThat(exchange.getResponse().getHeaders().getFirst("Strict-Transport-Security"))
                .isEqualTo("max-age=31536000; includeSubDomains");
    }

    private static MockServerWebExchange exchange(String path) {
        return MockServerWebExchange.from(MockServerHttpRequest.get(path).build());
    }
}
