package com.generic.gateway;

import com.generic.gateway.testsupport.TestJwtFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.autoconfigure.exclude="
                        + "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration,"
                        + "org.springframework.boot.autoconfigure.data.redis.RedisReactiveAutoConfiguration",
                "gateway.rate-limit.fail-closed=false"
        })
class RateLimitFailOpenIntegrationTest extends RateLimitBackendFailureIntegrationTestSupport {

    @Test
    void allowsRequestsWhenRedisUnavailableAndFailOpenSelected() {
        downstreamServer.enqueue(jsonResponse());

        String token = TestJwtFactory.validUserToken(SECRET, "auth-service");

        webTestClient.get()
                .uri("/api/example/rate-limit-open")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk();
    }
}
