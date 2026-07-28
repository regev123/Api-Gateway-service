package com.generic.gateway.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

class HttpHeaderListsTest {

    @Test
    void ensurePresentAppendsWhenMissing() {
        assertThat(HttpHeaderLists.ensurePresent(List.of("Content-Type"), HttpHeaderNames.CORRELATION_ID))
                .containsExactly("Content-Type", HttpHeaderNames.CORRELATION_ID);
    }

    @Test
    void ensurePresentDeduplicatesCaseInsensitively() {
        assertThat(HttpHeaderLists.ensurePresent(
                        List.of("x-correlation-id", HttpHeaderNames.CORRELATION_ID, "Content-Type"),
                        HttpHeaderNames.CORRELATION_ID))
                .containsExactly("x-correlation-id", "Content-Type");
    }

    @Test
    void ensurePresentKeepsFirstSpellingAndPreservesOrder() {
        assertThat(HttpHeaderLists.ensurePresent(
                        List.of("authorization", "Authorization", "Content-Type", "Accept"),
                        HttpHeaders.AUTHORIZATION))
                .containsExactly("authorization", "Content-Type", "Accept");
    }

    @Test
    void ensurePresentReturnsDeduplicatedListWhenMandatoryHeaderAlreadyPresent() {
        List<String> configuredHeaders = List.of("authorization", "Authorization", "Content-Type");

        List<String> result = HttpHeaderLists.ensurePresent(configuredHeaders, HttpHeaders.AUTHORIZATION);

        assertThat(result).containsExactly("authorization", "Content-Type");
        assertThat(result).isUnmodifiable();
    }

    @Test
    void ensurePresentDoesNotMutateConfiguredList() {
        List<String> configuredHeaders = new ArrayList<>(List.of("Content-Type"));

        List<String> result = HttpHeaderLists.ensurePresent(configuredHeaders, HttpHeaders.AUTHORIZATION);

        assertThat(configuredHeaders).containsExactly("Content-Type");
        assertThat(result).containsExactly("Content-Type", HttpHeaders.AUTHORIZATION);
    }

    @Test
    void ensurePresentReturnsImmutableList() {
        List<String> appended = HttpHeaderLists.ensurePresent(List.of("Content-Type"), HttpHeaders.AUTHORIZATION);
        List<String> existing = HttpHeaderLists.ensurePresent(
                List.of("authorization", "Content-Type"),
                HttpHeaders.AUTHORIZATION);

        assertThat(appended).isUnmodifiable();
        assertThat(existing).isUnmodifiable();
    }

    @Test
    void deduplicateCaseInsensitivelyPreservesFirstSpellingAndOrder() {
        assertThat(HttpHeaderLists.deduplicateCaseInsensitively(
                        List.of("X-Correlation-Id", "content-type", "Content-Type", "Accept")))
                .containsExactly("X-Correlation-Id", "content-type", "Accept");
    }

    @Test
    void containsIgnoreCase() {
        assertThat(HttpHeaderLists.containsIgnoreCase(List.of("X-Foo"), "x-foo")).isTrue();
        assertThat(HttpHeaderLists.containsIgnoreCase(List.of("X-Foo"), "x-bar")).isFalse();
    }

    @Test
    void ensurePresentRejectsNullConfiguredHeaders() {
        assertThatThrownBy(() -> HttpHeaderLists.ensurePresent(null, HttpHeaders.AUTHORIZATION))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("configuredHeaders must not be null");
    }

    @Test
    void ensurePresentRejectsNullMandatoryHeader() {
        assertThatThrownBy(() -> HttpHeaderLists.ensurePresent(List.of("Content-Type"), null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("mandatoryHeader must not be null");
    }

    @Test
    void deduplicateCaseInsensitivelyRejectsNullHeadersList() {
        assertThatThrownBy(() -> HttpHeaderLists.deduplicateCaseInsensitively(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("headers must not be null");
    }

    @Test
    void deduplicateCaseInsensitivelyRejectsNullElement() {
        List<String> headers = new ArrayList<>();
        headers.add("Content-Type");
        headers.add(null);

        assertThatThrownBy(() -> HttpHeaderLists.deduplicateCaseInsensitively(headers))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("headers must not contain null");
    }

    @Test
    void containsIgnoreCaseRejectsNullHeadersList() {
        assertThatThrownBy(() -> HttpHeaderLists.containsIgnoreCase(null, "X-Foo"))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("headers must not be null");
    }

    @Test
    void containsIgnoreCaseRejectsNullCandidate() {
        assertThatThrownBy(() -> HttpHeaderLists.containsIgnoreCase(List.of("X-Foo"), null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("candidate must not be null");
    }

    @Test
    void containsIgnoreCaseRejectsNullElement() {
        List<String> headers = new ArrayList<>();
        headers.add("X-Foo");
        headers.add(null);

        assertThatThrownBy(() -> HttpHeaderLists.containsIgnoreCase(headers, "x-bar"))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("headers must not contain null");
    }
}
