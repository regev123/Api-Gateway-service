package com.generic.gateway;

import java.io.IOException;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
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
class SecureResponseHeadersHstsIntegrationTest {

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
        registry.add("gateway.security.response-headers.hsts-enabled", () -> "true");
        registry.add("gateway.security.response-headers.hsts-max-age", () -> "86400");
        registry.add("gateway.security.response-headers.hsts-include-subdomains", () -> "true");
        registry.add("gateway.trusted-proxy.trusted-cidrs[0]", () -> "127.0.0.1");
        registry.add("spring.cloud.gateway.routes[0].id", () -> "auth-service");
        registry.add("spring.cloud.gateway.routes[0].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[0].predicates[0]", () -> "Path=/api/v1/auth/**");
    }

    @Test
    void hstsPresentWhenTrustedForwardedHttpsIsVerified() {
        downstreamServer.enqueue(jsonResponse("{\"login\":\"ok\"}"));

        webTestClient.post()
                .uri("/api/v1/auth/login")
                .header("X-Forwarded-Proto", "https")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"user@example.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(
                        "Strict-Transport-Security",
                        "max-age=86400; includeSubDomains");
    }

    @Test
    void hstsEnabledReplacesDownstreamProvidedValueOnVerifiedHttps() {
        downstreamServer.enqueue(jsonResponseWithHsts("{\"login\":\"ok\"}", "max-age=99999"));

        webTestClient.post()
                .uri("/api/v1/auth/login")
                .header("X-Forwarded-Proto", "https")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"user@example.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("Strict-Transport-Security", "max-age=86400; includeSubDomains");
    }

    private static MockResponse jsonResponse(String body) {
        return new MockResponse()
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(body);
    }

    private static MockResponse jsonResponseWithHsts(String body, String hstsValue) {
        return new MockResponse()
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setHeader("Strict-Transport-Security", hstsValue)
                .setBody(body);
    }
}
