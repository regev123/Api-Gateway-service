package com.generic.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.exception.CommonErrorMessages;
import com.generic.gateway.exception.GatewayErrorCodes;
import com.generic.gateway.http.HttpHeaderNames;
import com.generic.gateway.filter.PayloadTooLargeResponseGlobalFilter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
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
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.BodyInserters;
import reactor.core.publisher.Flux;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class IncomingRequestSizeIntegrationTest {

    private static final int BODY_LIMIT_BYTES = 128;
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
    void resetDownstream() throws InterruptedException {
        while (downstreamServer.takeRequest(10, TimeUnit.MILLISECONDS) != null) {
            // drain requests between tests
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("gateway.security.jwt.shared-secret", () -> "01234567890123456789012345678901");
        registry.add("gateway.request.max-request-body-size", () -> BODY_LIMIT_BYTES + "B");
        registry.add("gateway.server.max-initial-line-length", () -> "4KB");
        registry.add("gateway.server.max-header-size", () -> "8KB");
        registry.add("spring.cloud.gateway.routes[0].id", () -> "auth-service");
        registry.add("spring.cloud.gateway.routes[0].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[0].predicates[0]", () -> "Path=/api/v1/auth/**");
    }

    @Test
    void requestLineWithinConfiguredLimitIsAccepted() {
        downstreamServer.enqueue(jsonResponse("{\"ok\":true}"));

        webTestClient.post()
                .uri("/api/v1/auth/login?trace=within-limit")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"user@example.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void requestHeadersWithinConfiguredLimitAreAccepted() {
        downstreamServer.enqueue(jsonResponse("{\"ok\":true}"));

        webTestClient.post()
                .uri("/api/v1/auth/login")
                .header("X-Custom-Padding", "a".repeat(2048))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"email\":\"user@example.com\",\"password\":\"secret\"}")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void requestBodyBelowLimitReachesDownstream() throws Exception {
        downstreamServer.enqueue(jsonResponse("{\"ok\":true}"));
        String body = "{\"email\":\"user@example.com\",\"password\":\"secret\"}";

        webTestClient.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(body.getBytes(StandardCharsets.UTF_8).length))
                .bodyValue(body)
                .exchange()
                .expectStatus().isOk();

        RecordedRequest request = downstreamServer.takeRequest(5, TimeUnit.SECONDS);
        assertThat(request).isNotNull();
        assertThat(request.getPath()).contains("/api/v1/auth/login");
    }

    @Test
    void requestBodyAtLimitIsAccepted() throws Exception {
        downstreamServer.enqueue(jsonResponse("{\"ok\":true}"));
        byte[] payload = payloadOfSize(BODY_LIMIT_BYTES);

        webTestClient.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(payload.length))
                .bodyValue(payload)
                .exchange()
                .expectStatus().isOk();

        assertThat(downstreamServer.takeRequest(5, TimeUnit.SECONDS)).isNotNull();
    }

    @Test
    void requestSizeFilter413_scg4_1_5_returnsGatewayJsonContract() throws Exception {
        byte[] payload = payloadOfSize(BODY_LIMIT_BYTES + 1);

        webTestClient.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(payload.length))
                .header(HttpHeaderNames.CORRELATION_ID, "body-too-large-corr")
                .bodyValue(payload)
                .exchange()
                .expectStatus().isEqualTo(413)
                .expectHeader().contentType(MediaType.APPLICATION_JSON)
                .expectHeader().valueEquals(HttpHeaderNames.CORRELATION_ID, "body-too-large-corr")
                .expectHeader().doesNotExist(PayloadTooLargeResponseGlobalFilter.REQUEST_SIZE_ERROR_HEADER)
                .expectBody()
                .jsonPath("$.status").isEqualTo(413)
                .jsonPath("$.code").isEqualTo(GatewayErrorCodes.REQUEST_BODY_TOO_LARGE)
                .jsonPath("$.message").isEqualTo(CommonErrorMessages.REQUEST_TOO_LARGE)
                .jsonPath("$.path").isEqualTo("/api/v1/auth/login")
                .jsonPath("$.timestamp").exists()
                .consumeWith(result -> assertThat(result.getResponseBody()).isNotEmpty());

        assertThat(downstreamServer.takeRequest(250, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void normalResponseIsNotModifiedByPayloadTooLargeDecorator() throws Exception {
        downstreamServer.enqueue(jsonResponse("{\"ok\":true}"));
        String body = "{\"email\":\"user@example.com\",\"password\":\"secret\"}";

        webTestClient.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(body.getBytes(StandardCharsets.UTF_8).length))
                .bodyValue(body)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().doesNotExist(PayloadTooLargeResponseGlobalFilter.REQUEST_SIZE_ERROR_HEADER)
                .expectBody()
                .jsonPath("$.ok").isEqualTo(true);

        RecordedRequest request = downstreamServer.takeRequest(5, TimeUnit.SECONDS);
        assertThat(request).isNotNull();
        assertThat(request.getPath()).contains("/api/v1/auth/login");
    }

    @Test
    void downstream413WithoutRequestSizeMarkerIsPassedThrough() throws Exception {
        downstreamServer.enqueue(new MockResponse()
                .setResponseCode(413)
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody("{\"error\":\"downstream-too-large\"}"));

        String body = "{\"email\":\"user@example.com\",\"password\":\"secret\"}";

        webTestClient.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(body.getBytes(StandardCharsets.UTF_8).length))
                .bodyValue(body)
                .exchange()
                .expectStatus().isEqualTo(413)
                .expectHeader().doesNotExist(PayloadTooLargeResponseGlobalFilter.REQUEST_SIZE_ERROR_HEADER)
                .expectBody()
                .jsonPath("$.error").isEqualTo("downstream-too-large")
                .jsonPath("$.code").doesNotExist();

        assertThat(downstreamServer.takeRequest(5, TimeUnit.SECONDS)).isNotNull();
    }

    @Test
    void chunkedRequestWithoutContentLengthIsNotRejectedByRequestSizeFilter() throws Exception {
        downstreamServer.enqueue(jsonResponse("{\"ok\":true}"));
        byte[] payload = payloadOfSize(BODY_LIMIT_BYTES + 64);
        DefaultDataBufferFactory bufferFactory = new DefaultDataBufferFactory();
        Flux<DataBuffer> body = Flux.just(bufferFactory.wrap(payload));

        webTestClient.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(BodyInserters.fromDataBuffers(body))
                .exchange()
                .expectStatus().isOk();

        assertThat(downstreamServer.takeRequest(5, TimeUnit.SECONDS)).isNotNull();
    }

    private static byte[] payloadOfSize(int size) {
        byte[] payload = new byte[size];
        Arrays.fill(payload, (byte) 'x');
        return payload;
    }

    private static MockResponse jsonResponse(String body) {
        return new MockResponse()
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(body);
    }
}
