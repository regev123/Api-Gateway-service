package com.generic.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.identity.TrustedIdentityHeaders;
import com.generic.gateway.testsupport.TestJwtFactory;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;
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
class TrustedIdentityPropagationIntegrationTest {

    private static final String SECRET = "01234567890123456789012345678901";
    private static final String ISSUER = "auth-service";
    private static MockWebServer downstreamServer;

    @Autowired
    private WebTestClient webTestClient;

    @BeforeAll
    static void startServer() throws IOException {
        downstreamServer = new MockWebServer();
        downstreamServer.start();
    }

    @AfterAll
    static void stopServer() throws IOException {
        downstreamServer.shutdown();
    }

    @BeforeEach
    void drainDownstream() throws InterruptedException {
        while (downstreamServer.takeRequest(10, TimeUnit.MILLISECONDS) != null) {
            // drain requests between tests
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("gateway.security.jwt.shared-secret", () -> SECRET);
        registry.add("gateway.security.jwt.issuer", () -> ISSUER);
        registry.add("gateway.security.jwt.audiences[0]", () -> "gateway");
        registry.add("gateway.identity.internal-headers[0]", () -> "X-Internal-Trace-Id");
        registry.add("spring.cloud.gateway.routes[0].id", () -> "example-service");
        registry.add("spring.cloud.gateway.routes[0].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[0].predicates[0]", () -> "Path=/api/example/**");
        registry.add("spring.cloud.gateway.routes[1].id", () -> "auth-service");
        registry.add("spring.cloud.gateway.routes[1].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[1].predicates[0]", () -> "Path=/api/v1/auth/**");
        registry.add("gateway.security.authorization-rules[0].path", () -> "/api/example/**");
        registry.add("gateway.security.authorization-rules[0].methods[0]", () -> "GET");
        registry.add("gateway.security.authorization-rules[0].roles[0]", () -> "USER");
    }

    @Test
    void downstreamReceivesSanitizedTrustedHeadersAfterSecurityValidation() throws Exception {
        downstreamServer.enqueue(jsonResponse());
        String token = TestJwtFactory.token(
                SECRET,
                ISSUER,
                "user-42",
                "trusted@example.com",
                List.of("USER", "AUTH_ADMIN"),
                Instant.now(),
                Instant.now().plusSeconds(300),
                List.of("gateway"),
                null);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(TrustedIdentityHeaders.USER_ID, "spoof-id")
                .header(TrustedIdentityHeaders.USER_EMAIL, "spoof@example.com")
                .header(TrustedIdentityHeaders.USER_ROLES, "SPOOF")
                .header("X-Internal-Trace-Id", "client-trace")
                .exchange()
                .expectStatus().isOk();

        RecordedRequest downstreamRequest = downstreamServer.takeRequest(5, TimeUnit.SECONDS);
        assertThat(downstreamRequest).isNotNull();
        assertThat(downstreamRequest.getHeader(TrustedIdentityHeaders.USER_ID)).isEqualTo("user-42");
        assertThat(downstreamRequest.getHeader(TrustedIdentityHeaders.USER_EMAIL)).isEqualTo("trusted@example.com");
        assertThat(downstreamRequest.getHeader(TrustedIdentityHeaders.USER_ROLES)).isEqualTo("USER,AUTH_ADMIN");
        assertThat(downstreamRequest.getHeader("X-Internal-Trace-Id")).isNull();
        assertThat(downstreamRequest.getHeader(HttpHeaders.AUTHORIZATION)).isNull();
    }

    @Test
    void multipleRolesArePropagatedInTrustedHeaderWithoutRolePrefix() throws Exception {
        downstreamServer.enqueue(jsonResponse());
        String token = TestJwtFactory.token(
                SECRET,
                ISSUER,
                "user-42",
                "trusted@example.com",
                List.of("USER", "AUTH_ADMIN"),
                Instant.now(),
                Instant.now().plusSeconds(300),
                List.of("gateway"),
                null);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk();

        RecordedRequest downstreamRequest = downstreamServer.takeRequest(5, TimeUnit.SECONDS);
        assertThat(downstreamRequest).isNotNull();
        assertThat(downstreamRequest.getHeader(TrustedIdentityHeaders.USER_ROLES)).isEqualTo("USER,AUTH_ADMIN");
        assertThat(downstreamRequest.getHeader(TrustedIdentityHeaders.USER_ROLES)).doesNotContain("ROLE_");
    }

    @Test
    void publicRequestDoesNotReceiveTrustedIdentityHeaders() throws Exception {
        downstreamServer.enqueue(jsonResponse());

        webTestClient.post()
                .uri("/api/v1/auth/login")
                .header(TrustedIdentityHeaders.USER_ID, "spoof-id")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"user@example.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isOk();

        RecordedRequest downstreamRequest = downstreamServer.takeRequest(5, TimeUnit.SECONDS);
        assertThat(downstreamRequest).isNotNull();
        assertThat(downstreamRequest.getHeader(TrustedIdentityHeaders.USER_ID)).isNull();
        assertThat(downstreamRequest.getHeader(TrustedIdentityHeaders.USER_EMAIL)).isNull();
        assertThat(downstreamRequest.getHeader(TrustedIdentityHeaders.USER_ROLES)).isNull();
        assertThat(downstreamRequest.getHeader(HttpHeaders.AUTHORIZATION)).isNull();
    }

    @Test
    void malformedRolesAreRejectedDuringJwtValidation() {
        String token = TestJwtFactory.token(
                SECRET,
                ISSUER,
                "user-1",
                "user@example.com",
                List.of("USER,ADMIN"),
                Instant.now(),
                Instant.now().plusSeconds(300),
                List.of("gateway"),
                null);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    private static MockResponse jsonResponse() {
        return new MockResponse()
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody("{\"ok\":true}");
    }
}
