package com.generic.gateway.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Locale;
import org.junit.jupiter.api.Test;

class HttpHeaderNamesTest {

    @Test
    void normalizeForComparisonLowercasesMixedCasing() {
        assertThat(HttpHeaderNames.normalizeForComparison("X-Correlation-Id"))
                .isEqualTo("x-correlation-id");
        assertThat(HttpHeaderNames.normalizeForComparison("AUTHORIZATION"))
                .isEqualTo("authorization");
    }

    @Test
    void normalizeForComparisonUsesLocaleRootIndependentlyOfDefaultLocale() {
        Locale originalDefault = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr"));
            assertThat(HttpHeaderNames.normalizeForComparison("I")).isEqualTo("i");
            assertThat("I".toLowerCase(Locale.forLanguageTag("tr"))).isEqualTo("ı");
        } finally {
            Locale.setDefault(originalDefault);
        }
    }

    @Test
    void normalizeForComparisonRejectsNullHeaderName() {
        assertThatThrownBy(() -> HttpHeaderNames.normalizeForComparison(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("headerName must not be null");
    }

    @Test
    void normalizeForComparisonDoesNotTrimOrRewriteWhitespace() {
        assertThat(HttpHeaderNames.normalizeForComparison(" X-Foo "))
                .isEqualTo(" x-foo ");
        assertThat(HttpHeaderNames.normalizeForComparison("\tAuthorization\n"))
                .isEqualTo("\tauthorization\n");
    }

    @Test
    void headerConstantsRetainCanonicalValues() {
        assertThat(HttpHeaderNames.CORRELATION_ID).isEqualTo("X-Correlation-Id");
        assertThat(HttpHeaderNames.FORWARDED_FOR).isEqualTo("X-Forwarded-For");
        assertThat(HttpHeaderNames.FORWARDED_PROTO).isEqualTo("X-Forwarded-Proto");
    }
}
