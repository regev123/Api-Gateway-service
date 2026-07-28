package com.generic.gateway.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mockStatic;

import io.netty.util.NetUtil;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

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
    void acceptsIpv4CidrWithPartialPrefixMatch() {
        assertThat(TrustedProxyCidrSupport.matches("10.1.2.3", "10.1.2.0/24")).isTrue();
        assertThat(TrustedProxyCidrSupport.matches("10.1.3.3", "10.1.2.0/24")).isFalse();
    }

    @Test
    void isValidIpLiteralRejectsInvalidValues() {
        assertThat(TrustedProxyCidrSupport.isValidIpLiteral(null)).isFalse();
        assertThat(TrustedProxyCidrSupport.isValidIpLiteral("")).isFalse();
        assertThat(TrustedProxyCidrSupport.isValidIpLiteral("[::1]")).isFalse();
        assertThat(TrustedProxyCidrSupport.isValidIpLiteral("not-an-ip")).isFalse();
    }

    @Test
    void matchesReturnsFalseForInvalidInputs() {
        assertThat(TrustedProxyCidrSupport.matches(null, "10.0.0.0/8")).isFalse();
        assertThat(TrustedProxyCidrSupport.matches("10.0.0.1", null)).isFalse();
        assertThat(TrustedProxyCidrSupport.matches("10.0.0.1", " ")).isFalse();
        assertThat(TrustedProxyCidrSupport.matches("10.0.0.1", "bad-cidr")).isFalse();
    }

    @Test
    void matchesRejectsEmptyIpLiteral() {
        assertThat(TrustedProxyCidrSupport.matches("", "10.0.0.0/8")).isFalse();
    }

    @Test
    void rejectsPrefixLongerThanAddressWidth() {
        assertThatThrownBy(() -> TrustedProxyCidrSupport.requireValidCidr("10.0.0.0/33", "gateway.trusted-proxy.trusted-cidrs"))
                .hasMessageContaining("valid IPv4 or IPv6 CIDR values");
    }

    @Test
    void matchesPartialPrefixMismatchWithinLastByte() {
        assertThat(TrustedProxyCidrSupport.matches("10.1.2.132", "10.1.2.128/30")).isFalse();
    }

    @Test
    void rejectsIpLiteralWhenNettyCannotParseAddressBytes() {
        try (MockedStatic<NetUtil> netUtil = mockStatic(NetUtil.class)) {
            netUtil.when(() -> NetUtil.isValidIpV4Address("10.0.0.1")).thenReturn(true);
            netUtil.when(() -> NetUtil.isValidIpV6Address("10.0.0.1")).thenReturn(false);
            netUtil.when(() -> NetUtil.createByteArrayFromIpAddressString("10.0.0.1")).thenReturn(null);

            assertThatThrownBy(() -> TrustedProxyCidrSupport.requireValidCidr(
                            "10.0.0.1", "gateway.trusted-proxy.trusted-cidrs"))
                    .hasMessageContaining("valid IPv4 or IPv6 CIDR values");
        }
    }

    @Test
    void rejectsNullCidr() {
        assertThatThrownBy(() -> TrustedProxyCidrSupport.requireValidCidr(null, "gateway.trusted-proxy.trusted-cidrs"))
                .hasMessageContaining("must not contain blank values");
    }

    @Test
    void rejectsNegativePrefixLength() {
        assertThatThrownBy(() -> TrustedProxyCidrSupport.requireValidCidr("10.0.0.0/-1", "gateway.trusted-proxy.trusted-cidrs"))
                .hasMessageContaining("valid IPv4 or IPv6 CIDR values");
    }

    @Test
    void rejectsOverflowingPrefixDigits() {
        assertThatThrownBy(() -> TrustedProxyCidrSupport.requireValidCidr(
                        "10.0.0.0/999999999999", "gateway.trusted-proxy.trusted-cidrs"))
                .hasMessageContaining("valid IPv4 or IPv6 CIDR values");
    }

    @Test
    void matchesRejectsMismatchedAddressFamilies() {
        assertThat(TrustedProxyCidrSupport.matches("10.0.0.1", "2001:db8::/32")).isFalse();
    }

    @Test
    void matchesPartialPrefixWithinLastByte() {
        assertThat(TrustedProxyCidrSupport.matches("10.1.2.128", "10.1.2.128/25")).isTrue();
        assertThat(TrustedProxyCidrSupport.matches("10.1.3.1", "10.1.2.128/25")).isFalse();
    }

    @Test
    void rejectsBracketedIpLiteral() {
        assertThat(TrustedProxyCidrSupport.isValidIpLiteral("1.2.3.4]")).isFalse();
        assertThat(TrustedProxyCidrSupport.matches("1.2.3.4]", "1.2.3.4")).isFalse();
    }

    @Test
    void rejectsMalformedCidrSyntax() {
        assertThatThrownBy(() -> TrustedProxyCidrSupport.requireValidCidr("/24", "gateway.trusted-proxy.trusted-cidrs"))
                .hasMessageContaining("valid IPv4 or IPv6 CIDR values");
        assertThatThrownBy(() -> TrustedProxyCidrSupport.requireValidCidr("10.0.0.0/", "gateway.trusted-proxy.trusted-cidrs"))
                .hasMessageContaining("valid IPv4 or IPv6 CIDR values");
        assertThatThrownBy(() -> TrustedProxyCidrSupport.requireValidCidr("10.0.0.0/8/16", "gateway.trusted-proxy.trusted-cidrs"))
                .hasMessageContaining("valid IPv4 or IPv6 CIDR values");
        assertThatThrownBy(() -> TrustedProxyCidrSupport.requireValidCidr("10.0.0.0/x", "gateway.trusted-proxy.trusted-cidrs"))
                .hasMessageContaining("valid IPv4 or IPv6 CIDR values");
        assertThatThrownBy(() -> TrustedProxyCidrSupport.requireValidCidr("10.0.0.0/33", "gateway.trusted-proxy.trusted-cidrs"))
                .hasMessageContaining("valid IPv4 or IPv6 CIDR values");
        assertThatThrownBy(() -> TrustedProxyCidrSupport.requireValidCidr(" ", "gateway.trusted-proxy.trusted-cidrs"))
                .hasMessageContaining("must not contain blank values");
    }
}
