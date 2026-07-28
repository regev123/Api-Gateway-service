package com.generic.gateway;

import java.io.IOException;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisReactiveAutoConfiguration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

abstract class RateLimitBackendFailureIntegrationTestSupport {

    protected static final String SECRET = "01234567890123456789012345678901";
    protected static MockWebServer downstreamServer;

    @Autowired
    protected WebTestClient webTestClient;

    @BeforeAll
    static void startServer() throws IOException {
        downstreamServer = new MockWebServer();
        downstreamServer.start();
    }

    @AfterAll
    static void stopServer() throws IOException {
        downstreamServer.shutdown();
    }

    @DynamicPropertySource
    static void sharedProperties(DynamicPropertyRegistry registry) {
        registry.add("gateway.security.jwt.shared-secret", () -> SECRET);
        registry.add("gateway.security.jwt.issuer", () -> "auth-service");
        registry.add("gateway.rate-limit.enabled", () -> "true");
        registry.add("spring.cloud.gateway.routes[0].id", () -> "example-service");
        registry.add("spring.cloud.gateway.routes[0].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[0].predicates[0]", () -> "Path=/api/example/**");
        registry.add("gateway.security.authorization-rules[0].path", () -> "/api/example/**");
        registry.add("gateway.security.authorization-rules[0].methods[0]", () -> "GET");
        registry.add("gateway.security.authorization-rules[0].roles[0]", () -> "USER");
    }

    protected static MockResponse jsonResponse() {
        return new MockResponse()
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody("{\"ok\":true}");
    }
}
