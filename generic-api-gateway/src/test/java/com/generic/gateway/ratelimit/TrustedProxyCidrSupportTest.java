package com.generic.gateway.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class TrustedProxyCidrSupportTest {

    @Test
    void acceptsIpv4CidrAndExactAddress() {
        TrustedProxyCidrSupport.requireValidCidr("10.0.0.0/8", "gateway.trusted-proxy.trusted-cidrs");
        TrustedProxyCidrSupport.requireValidCidr("127.0.0.1", "gateway.trusted-proxy.trusted-cidrs");

        assertThat(TrustedProxyCidrSupport.matches("10.1.2.3", "10.0.0.0/8")).isTrue();
        assertThat(TrustedProxyCidrSupport.matches("127.0.0.1", "127.0.0.1")).isTrue();
    }

    @Test
    void acceptsIpv6Cidr() {
        TrustedProxyCidrSupport.requireValidCidr("2001:db8::/32", "gateway.trusted-proxy.trusted-cidrs");

        assertThat(TrustedProxyCidrSupport.matches("2001:db8::1", "2001:db8::/32")).isTrue();
    }

    @Test
    void rejectsInvalidCidr() {
        assertThatThrownBy(() -> TrustedProxyCidrSupport.requireValidCidr(
                        "not-a-cidr",
                        "gateway.trusted-proxy.trusted-cidrs"))
                .hasMessageContaining("gateway.trusted-proxy.trusted-cidrs")
                .hasMessageContaining("valid IPv4 or IPv6 CIDR values");
    }
}
