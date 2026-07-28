package com.generic.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.testsupport.TestJwtFactory;
import com.generic.gateway.http.HttpHeaderNames;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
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
class GatewayHttpClientTimeoutIntegrationTest {

    private static final String SECRET = "01234567890123456789012345678901";
    private static final String ISSUER = "auth-service";
    private static final long RESPONSE_TIMEOUT_MILLIS = 500;
    private static final long CONNECT_TIMEOUT_MILLIS = 300;
    private static final long DOWNSTREAM_DELAY_MILLIS = 3_000;

    private static MockWebServer downstreamServer;

    @Autowired
    private WebTestClient webTestClient;

    @BeforeAll
    static void startServer() throws IOException {
        downstreamServer = new MockWebServer();
        downstreamServer.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                String path = request.getPath();
                if (path != null && path.startsWith("/api/example/slow")) {
                    return delayedJsonResponse("{\"slow\":true}");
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
        registry.add("gateway.resilience.connect-timeout", () -> CONNECT_TIMEOUT_MILLIS + "ms");
        registry.add("gateway.resilience.response-timeout", () -> RESPONSE_TIMEOUT_MILLIS + "ms");
        registry.add("gateway.resilience.retry-enabled", () -> "false");
        registry.add("gateway.resilience.circuit-breaker-enabled", () -> "false");
        registry.add("spring.cloud.gateway.routes[0].id", () -> "example-service");
        registry.add("spring.cloud.gateway.routes[0].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[0].predicates[0]", () -> "Path=/api/example/**");
        registry.add("spring.cloud.gateway.routes[1].id", () -> "unavailable-service");
        registry.add("spring.cloud.gateway.routes[1].uri", () -> "http://127.0.0.1:1");
        registry.add("spring.cloud.gateway.routes[1].predicates[0]", () -> "Path=/api/unavailable/**");
        registry.add("gateway.security.authorization-rules[0].path", () -> "/api/example/**");
        registry.add("gateway.security.authorization-rules[0].methods[0]", () -> "GET");
        registry.add("gateway.security.authorization-rules[0].roles[0]", () -> "USER");
        registry.add("gateway.security.authorization-rules[1].path", () -> "/api/unavailable/**");
        registry.add("gateway.security.authorization-rules[1].methods[0]", () -> "GET");
        registry.add("gateway.security.authorization-rules[1].roles[0]", () -> "USER");
    }

    @Test
    void normalDownstreamResponseSucceeds() throws Exception {
        String token = TestJwtFactory.validUserToken(SECRET, ISSUER);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.ok").isEqualTo(true);

        RecordedRequest request = downstreamServer.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request).isNotNull();
        assertThat(request.getPath()).isEqualTo("/api/example/resource");
    }

    @Test
    void unreachableDownstreamFailsWithinConnectTimeout() {
        String token = TestJwtFactory.validUserToken(SECRET, ISSUER);
        long startedAt = System.nanoTime();

        webTestClient.get()
                .uri("/api/unavailable/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(HttpHeaderNames.CORRELATION_ID, "connect-timeout-corr")
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().valueEquals(HttpHeaderNames.CORRELATION_ID, "connect-timeout-corr")
                .expectBody()
                .jsonPath("$.status").isEqualTo(503)
                .jsonPath("$.code").isEqualTo("UPSTREAM_UNAVAILABLE")
                .jsonPath("$.message").isEqualTo("Upstream service is unavailable")
                .jsonPath("$.path").isEqualTo("/api/unavailable/resource");

        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
        assertThat(elapsedMillis).isLessThan(CONNECT_TIMEOUT_MILLIS + 2_000);
    }

    @Test
    void slowDownstreamFailsWithinResponseTimeout() {
        String token = TestJwtFactory.validUserToken(SECRET, ISSUER);
        long startedAt = System.nanoTime();

        webTestClient.get()
                .uri("/api/example/slow")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(HttpHeaderNames.CORRELATION_ID, "response-timeout-corr")
                .exchange()
                .expectStatus().isEqualTo(504)
                .expectHeader().valueEquals(HttpHeaderNames.CORRELATION_ID, "response-timeout-corr")
                .expectBody()
                .jsonPath("$.status").isEqualTo(504)
                .jsonPath("$.code").isEqualTo("UPSTREAM_TIMEOUT")
                .jsonPath("$.message").isEqualTo("Upstream service timed out")
                .jsonPath("$.path").isEqualTo("/api/example/slow");

        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
        assertThat(elapsedMillis).isGreaterThanOrEqualTo(RESPONSE_TIMEOUT_MILLIS / 2);
        assertThat(elapsedMillis).isLessThan(DOWNSTREAM_DELAY_MILLIS);
    }

    private static MockResponse jsonResponse(String body) {
        return new MockResponse()
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(body);
    }

    private static MockResponse delayedJsonResponse(String body) {
        return jsonResponse(body).setBodyDelay(DOWNSTREAM_DELAY_MILLIS, TimeUnit.MILLISECONDS);
    }
}
