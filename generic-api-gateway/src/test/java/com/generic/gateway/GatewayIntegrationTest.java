package com.generic.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.testsupport.TestJwtFactory;
import com.generic.gateway.http.HttpHeaderNames;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayIntegrationTest {

    private static final String SECRET = "01234567890123456789012345678901";
    private static final String ISSUER = "auth-service";
    private static MockWebServer downstreamServer;
    private static final AtomicInteger retryGetCounter = new AtomicInteger();

    @Autowired
    private WebTestClient webTestClient;

    @BeforeAll
    static void startServer() throws IOException {
        downstreamServer = new MockWebServer();
        downstreamServer.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                String path = request.getPath();
                if (path == null) {
                    return jsonResponse("{\"ok\":true}");
                }
                if (path.startsWith("/api/example/timeout")) {
                    return delayedJsonResponse("{\"timeout\":true}");
                }
                if (path.startsWith("/api/example/retry")) {
                    return retryGetCounter.incrementAndGet() == 1
                            ? delayedJsonResponse("{\"retried\":false}")
                            : jsonResponse("{\"retried\":true}");
                }
                if (path.startsWith("/api/example/route-forward")) {
                    return jsonResponse("{\"service\":\"example\"}");
                }
                if (path.startsWith("/api/v1/auth/login")) {
                    return jsonResponse("{\"login\":\"ok\"}");
                }
                if (path.startsWith("/api/admin/users")) {
                    return jsonResponse("{\"admin\":true}");
                }
                if (path.startsWith("/api/role-prefixed/test")) {
                    return jsonResponse("{\"ok\":true}");
                }
                return jsonResponse("{\"ok\":true}");
            }
        });
        downstreamServer.start();
    }

    @AfterAll
    static void stopServer() throws IOException {
        downstreamServer.shutdown();
    }

    @BeforeEach
    void drainRecordedRequests() {
        retryGetCounter.set(0);
        try {
            while (downstreamServer.takeRequest(10, TimeUnit.MILLISECONDS) != null) {
                // drain requests between tests so assertions read only current traffic
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("gateway.security.jwt.shared-secret", () -> SECRET);
        registry.add("gateway.security.jwt.issuer", () -> ISSUER);
        registry.add("gateway.security.jwt.audiences[0]", () -> "gateway");
        registry.add("gateway.resilience.response-timeout", () -> "200ms");
        registry.add("spring.cloud.gateway.routes[0].id", () -> "auth-service");
        registry.add("spring.cloud.gateway.routes[0].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[0].predicates[0]", () -> "Path=/api/v1/auth/**");
        registry.add("spring.cloud.gateway.routes[1].id", () -> "example-service");
        registry.add("spring.cloud.gateway.routes[1].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[1].predicates[0]", () -> "Path=/api/example/**");
        registry.add("spring.cloud.gateway.routes[2].id", () -> "admin-service");
        registry.add("spring.cloud.gateway.routes[2].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[2].predicates[0]", () -> "Path=/api/admin/**");
        registry.add("spring.cloud.gateway.routes[3].id", () -> "role-prefix-service");
        registry.add("spring.cloud.gateway.routes[3].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[3].predicates[0]", () -> "Path=/api/role-prefixed/**");
        registry.add("spring.cloud.gateway.routes[4].id", () -> "unavailable-service");
        registry.add("spring.cloud.gateway.routes[4].uri", () -> "http://127.0.0.1:1");
        registry.add("spring.cloud.gateway.routes[4].predicates[0]", () -> "Path=/api/unavailable/**");
        registry.add("gateway.security.authorization-rules[0].path", () -> "/api/admin/**");
        registry.add("gateway.security.authorization-rules[0].methods[0]", () -> "GET");
        registry.add("gateway.security.authorization-rules[0].methods[1]", () -> "POST");
        registry.add("gateway.security.authorization-rules[0].roles[0]", () -> "AUTH_ADMIN");
        registry.add("gateway.security.authorization-rules[1].path", () -> "/api/example/**");
        registry.add("gateway.security.authorization-rules[1].methods[0]", () -> "GET");
        registry.add("gateway.security.authorization-rules[1].roles[0]", () -> "USER");
        registry.add("gateway.security.authorization-rules[1].roles[1]", () -> "AUTH_ADMIN");
        registry.add("gateway.security.authorization-rules[2].path", () -> "/api/role-prefixed/**");
        registry.add("gateway.security.authorization-rules[2].methods[0]", () -> "GET");
        registry.add("gateway.security.authorization-rules[2].roles[0]", () -> "ROLE_ADMIN");
    }

    @Test
    void validJwtForwardsTrustedHeadersRemovesAuthorizationAndCreatesCorrelationId() throws Exception {
        String token = TestJwtFactory.validUserToken(SECRET, ISSUER);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("X-Authenticated-User-Id", "spoof")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().exists(HttpHeaderNames.CORRELATION_ID)
                .expectBody()
                .jsonPath("$.ok").isEqualTo(true);

        RecordedRequest request = downstreamServer.takeRequest();
        assertThat(request.getHeader("Authorization")).isNull();
        assertThat(request.getHeader("X-Authenticated-User-Id")).isNotBlank();
        assertThat(request.getHeader("X-Authenticated-User-Email")).isEqualTo("user@example.com");
        assertThat(request.getHeader("X-Authenticated-User-Roles")).isEqualTo("USER");
        assertThat(request.getHeader(HttpHeaderNames.CORRELATION_ID)).isNotBlank();
    }

    @Test
    void existingCorrelationIdIsPropagated() throws Exception {
        String token = TestJwtFactory.validUserToken(SECRET, ISSUER);

        webTestClient.get()
                .uri("/api/example/correlation")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(HttpHeaderNames.CORRELATION_ID, "corr-123")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaderNames.CORRELATION_ID, "corr-123");

        RecordedRequest request = downstreamServer.takeRequest();
        assertThat(request.getHeader(HttpHeaderNames.CORRELATION_ID)).isEqualTo("corr-123");
    }

    @Test
    void missingJwtReturns401() {
        webTestClient.get()
                .uri("/api/example/resource")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.code").isEqualTo("UNAUTHORIZED");
    }

    @Test
    void expiredJwtReturns401() {
        String token = TestJwtFactory.token(SECRET, ISSUER, "user-1", "user@example.com", List.of("USER"),
                Instant.now().minusSeconds(600), Instant.now().minusSeconds(300), List.of("gateway"), null);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void invalidSignatureReturns401() {
        String token = TestJwtFactory.validUserToken("abcdefghijklmnopqrstuvwxyz123456", ISSUER);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void wrongIssuerReturns401() {
        String token = TestJwtFactory.token(SECRET, "other-issuer", "user-1", "user@example.com", List.of("USER"),
                Instant.now(), Instant.now().plusSeconds(300), List.of("gateway"), null);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void wrongAudienceReturns401() {
        String token = TestJwtFactory.token(SECRET, ISSUER, "user-1", "user@example.com", List.of("USER"),
                Instant.now(), Instant.now().plusSeconds(300), List.of("other"), null);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void malformedTokenReturns401() {
        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void publicEndpointWithCorrectMethodIsAccessible() {
        webTestClient.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"user@example.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void publicEndpointRejectsPresentedInvalidBearerToken() {
        webTestClient.post()
                .uri("/api/v1/auth/login")
                .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"user@example.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void samePublicPathWithNonPublicMethodRequiresAuthentication() {
        webTestClient.get()
                .uri("/api/v1/auth/login")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void authenticatedRouteWithoutSpecificMethodRuleAllowsAuthenticatedPost() {
        String token = TestJwtFactory.validUserToken(SECRET, ISSUER);

        webTestClient.post()
                .uri("/api/example/private")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void insufficientRoleReturns403() {
        String token = TestJwtFactory.validUserToken(SECRET, ISSUER);

        webTestClient.get()
                .uri("/api/admin/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.code").isEqualTo("FORBIDDEN");
    }

    @Test
    void sufficientRoleReturns200() {
        String token = TestJwtFactory.token(SECRET, ISSUER, "admin-1", "admin@example.com", List.of("AUTH_ADMIN"),
                Instant.now(), Instant.now().plusSeconds(300), List.of("gateway"), null);

        webTestClient.get()
                .uri("/api/admin/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void multipleRolesAreSupported() {
        String token = TestJwtFactory.token(SECRET, ISSUER, "admin-1", "admin@example.com",
                List.of("USER", "AUTH_ADMIN"), Instant.now(), Instant.now().plusSeconds(300), List.of("gateway"), null);

        webTestClient.get()
                .uri("/api/admin/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void rolePrefixMappingDoesNotAddRoleTwice() {
        String token = TestJwtFactory.token(SECRET, ISSUER, "role-admin", "role@example.com",
                List.of("ROLE_ADMIN"), Instant.now(), Instant.now().plusSeconds(300), List.of("gateway"), null);

        webTestClient.get()
                .uri("/api/role-prefixed/test")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void routeForwardingPreservesBody() {
        String token = TestJwtFactory.validUserToken(SECRET, ISSUER);

        webTestClient.get()
                .uri("/api/example/route-forward")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.service").isEqualTo("example");
    }

    @Test
    void downstreamUnavailableReturns503() {
        String token = TestJwtFactory.validUserToken(SECRET, ISSUER);

        webTestClient.get()
                .uri("/api/unavailable/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectBody()
                .jsonPath("$.code").isEqualTo("UPSTREAM_UNAVAILABLE");
    }

    @Test
    void retriesReadOnlyRequestAfterUpstreamTimeout() {
        String token = TestJwtFactory.validUserToken(SECRET, ISSUER);

        webTestClient.get()
                .uri("/api/example/retry")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.retried").isEqualTo(true);

        assertThat(retryGetCounter).hasValue(2);
    }

    @Test
    void timeoutReturns504() {
        String token = TestJwtFactory.validUserToken(SECRET, ISSUER);

        webTestClient.post()
                .uri("/api/example/timeout")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(HttpHeaderNames.CORRELATION_ID, "timeout-corr-1")
                .exchange()
                .expectStatus().isEqualTo(504)
                .expectHeader().valueEquals(HttpHeaderNames.CORRELATION_ID, "timeout-corr-1")
                .expectBody()
                .jsonPath("$.status").isEqualTo(504)
                .jsonPath("$.code").isEqualTo("UPSTREAM_TIMEOUT")
                .jsonPath("$.message").isEqualTo("Upstream service timed out")
                .jsonPath("$.path").isEqualTo("/api/example/timeout");
    }

    private static MockResponse jsonResponse(String body) {
        return new MockResponse()
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(body);
    }

    private static MockResponse delayedJsonResponse(String body) {
        return jsonResponse(body).setBodyDelay(1, TimeUnit.SECONDS);
    }
}
