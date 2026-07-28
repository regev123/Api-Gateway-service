package com.generic.gateway.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class CorsCredentialsPolicyTest {

    @Test
    void rejectsWildcardWithCredentials() {
        CorsOriginPolicy policy = policy(true, List.of("https://app.example", "*"));
        assertThat(CorsCredentialsPolicy.allowsWildcardOriginWithCredentials(policy)).isTrue();
    }

    @Test
    void allowsExplicitOriginsWithCredentials() {
        CorsOriginPolicy policy = policy(true, List.of("http://localhost:3000"));
        assertThat(CorsCredentialsPolicy.allowsWildcardOriginWithCredentials(policy)).isFalse();
    }

    @Test
    void allowsWildcardWithoutCredentials() {
        CorsOriginPolicy policy = policy(false, List.of("*"));
        assertThat(CorsCredentialsPolicy.allowsWildcardOriginWithCredentials(policy)).isFalse();
    }

    @Test
    void nullPolicyDoesNotAllowWildcardWithCredentials() {
        assertThat(CorsCredentialsPolicy.allowsWildcardOriginWithCredentials(null)).isFalse();
    }

    @Test
    void containsWildcardOriginIgnoresNullAndEmptyLists() {
        assertThat(CorsCredentialsPolicy.containsWildcardOrigin(null)).isFalse();
        assertThat(CorsCredentialsPolicy.containsWildcardOrigin(List.of())).isFalse();
        assertThat(CorsCredentialsPolicy.containsWildcardOrigin(List.of(" https://app.example "))).isFalse();
    }

    private static CorsOriginPolicy policy(boolean allowCredentials, List<String> origins) {
        return new CorsOriginPolicy() {
            @Override
            public boolean isAllowCredentials() {
                return allowCredentials;
            }

            @Override
            public List<String> getAllowedOrigins() {
                return origins;
            }
        };
    }
}
