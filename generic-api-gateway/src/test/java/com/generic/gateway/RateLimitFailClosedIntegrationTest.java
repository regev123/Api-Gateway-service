package com.generic.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.http.HttpHeaderNames;
import com.generic.gateway.testsupport.TestJwtFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.EntityExchangeResult;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.autoconfigure.exclude="
                        + "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration,"
                        + "org.springframework.boot.autoconfigure.data.redis.RedisReactiveAutoConfiguration",
                "gateway.rate-limit.fail-closed=true"
        })
class RateLimitFailClosedIntegrationTest extends RateLimitBackendFailureIntegrationTestSupport {

    @Test
    void rejectsRequestsWhenRedisUnavailableAndFailClosedSelected() {
        String token = TestJwtFactory.validUserToken(SECRET, "auth-service");

        EntityExchangeResult<byte[]> response = webTestClient.get()
                .uri("/api/example/rate-limit-closed")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(HttpHeaderNames.CORRELATION_ID, "rate-limit-backend-corr")
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().valueEquals(HttpHeaderNames.CORRELATION_ID, "rate-limit-backend-corr")
                .expectBody()
                .jsonPath("$.status").isEqualTo(503)
                .jsonPath("$.code").isEqualTo("RATE_LIMIT_BACKEND_UNAVAILABLE")
                .jsonPath("$.message").isEqualTo("Rate limit backend is unavailable")
                .jsonPath("$.path").isEqualTo("/api/example/rate-limit-closed")
                .returnResult();

        String body = new String(response.getResponseBody());
        assertThat(body).doesNotContainIgnoringCase("redis");
        assertThat(body).doesNotContainIgnoringCase("password");
        assertThat(body).doesNotContainIgnoringCase("secret");
    }
}
