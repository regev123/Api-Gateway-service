package com.generic.gateway.http;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Case-insensitive helpers for configured HTTP header name lists.
 */
public final class HttpHeaderLists {

    private HttpHeaderLists() {}

    /**
     * Deduplicates {@code configuredHeaders} case-insensitively (first spelling wins), then appends
     * {@code mandatoryHeader} only when no case-insensitive equivalent is already present.
     */
    public static List<String> ensurePresent(List<String> configuredHeaders, String mandatoryHeader) {
        Objects.requireNonNull(configuredHeaders, "configuredHeaders must not be null");
        Objects.requireNonNull(mandatoryHeader, "mandatoryHeader must not be null");
        List<String> deduplicated = deduplicateCaseInsensitively(configuredHeaders);
        if (containsIgnoreCase(deduplicated, mandatoryHeader)) {
            return deduplicated;
        }
        List<String> withMandatory = new ArrayList<>(deduplicated.size() + 1);
        withMandatory.addAll(deduplicated);
        withMandatory.add(mandatoryHeader);
        return List.copyOf(withMandatory);
    }

    public static List<String> deduplicateCaseInsensitively(List<String> headers) {
        Objects.requireNonNull(headers, "headers must not be null");
        List<String> result = new ArrayList<>(headers.size());
        Set<String> seen = new HashSet<>();
        for (String header : headers) {
            Objects.requireNonNull(header, "headers must not contain null");
            if (seen.add(HttpHeaderNames.normalizeForComparison(header))) {
                result.add(header);
            }
        }
        return List.copyOf(result);
    }

    public static boolean containsIgnoreCase(List<String> headers, String candidate) {
        Objects.requireNonNull(headers, "headers must not be null");
        Objects.requireNonNull(candidate, "candidate must not be null");
        String normalizedCandidate = HttpHeaderNames.normalizeForComparison(candidate);
        for (String header : headers) {
            Objects.requireNonNull(header, "headers must not contain null");
            if (HttpHeaderNames.normalizeForComparison(header).equals(normalizedCandidate)) {
                return true;
            }
        }
        return false;
    }
}
