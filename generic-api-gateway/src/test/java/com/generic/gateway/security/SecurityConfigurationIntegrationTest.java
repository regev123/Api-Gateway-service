package com.generic.gateway.security;

import com.generic.gateway.testsupport.TestJwtFactory;
import java.io.IOException;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SecurityConfigurationIntegrationTest {

    private static final String SECRET = "01234567890123456789012345678901";
    private static final String ISSUER = "auth-service";

    private static MockWebServer downstreamServer;

    @Autowired
    private WebTestClient webTestClient;

    @BeforeAll
    static void startServer() throws IOException {
        downstreamServer = new MockWebServer();
        downstreamServer.setDispatcher(new okhttp3.mockwebserver.Dispatcher() {
            @Override
            public MockResponse dispatch(okhttp3.mockwebserver.RecordedRequest request) {
                return new MockResponse()
                        .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .setBody("{\"ok\":true}");
            }
        });
        downstreamServer.start();
    }

    @AfterAll
    static void stopServer() throws IOException {
        downstreamServer.shutdown();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("gateway.security.jwt.shared-secret", () -> SECRET);
        registry.add("gateway.security.jwt.issuer", () -> ISSUER);
        registry.add("gateway.security.jwt.audiences[0]", () -> "gateway");
        registry.add("spring.cloud.gateway.routes[0].id", () -> "example-service");
        registry.add("spring.cloud.gateway.routes[0].uri", () -> downstreamServer.url("/").toString());
        registry.add("spring.cloud.gateway.routes[0].predicates[0]", () -> "Path=/api/example/**");
        registry.add("gateway.security.authorization-rules[0].path", () -> "/api/example/**");
        registry.add("gateway.security.authorization-rules[0].methods[0]", () -> "GET");
        registry.add("gateway.security.authorization-rules[0].roles[0]", () -> "USER");
    }

    @Test
    void optionsRequestsDoNotRequireAuthentication() {
        webTestClient.options()
                .uri("/api/example/resource")
                .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void protectedRoutesRequireValidBearerToken() {
        webTestClient.get()
                .uri("/api/example/resource")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.code").isEqualTo("UNAUTHORIZED");

        String token = TestJwtFactory.validUserToken(SECRET, ISSUER);

        webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void authenticationIsNotPersistedThroughWebSession() {
        String token = TestJwtFactory.validUserToken(SECRET, ISSUER);

        EntityExchangeResult<byte[]> authenticatedRequest = webTestClient.get()
                .uri("/api/example/resource")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .returnResult();

        webTestClient.get()
                .uri("/api/example/resource")
                .cookies(cookies -> authenticatedRequest.getResponseCookies()
                        .forEach((name, values) -> values.forEach(cookie -> cookies.add(name, cookie.getValue()))))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.code").isEqualTo("UNAUTHORIZED");
    }

    @Test
    void defaultLoginEndpointIsNotExposed() {
        webTestClient.get()
                .uri("/login")
                .exchange()
                .expectStatus().value(status -> {
                    org.assertj.core.api.Assertions.assertThat(HttpStatus.valueOf(status))
                            .isNotEqualTo(HttpStatus.FOUND);
                })
                .expectStatus().isUnauthorized();
    }

    @Test
    void defaultLogoutEndpointIsNotExposed() {
        webTestClient.post()
                .uri("/logout")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.code").isEqualTo("UNAUTHORIZED");
    }
}
