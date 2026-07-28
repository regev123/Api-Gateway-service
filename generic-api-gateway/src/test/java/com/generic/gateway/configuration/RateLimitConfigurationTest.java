package com.generic.gateway.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.generic.gateway.properties.GatewayProperties;
import com.generic.gateway.ratelimit.NoOpRateLimitService;
import com.generic.gateway.ratelimit.RateLimitService;
import com.generic.gateway.ratelimit.RedisRateLimitService;
import com.generic.gateway.ratelimit.UnavailableRateLimitService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;

class RateLimitConfigurationTest {

    private static final String VALID_HMAC_SECRET = "01234567890123456789012345678901";

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration.class,
                    ValidationAutoConfiguration.class))
            .withUserConfiguration(
                    GatewayPropertiesTestConfiguration.class,
                    RateLimitConfiguration.class)
            .withPropertyValues(
                    "gateway.security.jwt.shared-secret=01234567890123456789012345678901",
                    "gateway.security.jwt.issuer=auth-service");

    @Test
    void disabledRateLimitingUsesNoOpService() {
        contextRunner
                .withPropertyValues("gateway.rate-limit.enabled=false")
                .run(context -> assertThat(context.getBean(RateLimitService.class))
                        .isInstanceOf(NoOpRateLimitService.class));
    }

    @Test
    void enabledRateLimitingWithRedisUsesRedisService() {
        contextRunner
                .withUserConfiguration(RedisTemplateTestConfiguration.class)
                .withPropertyValues("gateway.rate-limit.enabled=true")
                .run(context -> assertThat(context.getBean(RateLimitService.class))
                        .isInstanceOf(RedisRateLimitService.class));
    }

    @Test
    void enabledWithoutRedisAndFailOpenUsesNoOpService() {
        contextRunner
                .withPropertyValues(
                        "gateway.rate-limit.enabled=true",
                        "gateway.rate-limit.fail-closed=false")
                .run(context -> assertThat(context.getBean(RateLimitService.class))
                        .isInstanceOf(NoOpRateLimitService.class));
    }

    @Test
    void enabledWithoutRedisAndFailClosedUsesUnavailableService() {
        contextRunner
                .withPropertyValues(
                        "gateway.rate-limit.enabled=true",
                        "gateway.rate-limit.fail-closed=true")
                .run(context -> assertThat(context.getBean(RateLimitService.class))
                        .isInstanceOf(UnavailableRateLimitService.class));
    }

    @Configuration
    @EnableConfigurationProperties(GatewayProperties.class)
    static class GatewayPropertiesTestConfiguration {}

    @Configuration
    static class RedisTemplateTestConfiguration {

        @Bean
        ReactiveStringRedisTemplate reactiveStringRedisTemplate() {
            return mock(ReactiveStringRedisTemplate.class);
        }
    }
}
