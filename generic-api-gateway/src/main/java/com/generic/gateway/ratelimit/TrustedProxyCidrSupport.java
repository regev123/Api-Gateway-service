package com.generic.gateway.ratelimit;

import io.netty.util.NetUtil;

/**
 * Shared trusted-proxy CIDR parsing and matching used by startup validation and runtime
 * client-IP resolution. Does not perform DNS lookups; only IP literals are accepted.
 */
public final class TrustedProxyCidrSupport {

    private TrustedProxyCidrSupport() {}

    public static void requireValidCidr(String cidr, String property) {
        if (cidr == null || cidr.isBlank()) {
            throw new IllegalStateException(property + " must not contain blank values");
        }
        parseCidr(cidr, property);
    }

    public static boolean isValidIpLiteral(String ip) {
        if (ip == null || ip.isBlank()) {
            return false;
        }
        try {
            parseIpLiteral(ip, "ip");
            return true;
        } catch (IllegalStateException ex) {
            return false;
        }
    }

    public static boolean matches(String ip, String cidr) {
        if (ip == null || cidr == null || cidr.isBlank()) {
            return false;
        }
        try {
            ParsedCidr parsed = parseCidr(cidr, "trusted-proxy");
            byte[] target = parseIpLiteral(ip, "ip");
            return target.length == parsed.network().length
                    && matchesPrefix(target, parsed.network(), parsed.prefixLength());
        } catch (IllegalStateException ex) {
            return false;
        }
    }

    private static ParsedCidr parseCidr(String cidr, String property) {
        int separator = cidr.indexOf('/');
        if (separator < 0) {
            byte[] address = parseIpLiteral(cidr, property);
            return new ParsedCidr(address, maxPrefix(address));
        }
        if (separator == 0 || separator == cidr.length() - 1 || cidr.indexOf('/', separator + 1) >= 0) {
            throw invalidCidr(property);
        }
        String networkPart = cidr.substring(0, separator);
        String prefixPart = cidr.substring(separator + 1);
        if (!prefixPart.chars().allMatch(Character::isDigit)) {
            throw invalidCidr(property);
        }
        int prefix;
        try {
            prefix = Integer.parseInt(prefixPart);
        } catch (NumberFormatException ex) {
            throw invalidCidr(property);
        }
        byte[] network = parseIpLiteral(networkPart, property);
        int maxPrefix = maxPrefix(network);
        if (prefix < 0 || prefix > maxPrefix) {
            throw invalidCidr(property);
        }
        return new ParsedCidr(network, prefix);
    }

    private static byte[] parseIpLiteral(String value, String property) {
        if (value == null
                || value.isEmpty()
                || value.startsWith("[")
                || value.endsWith("]")
                || (!NetUtil.isValidIpV4Address(value) && !NetUtil.isValidIpV6Address(value))) {
            throw invalidCidr(property);
        }
        byte[] address = NetUtil.createByteArrayFromIpAddressString(value);
        if (address == null) {
            throw invalidCidr(property);
        }
        return address;
    }

    private static int maxPrefix(byte[] address) {
        return address.length * Byte.SIZE;
    }

    private static boolean matchesPrefix(byte[] address, byte[] network, int prefixLength) {
        int fullBytes = prefixLength / 8;
        int remainingBits = prefixLength % 8;
        for (int index = 0; index < fullBytes; index++) {
            if (address[index] != network[index]) {
                return false;
            }
        }
        if (remainingBits == 0) {
            return true;
        }
        int mask = (-1) << (8 - remainingBits);
        return (address[fullBytes] & mask) == (network[fullBytes] & mask);
    }

    private static IllegalStateException invalidCidr(String property) {
        return new IllegalStateException(property + " must contain valid IPv4 or IPv6 CIDR values");
    }

    private record ParsedCidr(byte[] network, int prefixLength) {}
}
