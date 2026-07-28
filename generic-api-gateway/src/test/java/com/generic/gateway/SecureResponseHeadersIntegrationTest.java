package com.generic.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.testsupport.TestJwtFactory;
import java.io.IOException;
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
class SecureResponseHeadersIntegrationTest {

    private static final String SECRET = "01234567890123456789012345678901";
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
        registry.add("gateway.security.jwt.issuer", () -> "auth-service");
        registry.add("gateway.security.jwt.audiences[0]", () -> "gateway");
        registry.add("gateway.security.no-store-paths[0]", () -> "/api/v1/auth/**");
        registry.add("gateway.security.no-store-paths[1]", () -> "/api/users/me");
        registry.add("gateway.security.response-headers.hsts-enabled", () -> "false");
        registry.add("spring.cloud.gateway.routes[0].id", () -> "auth-service");
        registry.add("spring.cloud.gateway.routes[0].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[0].predicates[0]", () -> "Path=/api/v1/auth/**");
        registry.add("spring.cloud.gateway.routes[1].id", () -> "example-service");
        registry.add("spring.cloud.gateway.routes[1].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[1].predicates[0]", () -> "Path=/api/example/**");
        registry.add("gateway.security.authorization-rules[0].path", () -> "/api/example/**");
        registry.add("gateway.security.authorization-rules[0].methods[0]", () -> "GET");
        registry.add("gateway.security.authorization-rules[0].roles[0]", () -> "USER");
    }

    @Test
    void globalSecurityHeadersOnSuccessfulResponse() {
        downstreamServer.enqueue(jsonResponse("{\"ok\":true}", "public, max-age=3600"));
        String token = TestJwtFactory.validUserToken(SECRET, "auth-service");

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
                .expectHeader().valueEquals("X-Frame-Options", "DENY")
                .expectHeader().valueEquals("Referrer-Policy", "no-referrer")
                .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "public, max-age=3600");
    }

    @Test
    void securityHeadersOnGatewayErrorResponse() {
        webTestClient.get()
                .uri("/api/example/resource")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
                .expectHeader().valueEquals("X-Frame-Options", "DENY")
                .expectHeader().valueEquals("Referrer-Policy", "no-referrer");
    }

    @Test
    void sensitiveAuthResponseReceivesNoStore() {
        downstreamServer.enqueue(jsonResponse("{\"login\":\"ok\"}", "public, max-age=3600"));

        webTestClient.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"user@example.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
                .expectHeader().valueEquals(HttpHeaders.PRAGMA, "no-cache")
                .expectHeader().valueEquals("X-Content-Type-Options", "nosniff");
    }

    @Test
    void normalResponseWithoutCachePolicyDoesNotReceiveNoStore() throws Exception {
        downstreamServer.enqueue(jsonResponse("{\"ok\":true}", null));
        String token = TestJwtFactory.validUserToken(SECRET, "auth-service");

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().value(
                        HttpHeaders.CACHE_CONTROL,
                        value -> assertThat(value).isNotEqualTo("no-store"));

        RecordedRequest request = downstreamServer.takeRequest(5, TimeUnit.SECONDS);
        assertThat(request).isNotNull();
    }

    @Test
    void hstsAbsentInLocalHttpMode() {
        downstreamServer.enqueue(jsonResponse("{\"login\":\"ok\"}", null));

        webTestClient.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"user@example.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().doesNotExist("Strict-Transport-Security");
    }

    @Test
    void hstsDisabledRemovesDownstreamProvidedHeader() {
        downstreamServer.enqueue(jsonResponseWithHsts("{\"login\":\"ok\"}", "max-age=99999"));

        webTestClient.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"user@example.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().doesNotExist("Strict-Transport-Security");
    }

    private static MockResponse jsonResponse(String body, String cacheControl) {
        MockResponse response = new MockResponse()
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(body);
        if (cacheControl != null) {
            response.setHeader(HttpHeaders.CACHE_CONTROL, cacheControl);
        }
        return response;
    }

    private static MockResponse jsonResponseWithHsts(String body, String hstsValue) {
        return new MockResponse()
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setHeader("Strict-Transport-Security", hstsValue)
                .setBody(body);
    }
}
