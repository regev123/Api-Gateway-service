package com.generic.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.generic.gateway.http.HttpHeaderNames;
import com.generic.gateway.identity.TrustedIdentityHeaders;
import com.generic.gateway.properties.GatewayProperties;
import com.generic.gateway.security.TokenTypeLocation;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.unit.DataSize;

class GatewayConfigurationValidationTest {

    private static final String CORS_WILDCARD_WITH_CREDENTIALS_MESSAGE =
            "gateway.cors.allowed-origins must contain explicit origins when "
                    + "gateway.cors.allow-credentials is true; wildcard origin '*' is not allowed";

    private static final String VALID_HMAC_SECRET = "01234567890123456789012345678901";

    private static final String NETTY_DECODER_SIZE_MESSAGE =
            "must be a positive size that fits in a 32-bit integer";

    private static final String POSITIVE_DURATION_MESSAGE = "must be a positive duration";

    private static final String NON_BLANK_HEADER_ELEMENTS_MESSAGE = "must not contain null or blank header names";

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration.class,
                    ValidationAutoConfiguration.class))
            .withUserConfiguration(GatewayPropertiesTestConfiguration.class)
            .withPropertyValues(
                    "gateway.security.jwt.shared-secret=" + VALID_HMAC_SECRET,
                    "gateway.security.jwt.issuer=auth-service");

    @Test
    void duplicateAuthorizationRuleFailsValidation() {
        GatewayProperties properties = validHmacProperties();

        GatewayProperties.AuthorizationRule first = new GatewayProperties.AuthorizationRule();
        first.setPath("/api/admin/**");
        first.setMethods(Set.of(HttpMethod.GET));
        first.setRoles(Set.of("AUTH_ADMIN"));

        GatewayProperties.AuthorizationRule duplicate = new GatewayProperties.AuthorizationRule();
        duplicate.setPath("/api/admin/**");
        duplicate.setMethods(Set.of(HttpMethod.GET));
        duplicate.setRoles(Set.of("AUTH_ADMIN"));

        properties.getSecurity().setAuthorizationRules(List.of(first, duplicate));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("Duplicate authorization rule for GET /api/admin/**");
    }

    @Test
    void publicAndProtectedRuleConflictFailsValidation() {
        GatewayProperties properties = validHmacProperties();

        GatewayProperties.PublicEndpointRule publicRule = new GatewayProperties.PublicEndpointRule();
        publicRule.setPath("/api/example/**");
        publicRule.setMethods(Set.of(HttpMethod.GET));

        GatewayProperties.AuthorizationRule protectedRule = new GatewayProperties.AuthorizationRule();
        protectedRule.setPath("/api/example/**");
        protectedRule.setMethods(Set.of(HttpMethod.GET));
        protectedRule.setRoles(Set.of("USER"));

        properties.getSecurity().setPublicEndpoints(List.of(publicRule));
        properties.getSecurity().setAuthorizationRules(List.of(protectedRule));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining(
                        "gateway.security.public-endpoints and gateway.security.authorization-rules")
                .hasMessageContaining("GET:/api/example/**");
    }

    @Test
    void negativeHstsMaxAgeFailsBeanValidation() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            GatewayProperties properties = context.getBean(GatewayProperties.class);
            jakarta.validation.Validator validator = context.getBean(jakarta.validation.Validator.class);
            properties.getSecurity().getResponseHeaders().setHstsMaxAge(-1);

            assertThat(validator.validate(properties))
                    .anyMatch(violation -> violation.getPropertyPath().toString().equals("security.responseHeaders.hstsMaxAge"));
        });
    }

    @Test
    void authorizationInInternalHeadersFailsValidation() {
        GatewayProperties properties = validHmacProperties();
        properties.getIdentity().setInternalHeaders(List.of("Authorization"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.identity.internal-headers must not contain Authorization");
    }

    @Test
    void trustedIdentityHeaderInInternalHeadersFailsValidation() {
        GatewayProperties properties = validHmacProperties();
        properties.getIdentity().setInternalHeaders(List.of(TrustedIdentityHeaders.USER_ID));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.identity.internal-headers must not contain "
                        + TrustedIdentityHeaders.USER_ID);
    }

    @Test
    void correlationIdInInternalHeadersFailsValidation() {
        GatewayProperties properties = validHmacProperties();
        properties.getIdentity().setInternalHeaders(List.of(HttpHeaderNames.CORRELATION_ID));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.identity.internal-headers must not contain "
                        + HttpHeaderNames.CORRELATION_ID);
    }

    @Test
    void duplicateInternalHeaderFailsValidation() {
        GatewayProperties properties = validHmacProperties();
        properties.getIdentity().setInternalHeaders(List.of("X-Internal-Trace", "x-internal-trace"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.identity.internal-headers must not contain duplicate header names");
    }

    @Test
    void invalidAuthorizationRoleFailsValidation() {
        GatewayProperties properties = validHmacProperties();
        GatewayProperties.AuthorizationRule rule = new GatewayProperties.AuthorizationRule();
        rule.setPath("/api/admin/**");
        rule.setMethods(Set.of(HttpMethod.GET));
        rule.setRoles(Set.of("AUTH ADMIN"));
        properties.getSecurity().setAuthorizationRules(List.of(rule));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.security.authorization-rules roles")
                .hasMessageContaining("contains an invalid role name");
    }

    @Test
    void tokenTypeNoneWithRequiredValueFailsValidation() {
        GatewayProperties properties = validHmacProperties();
        properties.getSecurity().getJwt().setTokenTypeLocation(TokenTypeLocation.NONE);
        properties.getSecurity().getJwt().setRequiredTokenType("access");

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.security.jwt.required-token-type must not be set");
    }

    @Test
    void tokenTypeClaimWithoutClaimNameFailsValidation() {
        GatewayProperties properties = validHmacProperties();
        properties.getSecurity().getJwt().setTokenTypeLocation(TokenTypeLocation.CLAIM);
        properties.getSecurity().getJwt().setRequiredTokenType("access");
        properties.getSecurity().getJwt().setTokenTypeClaim(" ");

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.security.jwt.token-type-claim must be configured");
    }

    @Test
    void circuitBreakerMinimumCallsGreaterThanWindowFailsValidation() {
        GatewayProperties properties = validHmacProperties();
        properties.getResilience().setCircuitBreakerSlidingWindowSize(4);
        properties.getResilience().setCircuitBreakerMinimumNumberOfCalls(5);

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.resilience.circuit-breaker-minimum-number-of-calls")
                .hasMessageContaining("gateway.resilience.circuit-breaker-sliding-window-size");
    }

    @Test
    void invalidTrustedProxyCidrFailsValidation() {
        GatewayProperties properties = validHmacProperties();
        properties.getTrustedProxy().setTrustedCidrs(List.of("not-a-cidr"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.trusted-proxy.trusted-cidrs")
                .hasMessageContaining("valid IPv4 or IPv6 CIDR values");
    }

    @Test
    void validTrustedProxyCidrPassesValidation() {
        GatewayProperties properties = validHmacProperties();
        properties.getTrustedProxy().setTrustedCidrs(List.of("10.0.0.0/8", "2001:db8::/32", "127.0.0.1"));

        ReflectionTestUtils.invokeMethod(properties, "validate");
    }

    @Test
    void credentialsEnabledWithWildcardOriginFailsStartupValidation() {
        contextRunner
                .withPropertyValues(
                        "gateway.cors.allow-credentials=true",
                        "gateway.cors.allowed-origins=*")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .rootCause()
                            .hasMessageContaining(CORS_WILDCARD_WITH_CREDENTIALS_MESSAGE);
                });
    }

    @Test
    void credentialsEnabledWithExplicitOriginsSucceeds() {
        contextRunner
                .withPropertyValues(
                        "gateway.cors.allow-credentials=true",
                        "gateway.cors.allowed-origins=http://localhost:3000")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(GatewayProperties.class);
                    GatewayProperties properties = context.getBean(GatewayProperties.class);
                    assertThat(properties.getCors().isAllowCredentials()).isTrue();
                    assertThat(properties.getCors().getAllowedOrigins()).containsExactly("http://localhost:3000");
                });
    }

    @Test
    void credentialsDisabledWithWildcardOriginSucceeds() {
        contextRunner
                .withPropertyValues(
                        "gateway.cors.allow-credentials=false",
                        "gateway.cors.allowed-origins=*")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(GatewayProperties.class);
                    GatewayProperties properties = context.getBean(GatewayProperties.class);
                    assertThat(properties.getCors().isAllowCredentials()).isFalse();
                    assertThat(properties.getCors().getAllowedOrigins()).containsExactly("*");
                });
    }

    @Test
    void credentialsEnabledWithWildcardAndExplicitOriginsFailsStartupValidation() {
        contextRunner
                .withPropertyValues(
                        "gateway.cors.allow-credentials=true",
                        "gateway.cors.allowed-origins=*,http://localhost:3000")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .rootCause()
                            .hasMessageContaining(CORS_WILDCARD_WITH_CREDENTIALS_MESSAGE);
                });
    }

    @Test
    void validHmacConfigurationSucceeds() {
        contextRunner.run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void validJwksConfigurationSucceeds() {
        contextRunner
                .withPropertyValues(
                        "gateway.security.jwt.mode=JWKS",
                        "gateway.security.jwt.shared-secret=",
                        "gateway.security.jwt.jwk-set-uri=https://issuer.example.com/.well-known/jwks.json",
                        "gateway.security.jwt.jws-algorithms[0]=RS256",
                        "gateway.security.jwt.jws-algorithms[1]=ES256")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void jwksRejectsEmptyAlgorithms() {
        contextRunner
                .withPropertyValues(
                        "gateway.security.jwt.mode=JWKS",
                        "gateway.security.jwt.shared-secret=",
                        "gateway.security.jwt.jwk-set-uri=https://issuer.example.com/.well-known/jwks.json",
                        "gateway.security.jwt.jws-algorithms=")
                .run(context -> assertStartupFailureContains(
                        context,
                        "gateway.security.jwt.jws-algorithms must not be empty in JWKS mode"));
    }

    @Test
    void jwksRejectsNoneAlgorithm() {
        contextRunner
                .withPropertyValues(
                        "gateway.security.jwt.mode=JWKS",
                        "gateway.security.jwt.shared-secret=",
                        "gateway.security.jwt.jwk-set-uri=https://issuer.example.com/.well-known/jwks.json",
                        "gateway.security.jwt.jws-algorithms[0]=none")
                .run(context -> assertStartupFailureContains(
                        context,
                        "gateway.security.jwt.jws-algorithms must not contain the 'none' algorithm"));
    }

    @Test
    void jwksRejectsUnsupportedAlgorithm() {
        contextRunner
                .withPropertyValues(
                        "gateway.security.jwt.mode=JWKS",
                        "gateway.security.jwt.shared-secret=",
                        "gateway.security.jwt.jwk-set-uri=https://issuer.example.com/.well-known/jwks.json",
                        "gateway.security.jwt.jws-algorithms=UNKNOWN")
                .run(context -> assertStartupFailureContains(
                        context,
                        "gateway.security.jwt.jws-algorithms contains an unsupported signature algorithm"));
    }

    @Test
    void serverDefaultsAppliedWhenPropertiesMissing() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            GatewayProperties properties = context.getBean(GatewayProperties.class);
            assertThat(properties.getServer().getMaxInitialLineLength()).isEqualTo(DataSize.ofKilobytes(8));
            assertThat(properties.getServer().getMaxHeaderSize()).isEqualTo(DataSize.ofKilobytes(16));
        });
    }

    @Test
    void serverAcceptsValidCustomSizes() {
        contextRunner
                .withPropertyValues(
                        "gateway.server.max-initial-line-length=4KB",
                        "gateway.server.max-header-size=32KB")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    GatewayProperties properties = context.getBean(GatewayProperties.class);
                    assertThat(properties.getServer().getMaxInitialLineLength()).isEqualTo(DataSize.ofKilobytes(4));
                    assertThat(properties.getServer().getMaxHeaderSize()).isEqualTo(DataSize.ofKilobytes(32));
                });
    }

    @Test
    void serverRejectsZeroInitialLineLength() {
        contextRunner
                .withPropertyValues("gateway.server.max-initial-line-length=0B")
                .run(context -> assertStartupFailureContains(context, NETTY_DECODER_SIZE_MESSAGE));
    }

    @Test
    void serverRejectsZeroHeaderSize() {
        contextRunner
                .withPropertyValues("gateway.server.max-header-size=0B")
                .run(context -> assertStartupFailureContains(context, NETTY_DECODER_SIZE_MESSAGE));
    }

    @Test
    void serverRejectsOversizedInitialLineLength() {
        contextRunner
                .withPropertyValues("gateway.server.max-initial-line-length=3GB")
                .run(context -> assertStartupFailureContains(context, NETTY_DECODER_SIZE_MESSAGE));
    }

    @Test
    void serverRejectsOversizedHeaderSize() {
        contextRunner
                .withPropertyValues("gateway.server.max-header-size=3GB")
                .run(context -> assertStartupFailureContains(context, NETTY_DECODER_SIZE_MESSAGE));
    }

    @Test
    void serverRejectsNullMaxInitialLineLength() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            GatewayProperties properties = context.getBean(GatewayProperties.class);
            jakarta.validation.Validator validator = context.getBean(jakarta.validation.Validator.class);
            properties.getServer().setMaxInitialLineLength(null);

            assertThat(validator.validate(properties))
                    .anyMatch(violation -> violation.getPropertyPath().toString().equals("server.maxInitialLineLength"));
        });
    }

    @Test
    void serverRejectsNullMaxHeaderSize() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            GatewayProperties properties = context.getBean(GatewayProperties.class);
            jakarta.validation.Validator validator = context.getBean(jakarta.validation.Validator.class);
            properties.getServer().setMaxHeaderSize(null);

            assertThat(validator.validate(properties))
                    .anyMatch(violation -> violation.getPropertyPath().toString().equals("server.maxHeaderSize"));
        });
    }

    @Test
    void serverRejectsNegativeHeaderSize() {
        contextRunner
                .withPropertyValues("gateway.server.max-header-size=-1B")
                .run(context -> assertStartupFailureContains(context, NETTY_DECODER_SIZE_MESSAGE));
    }

    @Test
    void requestBodyDefaultsAppliedWhenPropertiesMissing() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            GatewayProperties properties = context.getBean(GatewayProperties.class);
            assertThat(properties.getRequest().getMaxRequestBodySize()).isEqualTo(DataSize.ofMegabytes(10));
        });
    }

    @Test
    void requestBodyAcceptsValidCustomSize() {
        contextRunner
                .withPropertyValues("gateway.request.max-request-body-size=2MB")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    GatewayProperties properties = context.getBean(GatewayProperties.class);
                    assertThat(properties.getRequest().getMaxRequestBodySize()).isEqualTo(DataSize.ofMegabytes(2));
                });
    }

    @Test
    void requestBodyRejectsZeroSize() {
        contextRunner
                .withPropertyValues("gateway.request.max-request-body-size=0B")
                .run(context -> assertStartupFailureContains(context, NETTY_DECODER_SIZE_MESSAGE));
    }

    @Test
    void requestBodyRejectsOversizedLimit() {
        contextRunner
                .withPropertyValues("gateway.request.max-request-body-size=3GB")
                .run(context -> assertStartupFailureContains(context, NETTY_DECODER_SIZE_MESSAGE));
    }

    @Test
    void resilienceRejectsZeroConnectTimeout() {
        contextRunner
                .withPropertyValues("gateway.resilience.connect-timeout=0s")
                .run(context -> assertStartupFailureContains(context, POSITIVE_DURATION_MESSAGE));
    }

    @Test
    void resilienceRejectsZeroResponseTimeout() {
        contextRunner
                .withPropertyValues("gateway.resilience.response-timeout=0s")
                .run(context -> assertStartupFailureContains(context, POSITIVE_DURATION_MESSAGE));
    }

    @Test
    void resilienceRejectsNegativeResponseTimeout() {
        contextRunner
                .withPropertyValues("gateway.resilience.response-timeout=-1s")
                .run(context -> assertStartupFailureContains(context, POSITIVE_DURATION_MESSAGE));
    }

    @Test
    void resilienceRejectsZeroRetryBackoff() {
        contextRunner
                .withPropertyValues("gateway.resilience.retry-backoff=0s")
                .run(context -> assertStartupFailureContains(context, POSITIVE_DURATION_MESSAGE));
    }

    @Test
    void resilienceRejectsZeroCircuitBreakerOpenStateWait() {
        contextRunner
                .withPropertyValues("gateway.resilience.circuit-breaker-open-state-wait=0s")
                .run(context -> assertStartupFailureContains(context, POSITIVE_DURATION_MESSAGE));
    }

    @Test
    void resilienceRejectsConnectTimeoutAboveIntMillisLimit() {
        contextRunner
                .withPropertyValues("gateway.resilience.connect-timeout=25d")
                .run(context -> assertStartupFailureContains(context, POSITIVE_DURATION_MESSAGE));
    }

    @Test
    void resilienceAcceptsValidTimeouts() {
        contextRunner
                .withPropertyValues(
                        "gateway.resilience.connect-timeout=3s",
                        "gateway.resilience.response-timeout=15s")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    GatewayProperties properties = context.getBean(GatewayProperties.class);
                    assertThat(properties.getResilience().getConnectTimeout().getSeconds()).isEqualTo(3);
                    assertThat(properties.getResilience().getResponseTimeout().getSeconds()).isEqualTo(15);
                });
    }

    @Test
    void resilienceRejectsNullConnectTimeout() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            GatewayProperties properties = context.getBean(GatewayProperties.class);
            jakarta.validation.Validator validator = context.getBean(jakarta.validation.Validator.class);
            properties.getResilience().setConnectTimeout(null);

            assertThat(validator.validate(properties))
                    .anyMatch(violation -> violation.getPropertyPath().toString().equals("resilience.connectTimeout"));
        });
    }

    @Test
    void resilienceRejectsNullResponseTimeout() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            GatewayProperties properties = context.getBean(GatewayProperties.class);
            jakarta.validation.Validator validator = context.getBean(jakarta.validation.Validator.class);
            properties.getResilience().setResponseTimeout(null);

            assertThat(validator.validate(properties))
                    .anyMatch(violation -> violation.getPropertyPath().toString().equals("resilience.responseTimeout"));
        });
    }

    @Test
    void jwtRejectsMissingIssuerAtStartup() {
        contextRunner
                .withPropertyValues("gateway.security.jwt.issuer=")
                .run(context -> assertStartupFailureContains(context, "gateway.security.jwt.issuer must be configured"));
    }

    @Test
    void jwtRejectsIssuerWithSurroundingWhitespace() {
        GatewayProperties properties = validHmacProperties();
        properties.getSecurity().getJwt().setIssuer(" auth-service ");

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.security.jwt.issuer must not contain leading or trailing whitespace");
    }

    @Test
    void jwtRejectsRequiredTokenTypeWithSurroundingWhitespace() {
        GatewayProperties properties = validHmacProperties();
        properties.getSecurity().getJwt().setTokenTypeLocation(TokenTypeLocation.CLAIM);
        properties.getSecurity().getJwt().setRequiredTokenType(" access ");
        properties.getSecurity().getJwt().setTokenTypeClaim("token_type");

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining(
                        "gateway.security.jwt.required-token-type must not contain leading or trailing whitespace");
    }

    @Test
    void jwksRejectsDuplicateAlgorithms() {
        contextRunner
                .withPropertyValues(
                        "gateway.security.jwt.mode=JWKS",
                        "gateway.security.jwt.shared-secret=",
                        "gateway.security.jwt.jwk-set-uri=https://issuer.example.com/.well-known/jwks.json",
                        "gateway.security.jwt.jws-algorithms=RS256,RS256")
                .run(context -> assertStartupFailureContains(
                        context,
                        "gateway.security.jwt.jws-algorithms must not contain duplicates"));
    }

    @Test
    void corsRejectsDuplicateOrigins() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedOrigins(List.of("https://app.example.com", "https://app.example.com"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-origins must not contain duplicates");
    }

    @Test
    void corsRejectsDuplicateMethods() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedMethods(List.of("GET", "POST", "GET"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-methods must not contain duplicates");
    }

    @Test
    void jwtRejectsWeakHmacSecretForConfiguredAlgorithm() {
        contextRunner
                .withPropertyValues(
                        "gateway.security.jwt.hmac-algorithm=HS512",
                        "gateway.security.jwt.shared-secret=01234567890123456789012345678901")
                .run(context -> assertStartupFailureContains(context, "must be at least 64 bytes for HS512"));
    }

    @Test
    void jwtRejectsHmacAlgorithmInJwksMode() {
        contextRunner
                .withPropertyValues(
                        "gateway.security.jwt.mode=JWKS",
                        "gateway.security.jwt.shared-secret=",
                        "gateway.security.jwt.jwk-set-uri=https://issuer.example.com/.well-known/jwks.json",
                        "gateway.security.jwt.jws-algorithms=HS256")
                .run(context -> assertStartupFailureContains(context, "must not contain HMAC algorithms"));
    }

    @Test
    void corsRejectsBlankAllowedHeader() {
        contextRunner
                .withPropertyValues("gateway.cors.allowed-headers[0]= ")
                .run(context -> assertStartupFailureContains(context, NON_BLANK_HEADER_ELEMENTS_MESSAGE));
    }

    @Test
    void corsRejectsBlankExposedHeader() {
        contextRunner
                .withPropertyValues("gateway.cors.exposed-headers[0]= ")
                .run(context -> assertStartupFailureContains(context, NON_BLANK_HEADER_ELEMENTS_MESSAGE));
    }

    @Test
    void corsRejectsBlankAllowedOrigin() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedOrigins(List.of(" "));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-origins must not contain leading or trailing whitespace");
    }

    @Test
    void corsRejectsOriginWithLeadingWhitespace() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedOrigins(List.of(" https://app.example.com"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-origins must not contain leading or trailing whitespace");
    }

    @Test
    void corsRejectsOriginWithTrailingSlash() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedOrigins(List.of("https://app.example.com/"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-origins must not contain a path, query or fragment");
    }

    @Test
    void corsRejectsOriginWithPath() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedOrigins(List.of("https://app.example.com/login"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-origins must not contain a path, query or fragment");
    }

    @Test
    void corsRejectsOriginWithUserInfo() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedOrigins(List.of("https://user:pass@app.example.com"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-origins must not contain username or password");
    }

    @Test
    void corsRejectsNonHttpOrigin() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedOrigins(List.of("javascript:alert(1)"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-origins must contain valid absolute HTTP or HTTPS origins");
    }

    @Test
    void corsAcceptsAbsoluteHttpAndHttpsOrigins() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedOrigins(List.of(
                "http://localhost:3000",
                "https://app.example.com",
                "https://app.example.com:8443"));

        ReflectionTestUtils.invokeMethod(properties, "validate");
    }

    @Test
    void corsAcceptsOriginsWithNoExplicitPortAndStandardPorts() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedOrigins(List.of(
                "https://app.example.com",
                "http://app.example.com:80",
                "https://app.example.com:443",
                "https://app.example.com:65535"));

        ReflectionTestUtils.invokeMethod(properties, "validate");
    }

    @Test
    void corsRejectsOriginPortZero() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedOrigins(List.of("https://app.example.com:0"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-origins contains an invalid origin port");
    }

    @Test
    void corsRejectsOriginPortAboveMax() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedOrigins(List.of("https://app.example.com:65536"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-origins");
    }

    @Test
    void corsRejectsOriginPort99999() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedOrigins(List.of("https://app.example.com:99999"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-origins");
    }

    @Test
    void corsRejectsOriginWithEmptyPortSyntax() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedOrigins(List.of("https://example.com:"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-origins");
    }

    @Test
    void corsRejectsDuplicateHeaderNamesCaseInsensitively() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedHeaders(List.of("Authorization", "authorization"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-headers must not contain duplicate header names");
    }

    @Test
    void corsRejectsDuplicateExposedHeaderNamesCaseInsensitively() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setExposedHeaders(List.of(HttpHeaderNames.CORRELATION_ID, "x-correlation-id"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.exposed-headers must not contain duplicate header names");
    }

    @Test
    void corsAcceptsSingleWildcardHeader() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedHeaders(List.of("*"));

        ReflectionTestUtils.invokeMethod(properties, "validate");
    }

    @Test
    void corsRejectsDuplicateWildcardHeaders() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedHeaders(List.of("*", "*"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-headers must not contain duplicate header names");
    }

    @Test
    void corsRejectsTraceMethod() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedMethods(List.of("TRACE"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-methods contains an unsupported HTTP method");
    }

    @Test
    void corsRejectsUnsupportedMethod() {
        contextRunner
                .withPropertyValues("gateway.cors.allowed-methods=FOO")
                .run(context -> assertStartupFailureContains(
                        context,
                        "gateway.cors.allowed-methods contains an unsupported HTTP method"));
    }

    @Test
    void corsRejectsLowercaseMethod() {
        contextRunner
                .withPropertyValues("gateway.cors.allowed-methods=get")
                .run(context -> assertStartupFailureContains(
                        context,
                        "gateway.cors.allowed-methods contains an unsupported HTTP method"));
    }

    @Test
    void corsRejectsMethodWithSurroundingWhitespace() {
        GatewayProperties properties = validHmacProperties();
        properties.getCors().setAllowedMethods(List.of(" GET "));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.cors.allowed-methods contains an unsupported HTTP method");
    }

    @Test
    void corsAcceptsCanonicalMethods() {
        contextRunner
                .withPropertyValues("gateway.cors.allowed-methods=GET,POST,OPTIONS")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void corsAcceptsWildcardAllowedHeader() {
        contextRunner.run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void corsRejectsHeaderWithSpaces() {
        contextRunner
                .withPropertyValues("gateway.cors.allowed-headers=X Internal")
                .run(context -> assertStartupFailureContains(
                        context,
                        "gateway.cors.allowed-headers contains an invalid HTTP header name"));
    }

    @Test
    void corsRejectsHeaderWithColon() {
        contextRunner
                .withPropertyValues("gateway.cors.exposed-headers=X-Auth:Token")
                .run(context -> assertStartupFailureContains(
                        context,
                        "gateway.cors.exposed-headers contains an invalid HTTP header name"));
    }

    @Test
    void corsRejectsHeaderWithParentheses() {
        contextRunner
                .withPropertyValues("gateway.cors.exposed-headers=X-(Auth)")
                .run(context -> assertStartupFailureContains(
                        context,
                        "gateway.cors.exposed-headers contains an invalid HTTP header name"));
    }

    @Test
    void corsRejectsHeaderWithUnicode() {
        contextRunner
                .withPropertyValues("gateway.cors.exposed-headers=X-Caf\u00e9")
                .run(context -> assertStartupFailureContains(
                        context,
                        "gateway.cors.exposed-headers contains an invalid HTTP header name"));
    }

    @Test
    void identityRejectsWildcardHeader() {
        GatewayProperties properties = validHmacProperties();
        properties.getIdentity().setInternalHeaders(List.of("*"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.identity.internal-headers contains an invalid HTTP header name");
    }

    @Test
    void identityRejectsAuthorizationWithSurroundingWhitespace() {
        GatewayProperties properties = validHmacProperties();
        properties.getIdentity().setInternalHeaders(List.of(" Authorization "));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.identity.internal-headers contains an invalid HTTP header name");
    }

    @Test
    void validStandardHeaderNamePassesValidation() {
        GatewayProperties properties = validHmacProperties();
        properties.getIdentity().setInternalHeaders(List.of("X-Internal-Trace-Id"));

        ReflectionTestUtils.invokeMethod(properties, "validate");
    }

    @Test
    void jwksRejectsConfiguredSharedSecret() {
        contextRunner
                .withPropertyValues(
                        "gateway.security.jwt.mode=JWKS",
                        "gateway.security.jwt.shared-secret=" + VALID_HMAC_SECRET,
                        "gateway.security.jwt.jwk-set-uri=https://issuer.example.com/.well-known/jwks.json",
                        "gateway.security.jwt.jws-algorithms=RS256")
                .run(context -> assertStartupFailureContains(
                        context,
                        "gateway.security.jwt.shared-secret must not be set in JWKS mode"));
    }

    @Test
    void jwtRejectsNullAudiences() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            GatewayProperties properties = context.getBean(GatewayProperties.class);
            jakarta.validation.Validator validator = context.getBean(jakarta.validation.Validator.class);
            properties.getSecurity().getJwt().setAudiences(null);

            assertThat(validator.validate(properties))
                    .anyMatch(violation -> violation.getPropertyPath().toString().equals("security.jwt.audiences"));
        });
    }

    @Test
    void jwtRejectsBlankAudience() {
        GatewayProperties properties = validHmacProperties();
        properties.getSecurity().getJwt().setAudiences(List.of(" "));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.security.jwt.audiences must not contain leading or trailing whitespace");
    }

    @Test
    void jwtRejectsAudienceWithSurroundingWhitespace() {
        GatewayProperties properties = validHmacProperties();
        properties.getSecurity().getJwt().setAudiences(List.of(" api-gateway "));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.security.jwt.audiences must not contain leading or trailing whitespace");
    }

    @Test
    void jwtRejectsDuplicateAudiences() {
        GatewayProperties properties = validHmacProperties();
        properties.getSecurity().getJwt().setAudiences(List.of("api-gateway", "api-gateway"));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.security.jwt.audiences must not contain duplicates");
    }

    @Test
    void jwtAcceptsDistinctAudiences() {
        GatewayProperties properties = validHmacProperties();
        properties.getSecurity().getJwt().setAudiences(List.of("api-gateway", "mobile-client"));

        ReflectionTestUtils.invokeMethod(properties, "validate");
    }

    @Test
    void jwksRejectsUriWithoutHost() {
        contextRunner
                .withPropertyValues(
                        "gateway.security.jwt.mode=JWKS",
                        "gateway.security.jwt.shared-secret=",
                        "gateway.security.jwt.jwk-set-uri=https:///jwks.json",
                        "gateway.security.jwt.jws-algorithms=RS256")
                .run(context -> assertStartupFailureContains(
                        context,
                        "gateway.security.jwt.jwk-set-uri must include a host"));
    }

    @Test
    void jwksRejectsUriWithUserInfo() {
        contextRunner
                .withPropertyValues(
                        "gateway.security.jwt.mode=JWKS",
                        "gateway.security.jwt.shared-secret=",
                        "gateway.security.jwt.jwk-set-uri=https://user:pass@issuer.example.com/jwks.json",
                        "gateway.security.jwt.jws-algorithms=RS256")
                .run(context -> assertStartupFailureContains(
                        context,
                        "gateway.security.jwt.jwk-set-uri must not contain user info"));
    }

    @Test
    void jwksRejectsUriWithFragment() {
        contextRunner
                .withPropertyValues(
                        "gateway.security.jwt.mode=JWKS",
                        "gateway.security.jwt.shared-secret=",
                        "gateway.security.jwt.jwk-set-uri=https://issuer.example.com/jwks.json#keys",
                        "gateway.security.jwt.jws-algorithms=RS256")
                .run(context -> assertStartupFailureContains(
                        context,
                        "gateway.security.jwt.jwk-set-uri must not contain a fragment"));
    }

    @Test
    void jwksAcceptsHttpUriForLocalDevelopment() {
        contextRunner
                .withPropertyValues(
                        "gateway.security.jwt.mode=JWKS",
                        "gateway.security.jwt.shared-secret=",
                        "gateway.security.jwt.jwk-set-uri=http://localhost:8080/.well-known/jwks.json",
                        "gateway.security.jwt.jws-algorithms=RS256")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void claimsRequireEmailRejectsBlankEmailClaim() {
        GatewayProperties properties = validHmacProperties();
        properties.getSecurity().getClaims().setRequireEmail(true);
        properties.getSecurity().getClaims().setEmail(" ");

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.security.claims.email");
    }

    @Test
    void claimsRejectUserIdWithSurroundingWhitespace() {
        GatewayProperties properties = validHmacProperties();
        properties.getSecurity().getClaims().setUserId(" sub ");

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.security.claims.user-id must not contain leading or trailing whitespace");
    }

    @Test
    void claimsRejectRolesWithSurroundingWhitespace() {
        GatewayProperties properties = validHmacProperties();
        properties.getSecurity().getClaims().setRoles(" roles ");

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("gateway.security.claims.roles must not contain leading or trailing whitespace");
    }

    @Test
    void configuredRoleUsesJwtRolesClaimContract() {
        assertThatThrownBy(() -> com.generic.gateway.identity.JwtRolesClaim.requireConfiguredRoleName(
                        "AUTH ADMIN", "gateway.security.authorization-rules roles"))
                .hasMessageContaining("contains an invalid role name")
                .hasMessageNotContaining("AUTH ADMIN");
    }

    @Test
    void corsRejectsNullAllowedHeaderElement() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            GatewayProperties properties = context.getBean(GatewayProperties.class);
            jakarta.validation.Validator validator = context.getBean(jakarta.validation.Validator.class);
            properties.getCors().setAllowedHeaders(java.util.Arrays.asList("Content-Type", null));

            assertThat(validator.validate(properties))
                    .anyMatch(violation -> violation.getMessage().contains(NON_BLANK_HEADER_ELEMENTS_MESSAGE));
        });
    }

    @Test
    void rateLimitRejectsDuplicateRouteRule() {
        GatewayProperties properties = validHmacProperties();
        GatewayProperties.RouteLimit first = new GatewayProperties.RouteLimit();
        first.setPath("/api/example/**");
        first.setMethods(Set.of(HttpMethod.GET));
        first.setLimit(new GatewayProperties.Limit(10, Duration.ofMinutes(1)));

        GatewayProperties.RouteLimit duplicate = new GatewayProperties.RouteLimit();
        duplicate.setPath("/api/example/**");
        duplicate.setMethods(Set.of(HttpMethod.GET));
        duplicate.setLimit(new GatewayProperties.Limit(20, Duration.ofMinutes(1)));

        properties.getRateLimit().setRoutes(List.of(first, duplicate));

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(properties, "validate"))
                .hasMessageContaining("Duplicate rate-limit route rule for GET:/api/example/**");
    }

    private static GatewayProperties validHmacProperties() {
        GatewayProperties properties = new GatewayProperties();
        properties.getSecurity().getJwt().setSharedSecret(VALID_HMAC_SECRET);
        properties.getSecurity().getJwt().setIssuer("auth-service");
        return properties;
    }

    private static void assertStartupFailureContains(
            org.springframework.boot.test.context.assertj.AssertableApplicationContext context,
            String message) {
        assertThat(context).hasFailed();
        assertThat(context.getStartupFailure()).isNotNull();
        assertThat(containsInCauseChain(context.getStartupFailure(), message)).isTrue();
    }

    private static boolean containsInCauseChain(Throwable throwable, String message) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (current.getMessage() != null && current.getMessage().contains(message)) {
                return true;
            }
        }
        return false;
    }

    @Configuration
    @EnableConfigurationProperties(GatewayProperties.class)
    static class GatewayPropertiesTestConfiguration {
    }
}
