package com.generic.gateway.filter;

import org.springframework.core.Ordered;

final class GatewayFilterOrders {

    static final int PAYLOAD_TOO_LARGE_RESPONSE =
            Ordered.HIGHEST_PRECEDENCE;

    static final int TRUSTED_IDENTITY_PROPAGATION =
            Ordered.LOWEST_PRECEDENCE - 20;

    static final int SECURE_RESPONSE_HEADERS =
            Ordered.LOWEST_PRECEDENCE - 10;

    private GatewayFilterOrders() {}
}
