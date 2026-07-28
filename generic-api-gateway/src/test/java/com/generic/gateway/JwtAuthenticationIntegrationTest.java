package com.generic.gateway;

import com.generic.gateway.testsupport.TestJwtFactory;
import com.nimbusds.jose.JWSAlgorithm;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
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
class JwtAuthenticationIntegrationTest {

    private static final String SECRET = "01234567890123456789012345678901";
    private static final String ISSUER = "auth-service";
    private static MockWebServer downstreamServer;

    @Autowired
    private WebTestClient webTestClient;

    @BeforeAll
    static void startServer() throws IOException {
        downstreamServer = new MockWebServer();
        downstreamServer.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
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
    void resetDownstream() throws InterruptedException {
        while (downstreamServer.takeRequest(10, java.util.concurrent.TimeUnit.MILLISECONDS) != null) {
            // drain
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("gateway.security.jwt.shared-secret", () -> SECRET);
        registry.add("gateway.security.jwt.issuer", () -> ISSUER);
        registry.add("gateway.security.jwt.audiences[0]", () -> "gateway");
        registry.add("gateway.security.jwt.hmac-algorithm", () -> "HS256");
        registry.add("spring.cloud.gateway.routes[0].id", () -> "example-service");
        registry.add("spring.cloud.gateway.routes[0].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[0].predicates[0]", () -> "Path=/api/example/**");
        registry.add("spring.cloud.gateway.routes[1].id", () -> "auth-service");
        registry.add("spring.cloud.gateway.routes[1].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[1].predicates[0]", () -> "Path=/api/v1/auth/**");
        registry.add("spring.cloud.gateway.routes[2].id", () -> "admin-service");
        registry.add("spring.cloud.gateway.routes[2].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[2].predicates[0]", () -> "Path=/api/admin/**");
        registry.add("gateway.security.authorization-rules[0].path", () -> "/api/example/**");
        registry.add("gateway.security.authorization-rules[0].methods[0]", () -> "GET");
        registry.add("gateway.security.authorization-rules[0].roles[0]", () -> "USER");
        registry.add("gateway.security.authorization-rules[1].path", () -> "/api/admin/**");
        registry.add("gateway.security.authorization-rules[1].methods[0]", () -> "GET");
        registry.add("gateway.security.authorization-rules[1].roles[0]", () -> "AUTH_ADMIN");
    }

    @Test
    void validHmacTokenIsAccepted() {
        String token = TestJwtFactory.validUserToken(SECRET, ISSUER);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void wrongHmacAlgorithmIsRejected() {
        String validToken = TestJwtFactory.validUserToken(SECRET, ISSUER);
        String token = TestJwtFactory.withHeaderAlgorithm(validToken, JWSAlgorithm.HS384);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void expiredTokenIsRejected() {
        String token = TestJwtFactory.token(
                SECRET, ISSUER, "user-1", "user@example.com", List.of("USER"),
                Instant.now().minusSeconds(600), Instant.now().minusSeconds(300), List.of("gateway"), null);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void wrongIssuerIsRejected() {
        String token = TestJwtFactory.token(
                SECRET, "other-issuer", "user-1", "user@example.com", List.of("USER"),
                Instant.now(), Instant.now().plusSeconds(300), List.of("gateway"), null);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void wrongAudienceIsRejected() {
        String token = TestJwtFactory.token(
                SECRET, ISSUER, "user-1", "user@example.com", List.of("USER"),
                Instant.now(), Instant.now().plusSeconds(300), List.of("other"), null);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void matchingAudienceIsAccepted() {
        String token = TestJwtFactory.token(
                SECRET, ISSUER, "user-1", "user@example.com", List.of("USER"),
                Instant.now(), Instant.now().plusSeconds(300), List.of("gateway"), null);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void missingUserIdentifierIsRejected() {
        String token = TestJwtFactory.token(
                SECRET, ISSUER, "", "user@example.com", List.of("USER"),
                Instant.now(), Instant.now().plusSeconds(300), List.of("gateway"), null);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void missingRolesClaimIsRejected() {
        String token = TestJwtFactory.token(
                SECRET, ISSUER, "user-1", "user@example.com", null,
                Instant.now(), Instant.now().plusSeconds(300), List.of("gateway"), null);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void emptyRolesAllowAuthenticationButDenyRoleProtectedRoute() {
        String token = TestJwtFactory.token(
                SECRET, ISSUER, "user-1", "user@example.com", List.of(),
                Instant.now(), Instant.now().plusSeconds(300), List.of("gateway"), null);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.code").isEqualTo("FORBIDDEN");
    }

    @Test
    void invalidSignatureIsRejected() {
        String token = TestJwtFactory.validUserToken("abcdefghijklmnopqrstuvwxyz123456", ISSUER);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void optionsRequestWithoutJwtIsAllowed() {
        webTestClient.options()
                .uri("/api/example/resource")
                .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void publicRouteWithoutJwtIsAllowed() {
        webTestClient.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"user@example.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void protectedRouteWithoutJwtReturns401() {
        webTestClient.get()
                .uri("/api/example/resource")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.code").isEqualTo("UNAUTHORIZED");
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
    void authAdminRoleAllowsRouteRequiringAuthAdmin() {
        String token = TestJwtFactory.token(
                SECRET,
                ISSUER,
                "admin-1",
                "admin@example.com",
                List.of("AUTH_ADMIN"),
                Instant.now(),
                Instant.now().plusSeconds(300),
                List.of("gateway"),
                null);

        webTestClient.get()
                .uri("/api/admin/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void multipleRolesAllowRouteWhenAnyRoleMatches() {
        String token = TestJwtFactory.token(
                SECRET,
                ISSUER,
                "admin-1",
                "admin@example.com",
                List.of("USER", "AUTH_ADMIN"),
                Instant.now(),
                Instant.now().plusSeconds(300),
                List.of("gateway"),
                null);

        webTestClient.get()
                .uri("/api/admin/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void literalRolePrefixInJwtIsNotDoubledForAuthorization() {
        String token = TestJwtFactory.token(
                SECRET,
                ISSUER,
                "role-admin",
                "role@example.com",
                List.of("ROLE_ADMIN"),
                Instant.now(),
                Instant.now().plusSeconds(300),
                List.of("gateway"),
                null);

        webTestClient.get()
                .uri("/api/admin/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isForbidden();
    }

    private static MockResponse jsonResponse(String body) {
        return new MockResponse()
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(body);
    }
}
