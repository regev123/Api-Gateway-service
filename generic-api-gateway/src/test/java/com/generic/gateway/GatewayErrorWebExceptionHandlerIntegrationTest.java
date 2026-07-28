package com.generic.gateway;

import com.generic.gateway.exception.CommonErrorCodes;
import com.generic.gateway.exception.CommonErrorMessages;
import com.generic.gateway.http.HttpHeaderNames;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.server.WebFilter;
import reactor.core.publisher.Mono;

/**
 * Proves {@link com.generic.gateway.exception.GatewayErrorWebExceptionHandler} at
 * {@link Ordered#HIGHEST_PRECEDENCE} writes the gateway shared error contract for unmapped exceptions
 * instead of Spring Boot's default reactive error response.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayErrorWebExceptionHandlerIntegrationTest {

    private static final String SECRET = "01234567890123456789012345678901";

    @Autowired
    private WebTestClient webTestClient;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("gateway.security.jwt.shared-secret", () -> SECRET);
        registry.add("gateway.security.jwt.issuer", () -> "auth-service");
    }

    @Test
    void unmappedExceptionReturnsGatewaySharedErrorContract() {
        webTestClient.get()
                .uri("/api/test/unmapped-error")
                .header(HttpHeaderNames.CORRELATION_ID, "unmapped-corr-1")
                .exchange()
                .expectStatus().isEqualTo(500)
                .expectHeader().valueEquals(HttpHeaderNames.CORRELATION_ID, "unmapped-corr-1")
                .expectBody()
                .jsonPath("$.status").isEqualTo(500)
                .jsonPath("$.code").isEqualTo(CommonErrorCodes.INTERNAL_ERROR)
                .jsonPath("$.message").isEqualTo(CommonErrorMessages.UNEXPECTED_ERROR)
                .jsonPath("$.path").isEqualTo("/api/test/unmapped-error");
    }

    @TestConfiguration
    static class UnmappedExceptionTrigger {

        @Bean
        @Order(Ordered.HIGHEST_PRECEDENCE + 50)
        WebFilter unmappedExceptionFilter() {
            return (exchange, chain) -> {
                if ("/api/test/unmapped-error".equals(exchange.getRequest().getURI().getPath())) {
                    return Mono.error(new IllegalStateException("sensitive-internal-database-failure"));
                }
                return chain.filter(exchange);
            };
        }
    }
}
