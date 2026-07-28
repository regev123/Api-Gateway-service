package com.generic.gateway.filter;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.core.Ordered;

class GatewayFilterOrdersTest {

    @Test
    void gatewayFilterOrdersAreLateButBeforeLowestPrecedence() {
        assertThat(GatewayFilterOrders.PAYLOAD_TOO_LARGE_RESPONSE)
                .isLessThan(GatewayFilterOrders.TRUSTED_IDENTITY_PROPAGATION);
        assertThat(GatewayFilterOrders.TRUSTED_IDENTITY_PROPAGATION)
                .isLessThan(GatewayFilterOrders.SECURE_RESPONSE_HEADERS);
        assertThat(GatewayFilterOrders.SECURE_RESPONSE_HEADERS)
                .isLessThan(Ordered.LOWEST_PRECEDENCE);
    }
}
