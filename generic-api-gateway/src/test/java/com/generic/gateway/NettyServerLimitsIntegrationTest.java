package com.generic.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.testsupport.TestJwtFactory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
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
import org.springframework.util.unit.DataSize;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class NettyServerLimitsIntegrationTest {

    private static final int REQUEST_LINE_LIMIT_BYTES = 128;
    private static final int HEADER_LIMIT_BYTES = 256;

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
        registry.add("gateway.security.jwt.shared-secret", () -> "01234567890123456789012345678901");
        registry.add("gateway.server.max-initial-line-length", () -> REQUEST_LINE_LIMIT_BYTES + "B");
        registry.add("gateway.server.max-header-size", () -> HEADER_LIMIT_BYTES + "B");
        registry.add("spring.cloud.gateway.routes[0].id", () -> "auth-service");
        registry.add("spring.cloud.gateway.routes[0].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[0].predicates[0]", () -> "Path=/api/v1/auth/**");
    }

    @Test
    void normalRequestWithinLimitsSucceeds() throws Exception {
        downstreamServer.enqueue(jsonResponse("{\"ok\":true}"));

        webTestClient.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"user@example.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isOk();

        RecordedRequest request = downstreamServer.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request).isNotNull();
        assertThat(request.getPath()).contains("/api/v1/auth/login");
    }

    @Test
    void oversizedRequestLineIsRejected() throws Exception {
        String oversizedQuery = "q".repeat(REQUEST_LINE_LIMIT_BYTES);

        webTestClient.post()
                .uri("/api/v1/auth/login?" + oversizedQuery)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"user@example.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isEqualTo(414);

        assertThat(downstreamServer.takeRequest(250, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void oversizedHeadersAreRejected() throws Exception {
        webTestClient.post()
                .uri("/api/v1/auth/login")
                .header("X-Padding", "a".repeat(HEADER_LIMIT_BYTES))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"user@example.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isEqualTo(431);

        assertThat(downstreamServer.takeRequest(250, TimeUnit.MILLISECONDS)).isNull();
    }

    private static MockResponse jsonResponse(String body) {
        return new MockResponse()
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(body);
    }
}
