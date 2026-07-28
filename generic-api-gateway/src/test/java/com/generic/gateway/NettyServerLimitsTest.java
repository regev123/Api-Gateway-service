package com.generic.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.generic.gateway.testsupport.TestJwtFactory;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

class NettyServerLimitsTest {

    @Test
    void authStyleAccessTokensFitWithinDefaultHeaderLimit() {
        DataSize defaultHeaderLimit = DataSize.ofKilobytes(16);
        Instant now = Instant.now();
        List<List<String>> representativeRoleSets = List.of(
                List.of("USER"),
                List.of("USER", "AUTH_ADMIN"),
                List.of("USER", "AUTH_ADMIN", "ROLE_ORDER_MANAGER", "ROLE_REPORT_VIEWER"));

        for (int index = 0; index < representativeRoleSets.size(); index++) {
            List<String> roles = representativeRoleSets.get(index);

            String token = TestJwtFactory.token(
                    "01234567890123456789012345678901",
                    "auth-service",
                    "00000000-0000-0000-0000-00000000000" + index,
                    "user" + index + "@example.com",
                    roles,
                    now,
                    now.plusSeconds(900),
                    List.of("gateway"),
                    null);

            int authorizationHeaderBytes = ("Bearer " + token).getBytes(StandardCharsets.UTF_8).length;
            assertThat(authorizationHeaderBytes)
                    .as("Authorization header for roles %s", roles)
                    .isLessThan(Math.toIntExact(defaultHeaderLimit.toBytes()));
        }
    }

    @Test
    void manyRolesRemainBelowDefaultHeaderLimitUntilClaimsGrowUnusuallyLarge() {
        DataSize defaultHeaderLimit = DataSize.ofKilobytes(16);
        Instant now = Instant.now();
        List<String> manyRoles = IntStream.range(0, 20)
                .mapToObj(index -> "ROLE_" + index)
                .toList();

        String token = TestJwtFactory.token(
                "01234567890123456789012345678901",
                "auth-service",
                "00000000-0000-0000-0000-000000000099",
                "power-user@example.com",
                manyRoles,
                now,
                now.plusSeconds(900),
                List.of("gateway"),
                null);

        int authorizationHeaderBytes = ("Bearer " + token).getBytes(StandardCharsets.UTF_8).length;
        assertThat(authorizationHeaderBytes).isLessThan(Math.toIntExact(defaultHeaderLimit.toBytes()));
    }
}
