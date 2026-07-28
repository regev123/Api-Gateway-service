package com.generic.gateway.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.exception.ApiException;
import com.generic.gateway.exception.GatewayErrorCodes;
import com.generic.gateway.properties.GatewayProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import reactor.test.StepVerifier;

class UnavailableRateLimitServiceTest {

    private final UnavailableRateLimitService service = new UnavailableRateLimitService();

    @Test
    void rejectsEveryRequestWithStableGatewayErrorCode() {
        GatewayProperties.Limit limit = new GatewayProperties.Limit(10, Duration.ofMinutes(1));

        StepVerifier.create(service.allow("anonymous:127.0.0.1", limit))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(ApiException.class);
                    ApiException apiException = (ApiException) error;
                    assertThat(apiException.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(apiException.getCode()).isEqualTo(GatewayErrorCodes.RATE_LIMIT_BACKEND_UNAVAILABLE);
                    assertThat(apiException.getMessage()).isEqualTo(RateLimitBackendFailures.UNAVAILABLE_MESSAGE);
                    assertThat(apiException.getMessage()).doesNotContainIgnoringCase("redis");
                })
                .verify();
    }
}
