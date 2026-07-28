package com.generic.gateway.http;

import java.util.Locale;
import java.util.Objects;

/**
 * Canonical HTTP infrastructure header names shared across Generic services.
 */
public final class HttpHeaderNames {

    public static final String CORRELATION_ID = "X-Correlation-Id";
    public static final String FORWARDED_FOR = "X-Forwarded-For";
    public static final String FORWARDED_PROTO = "X-Forwarded-Proto";

    private HttpHeaderNames() {}

    /**
     * Performs locale-neutral normalization only for case-insensitive HTTP header comparisons.
     * Does not validate HTTP header-name syntax.
     */
    public static String normalizeForComparison(String headerName) {
        Objects.requireNonNull(headerName, "headerName must not be null");
        return headerName.toLowerCase(Locale.ROOT);
    }
}
