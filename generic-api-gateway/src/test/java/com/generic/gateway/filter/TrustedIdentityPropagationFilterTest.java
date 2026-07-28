package com.generic.gateway.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.generic.gateway.identity.AuthenticatedIdentity;
import com.generic.gateway.identity.JwtIdentityExtractor;
import com.generic.gateway.identity.TrustedIdentityHeaders;
import com.generic.gateway.properties.GatewayProperties;
import java.lang.reflect.Constructor;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
class TrustedIdentityPropagationFilterTest {

    private static final String VALIDATED_TOKEN = "validated-jwt-token";

    private GatewayProperties gatewayProperties;
    private JwtIdentityExtractor jwtIdentityExtractor;
    private TrustedIdentityPropagationFilter filter;

    @BeforeEach
    void setUp() {
        gatewayProperties = new GatewayProperties();
        gatewayProperties.getSecurity().getJwt().setSharedSecret("01234567890123456789012345678901");
        jwtIdentityExtractor = new JwtIdentityExtractor(gatewayProperties);
        filter = new TrustedIdentityPropagationFilter(gatewayProperties, jwtIdentityExtractor);
    }

    @Test
    void removesSpoofedMandatoryIdentityHeaders() {
        MockServerWebExchange exchange = exchangeWithHeaders(
                TrustedIdentityHeaders.USER_ID, "spoof-id",
                TrustedIdentityHeaders.USER_EMAIL, "spoof@example.com",
                TrustedIdentityHeaders.USER_ROLES, "SPOOF");

        ServerWebExchange mutated = filter.mutateExchange(exchange, Optional.empty());

        HttpHeaders headers = mutated.getRequest().getHeaders();
        assertThat(headers.getFirst(TrustedIdentityHeaders.USER_ID)).isNull();
        assertThat(headers.getFirst(TrustedIdentityHeaders.USER_EMAIL)).isNull();
        assertThat(headers.getFirst(TrustedIdentityHeaders.USER_ROLES)).isNull();
    }

    @Test
    void mandatorySanitizationWorksWhenConfiguredInternalHeadersAreEmpty() {
        gatewayProperties.getIdentity().setInternalHeaders(List.of());
        MockServerWebExchange exchange = exchangeWithHeaders(TrustedIdentityHeaders.USER_ID, "spoof-id");

        ServerWebExchange mutated = filter.mutateExchange(exchange, Optional.empty());

        assertThat(mutated.getRequest().getHeaders().getFirst(TrustedIdentityHeaders.USER_ID)).isNull();
    }

    @Test
    void removesAdditionalConfiguredInternalHeaders() {
        gatewayProperties.getIdentity().setInternalHeaders(List.of("X-Internal-Trace-Id"));
        MockServerWebExchange exchange = exchangeWithHeaders("X-Internal-Trace-Id", "trace-1");

        ServerWebExchange mutated = filter.mutateExchange(exchange, Optional.empty());

        assertThat(mutated.getRequest().getHeaders().getFirst("X-Internal-Trace-Id")).isNull();
    }

    @Test
    void authenticatedIdentityAddsTrustedHeaders() {
        ServerWebExchange mutated = filterAuthenticatedExchange(
                exchangeWithHeaders(
                        TrustedIdentityHeaders.USER_ID, "spoof-id",
                        HttpHeaders.AUTHORIZATION, "Bearer client-token"),
                jwtWithClaims("user-1", "user@example.com", List.of("USER", "AUTH_ADMIN")));

        HttpHeaders headers = mutated.getRequest().getHeaders();
        assertThat(headers.getFirst(TrustedIdentityHeaders.USER_ID)).isEqualTo("user-1");
        assertThat(headers.getFirst(TrustedIdentityHeaders.USER_EMAIL)).isEqualTo("user@example.com");
        assertThat(headers.getFirst(TrustedIdentityHeaders.USER_ROLES)).isEqualTo("USER,AUTH_ADMIN");
        assertThat(headers.getFirst(HttpHeaders.AUTHORIZATION)).isNull();
    }

    @Test
    void missingOptionalEmailDoesNotAddEmailHeader() {
        ServerWebExchange mutated = filterAuthenticatedExchange(
                exchangeWithHeaders(),
                jwtWithClaims("user-1", null, List.of("USER")));

        assertThat(mutated.getRequest().getHeaders().getFirst(TrustedIdentityHeaders.USER_EMAIL)).isNull();
    }

    @Test
    void emptyRolesDoNotAddRolesHeader() {
        ServerWebExchange mutated = filterAuthenticatedExchange(
                exchangeWithHeaders(),
                jwtWithClaims("user-1", "user@example.com", List.of()));

        assertThat(mutated.getRequest().getHeaders().getFirst(TrustedIdentityHeaders.USER_ROLES)).isNull();
    }

    @Test
    void authorizationRemovedWhenForwardingDisabled() {
        ServerWebExchange mutated = filterAuthenticatedExchange(
                exchangeWithHeaders(HttpHeaders.AUTHORIZATION, "Bearer client-token"),
                jwtWithTokenValue(VALIDATED_TOKEN));

        assertThat(mutated.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION)).isNull();
    }

    @Test
    void validatedBearerTokenForwardedWhenEnabled() {
        gatewayProperties.getIdentity().setForwardAuthorizationHeader(true);
        ServerWebExchange mutated = filterAuthenticatedExchange(
                exchangeWithHeaders(HttpHeaders.AUTHORIZATION, "Bearer client-token"),
                jwtWithTokenValue(VALIDATED_TOKEN));

        assertThat(mutated.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION))
                .isEqualTo("Bearer " + VALIDATED_TOKEN);
    }

    @Test
    void forwardingEnabledSendsExactlyOneAuthorizationValue() {
        gatewayProperties.getIdentity().setForwardAuthorizationHeader(true);
        ServerWebExchange mutated = filterAuthenticatedExchange(
                exchangeWithMultipleAuthorizationHeaders("Bearer wrong-one", "Bearer wrong-two"),
                jwtWithTokenValue(VALIDATED_TOKEN));

        assertThat(mutated.getRequest().getHeaders().get(HttpHeaders.AUTHORIZATION))
                .containsExactly("Bearer " + VALIDATED_TOKEN);
    }

    @Test
    void forwardedAuthorizationComesFromValidatedJwtAuthenticationToken() {
        gatewayProperties.getIdentity().setForwardAuthorizationHeader(true);
        String validatedToken = "jwt-from-security";

        ServerWebExchange mutated = filterAuthenticatedExchange(
                exchangeWithHeaders(HttpHeaders.AUTHORIZATION, "Bearer unrelated-client-token"),
                jwtWithTokenValue(validatedToken));

        assertThat(mutated.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION))
                .isEqualTo("Bearer " + validatedToken);
    }

    @Test
    void malformedRawAuthorizationIsNotForwarded() {
        gatewayProperties.getIdentity().setForwardAuthorizationHeader(true);
        ServerWebExchange mutated = filterAuthenticatedExchange(
                exchangeWithHeaders(HttpHeaders.AUTHORIZATION, "NotBearer malformed"),
                jwtWithTokenValue(VALIDATED_TOKEN));

        assertThat(mutated.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION))
                .isEqualTo("Bearer " + VALIDATED_TOKEN);
        assertThat(mutated.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION))
                .isNotEqualTo("NotBearer malformed");
    }

    @Test
    void anonymousRequestContainsNoAuthorizationOrIdentityHeaders() {
        gatewayProperties.getIdentity().setForwardAuthorizationHeader(true);
        ServerWebExchange mutated = filterAnonymousExchange(exchangeWithHeaders(
                HttpHeaders.AUTHORIZATION, "Bearer arbitrary",
                TrustedIdentityHeaders.USER_ID, "spoof-id",
                TrustedIdentityHeaders.USER_EMAIL, "spoof@example.com",
                TrustedIdentityHeaders.USER_ROLES, "SPOOF"));

        HttpHeaders headers = mutated.getRequest().getHeaders();
        assertThat(headers.getFirst(HttpHeaders.AUTHORIZATION)).isNull();
        assertThat(headers.getFirst(TrustedIdentityHeaders.USER_ID)).isNull();
        assertThat(headers.getFirst(TrustedIdentityHeaders.USER_EMAIL)).isNull();
        assertThat(headers.getFirst(TrustedIdentityHeaders.USER_ROLES)).isNull();
    }

    @Test
    void removesMultipleSpoofedIdentityHeaderValues() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(TrustedIdentityHeaders.USER_ROLES, "SPOOF1", "SPOOF2")
                        .build());

        ServerWebExchange mutated = filter.mutateExchange(exchange, Optional.empty());

        assertThat(mutated.getRequest().getHeaders().get(TrustedIdentityHeaders.USER_ROLES)).isNull();
    }

    @Test
    void nonJwtPrincipalDoesNotPropagateIdentityOrAuthorization() {
        gatewayProperties.getIdentity().setForwardAuthorizationHeader(true);
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        ArgumentCaptor<ServerWebExchange> exchangeCaptor = ArgumentCaptor.forClass(ServerWebExchange.class);
        when(chain.filter(exchangeCaptor.capture())).thenReturn(Mono.empty());

        MockServerWebExchange exchange = spy(exchangeWithHeaders(
                HttpHeaders.AUTHORIZATION, "Bearer client-token",
                TrustedIdentityHeaders.USER_ID, "spoof-id"));
        when(exchange.getPrincipal()).thenReturn(Mono.just(
                new UsernamePasswordAuthenticationToken("user-1", "password", List.of(new SimpleGrantedAuthority("USER")))));

        filter.filter(exchange, chain).block();

        HttpHeaders headers = exchangeCaptor.getValue().getRequest().getHeaders();
        assertThat(headers.getFirst(HttpHeaders.AUTHORIZATION)).isNull();
        assertThat(headers.getFirst(TrustedIdentityHeaders.USER_ID)).isNull();
    }

    @Test
    void authenticatedRequestContextRejectsNullIdentity() throws Exception {
        Constructor<?> constructor = authenticatedRequestContextConstructor();

        assertThatThrownBy(() -> constructor.newInstance(null, "token-value"))
                .hasCauseInstanceOf(NullPointerException.class)
                .hasRootCauseMessage("identity must not be null");
    }

    @Test
    void authenticatedRequestContextRejectsNullTokenValue() throws Exception {
        Constructor<?> constructor = authenticatedRequestContextConstructor();

        assertThatThrownBy(() -> constructor.newInstance(
                        new AuthenticatedIdentity("user-1", "user@example.com", List.of("USER")), null))
                .hasCauseInstanceOf(NullPointerException.class)
                .hasRootCauseMessage("tokenValue must not be null");
    }

    @Test
    void propagationHeadersAreReadOnlyAndReusedAcrossGetHeadersCalls() {
        ServerWebExchange mutated = filterAuthenticatedExchange(
                exchangeWithHeaders(HttpHeaders.AUTHORIZATION, "Bearer client-token"),
                jwtWithTokenValue(VALIDATED_TOKEN));

        HttpHeaders firstRead = mutated.getRequest().getHeaders();
        HttpHeaders secondRead = mutated.getRequest().getHeaders();

        assertThat(firstRead).isSameAs(secondRead);
        assertThatThrownBy(() -> firstRead.set("X-Test", "value"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void mutateExchangeInvokedOnceForAuthenticatedRequest() {
        TrustedIdentityPropagationFilter spiedFilter =
                spy(new TrustedIdentityPropagationFilter(gatewayProperties, jwtIdentityExtractor));
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any(ServerWebExchange.class))).thenReturn(Mono.empty());

        MockServerWebExchange exchange = spy(MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer client-token")
                        .build()));
        when(exchange.getPrincipal()).thenReturn(Mono.just(jwtWithTokenValue(VALIDATED_TOKEN)));

        spiedFilter.filter(exchange, chain).block();

        verify(spiedFilter, times(1)).mutateExchange(same(exchange), any(Optional.class));
    }

    @Test
    void mutateExchangeInvokedOnceForAnonymousRequest() {
        TrustedIdentityPropagationFilter spiedFilter =
                spy(new TrustedIdentityPropagationFilter(gatewayProperties, jwtIdentityExtractor));
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any(ServerWebExchange.class))).thenReturn(Mono.empty());

        MockServerWebExchange exchange = spy(MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource").build()));
        when(exchange.getPrincipal()).thenReturn(Mono.empty());

        spiedFilter.filter(exchange, chain).block();

        verify(spiedFilter, times(1)).mutateExchange(same(exchange), eq(Optional.empty()));
    }

    @Test
    void filterDoesNotMutateOriginalExchangeRequest() {
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any(ServerWebExchange.class))).thenReturn(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/example/resource")
                        .header(TrustedIdentityHeaders.USER_ID, "spoof-id")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer client-token")
                        .build());

        filter.filter(exchange, chain).block();

        assertThat(exchange.getRequest().getHeaders().getFirst(TrustedIdentityHeaders.USER_ID))
                .isEqualTo("spoof-id");
        assertThat(exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION))
                .isEqualTo("Bearer client-token");
    }

    private ServerWebExchange filterAuthenticatedExchange(
            MockServerWebExchange exchange,
            JwtAuthenticationToken authentication) {
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        ArgumentCaptor<ServerWebExchange> exchangeCaptor = ArgumentCaptor.forClass(ServerWebExchange.class);
        when(chain.filter(exchangeCaptor.capture())).thenReturn(Mono.empty());
        MockServerWebExchange spiedExchange = spy(exchange);
        when(spiedExchange.getPrincipal()).thenReturn(Mono.just(authentication));
        filter.filter(spiedExchange, chain).block();
        return exchangeCaptor.getValue();
    }

    private ServerWebExchange filterAnonymousExchange(MockServerWebExchange exchange) {
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        ArgumentCaptor<ServerWebExchange> exchangeCaptor = ArgumentCaptor.forClass(ServerWebExchange.class);
        when(chain.filter(exchangeCaptor.capture())).thenReturn(Mono.empty());
        MockServerWebExchange spiedExchange = spy(exchange);
        when(spiedExchange.getPrincipal()).thenReturn(Mono.empty());
        filter.filter(spiedExchange, chain).block();
        return exchangeCaptor.getValue();
    }

    private static JwtAuthenticationToken jwtWithTokenValue(String tokenValue) {
        return jwtWithClaims("user-1", "user@example.com", List.of("USER"), tokenValue);
    }

    private static JwtAuthenticationToken jwtWithClaims(
            String userId,
            String email,
            List<String> roles) {
        return jwtWithClaims(userId, email, roles, VALIDATED_TOKEN);
    }

    private static JwtAuthenticationToken jwtWithClaims(
            String userId,
            String email,
            List<String> roles,
            String tokenValue) {
        Map<String, Object> claims = new java.util.HashMap<>();
        claims.put("sub", userId);
        claims.put("roles", roles);
        if (email != null) {
            claims.put("email", email);
        }
        Jwt jwt = new Jwt(
                tokenValue,
                Instant.now(),
                Instant.now().plusSeconds(60),
                Map.of("alg", "HS256"),
                claims);
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("USER")), userId);
    }

    private static Constructor<?> authenticatedRequestContextConstructor() throws Exception {
        Class<?> contextClass = Class.forName(
                TrustedIdentityPropagationFilter.class.getName() + "$AuthenticatedRequestContext");
        Constructor<?> constructor = contextClass.getDeclaredConstructor(AuthenticatedIdentity.class, String.class);
        constructor.setAccessible(true);
        return constructor;
    }

    private static MockServerWebExchange exchangeWithHeaders(String... headerNameValues) {
        MockServerHttpRequest.BaseBuilder<?> builder = MockServerHttpRequest.get("/api/example/resource");
        for (int index = 0; index < headerNameValues.length; index += 2) {
            builder.header(headerNameValues[index], headerNameValues[index + 1]);
        }
        return MockServerWebExchange.from(builder.build());
    }

    private static MockServerWebExchange exchangeWithMultipleAuthorizationHeaders(String... values) {
        return MockServerWebExchange.from(MockServerHttpRequest.get("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, values)
                .build());
    }
}
