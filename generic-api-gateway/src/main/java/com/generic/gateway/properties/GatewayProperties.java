package com.generic.gateway.properties;

import com.generic.gateway.security.JwtClaimNames;
import com.generic.gateway.validation.CorsOriginPolicy;
import com.generic.gateway.http.HttpHeaderNames;
import com.generic.gateway.validation.NonBlankHeaderElements;
import com.generic.gateway.validation.ValidCorsCredentialsOrigins;
import com.generic.gateway.security.JwtHmacAlgorithm;
import com.generic.gateway.security.TokenTypeLocation;
import jakarta.annotation.PostConstruct;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.http.HttpMethod;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "gateway")
public class GatewayProperties {

    @Valid
    @NotNull
    private Security security = new Security();

    @Valid
    @NotNull
    private Cors cors = new Cors();

    @Valid
    @NotNull
    private Identity identity = new Identity();

    @Valid
    @NotNull
    private Request request = new Request();

    @Valid
    @NotNull
    private Resilience resilience = new Resilience();

    @Valid
    @NotNull
    private RateLimit rateLimit = new RateLimit();

    @Valid
    @NotNull
    private TrustedProxy trustedProxy = new TrustedProxy();

    @Valid
    @NotNull
    private Server server = new Server();

    @PostConstruct
    void validate() {
        GatewayPropertiesValidator.validate(this);
    }

    public enum JwtMode {
        HMAC,
        JWKS
    }

    @Getter
    @Setter
    public static class Security {
        @Valid
        @NotNull
        private Jwt jwt = new Jwt();

        @Valid
        @NotNull
        private Claims claims = new Claims();

        @Valid
        @NotNull
        private List<PublicEndpointRule> publicEndpoints = new ArrayList<>();

        @Valid
        @NotNull
        private List<AuthorizationRule> authorizationRules = new ArrayList<>();

        @NotNull
        private List<String> noStorePaths = new ArrayList<>(List.of("/api/v1/auth/**"));

        @Valid
        @NotNull
        private ResponseHeaders responseHeaders = new ResponseHeaders();
    }

    @Getter
    @Setter
    public static class Jwt {
        @NotNull
        private JwtMode mode = JwtMode.HMAC;

        @NotNull
        private JwtHmacAlgorithm hmacAlgorithm = JwtHmacAlgorithm.HS256;

        private String sharedSecret;
        private String issuer;
        private String jwkSetUri;

        @NotNull
        private List<String> jwsAlgorithms = List.of("RS256");

        @NotNull
        @PositiveDuration
        private Duration jwkSetConnectTimeout = Duration.ofSeconds(5);

        @NotNull
        @PositiveDuration
        private Duration jwkSetReadTimeout = Duration.ofSeconds(5);

        @NotNull
        private List<String> audiences = new ArrayList<>();

        @NotNull
        private TokenTypeLocation tokenTypeLocation = TokenTypeLocation.NONE;

        private String requiredTokenType;
        private String tokenTypeClaim = "token_type";
    }

    @Getter
    @Setter
    public static class Claims {
        @NotBlank
        private String userId = JwtClaimNames.SUBJECT;

        private String email = JwtClaimNames.EMAIL;

        private boolean requireEmail = false;

        @NotBlank
        private String roles = JwtClaimNames.ROLES;
    }

    @Getter
    @Setter
    public static class PublicEndpointRule {
        @NotBlank
        private String path;

        @NotEmpty
        private Set<HttpMethod> methods = new HashSet<>();
    }

    @Getter
    @Setter
    public static class AuthorizationRule extends PublicEndpointRule {
        @NotEmpty
        private Set<String> roles = new HashSet<>();
    }

    /**
     * Optional HSTS response-header policy. The gateway is the single owner of the externally visible
     * {@code Strict-Transport-Security} header; downstream values are always discarded.
     */
    @Getter
    @Setter
    public static class ResponseHeaders {
        /** Disabled by default so local HTTP development is unaffected. */
        private boolean hstsEnabled = false;

        /**
         * HSTS {@code max-age} in seconds. Must be zero or positive. Default {@code 31536000} (one year)
         * is suitable for production when {@link #hstsEnabled} is turned on.
         */
        @Min(0)
        private long hstsMaxAge = 31536000;

        /**
         * When {@code true}, appends {@code ; includeSubDomains} to the HSTS header. This applies the
         * policy to every subdomain of the served host and should be enabled only when all subdomains
         * support HTTPS. The {@code preload} directive is never added automatically.
         */
        private boolean hstsIncludeSubdomains = true;
    }

    @Getter
    @Setter
    @ValidCorsCredentialsOrigins(
            message = "gateway.cors.allowed-origins must contain explicit origins when "
                    + "gateway.cors.allow-credentials is true; wildcard origin '*' is not allowed")
    public static class Cors implements CorsOriginPolicy {
        @NotEmpty
        private List<String> allowedOrigins = List.of("http://localhost:3000");

        @NotEmpty
        private List<String> allowedMethods = List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");

        @NotEmpty
        @NonBlankHeaderElements
        private List<String> allowedHeaders = List.of("*");

        @NotEmpty
        @NonBlankHeaderElements
        private List<String> exposedHeaders = List.of(HttpHeaderNames.CORRELATION_ID);

        private boolean allowCredentials = true;
    }

    @Getter
    @Setter
    public static class Identity {
        private boolean forwardAuthorizationHeader = false;

        @NotNull
        private List<String> internalHeaders = new ArrayList<>();
    }

    @Getter
    @Setter
    public static class Request {
        @NotNull
        @NettyDecoderSize
        private DataSize maxRequestBodySize = DataSize.ofMegabytes(10);
    }

    @Getter
    @Setter
    public static class Resilience {
        @NotNull
        @PositiveDuration(maxMillis = Integer.MAX_VALUE)
        private Duration connectTimeout = Duration.ofSeconds(5);

        @NotNull
        @PositiveDuration
        private Duration responseTimeout = Duration.ofSeconds(10);

        private boolean circuitBreakerEnabled = true;
        private boolean retryEnabled = true;
        @Min(1)
        @Max(10)
        private int retryAttempts = 2;
        @NotNull
        @PositiveDuration
        private Duration retryBackoff = Duration.ofMillis(200);
        @Min(1)
        @Max(100)
        private int circuitBreakerSlidingWindowSize = 20;
        @Min(1)
        @Max(100)
        private int circuitBreakerMinimumNumberOfCalls = 5;
        @Min(1)
        @Max(100)
        private int circuitBreakerFailureRateThreshold = 50;
        @NotNull
        @PositiveDuration
        private Duration circuitBreakerOpenStateWait = Duration.ofSeconds(30);
    }

    @Getter
    @Setter
    public static class RateLimit {
        private boolean enabled = false;
        private boolean failClosed = true;

        @Valid
        @NotNull
        private Limit authEndpoints = new Limit(20, Duration.ofMinutes(1));

        @Valid
        @NotNull
        private Limit authenticatedUsers = new Limit(120, Duration.ofMinutes(1));

        @Valid
        @NotNull
        private Limit anonymousClients = new Limit(60, Duration.ofMinutes(1));

        @Valid
        @NotNull
        private List<RouteLimit> routes = new ArrayList<>();
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Limit {
        @Min(1)
        private int requests;
        @NotNull
        @PositiveDuration
        private Duration window;
    }

    @Getter
    @Setter
    public static class RouteLimit extends PublicEndpointRule {
        @Valid
        @NotNull
        private Limit limit = new Limit(30, Duration.ofMinutes(1));
    }

    @Getter
    @Setter
    public static class TrustedProxy {
        @NotNull
        private List<String> trustedCidrs = new ArrayList<>();
    }

    @Getter
    @Setter
    public static class Server {
        @NotNull
        @NettyDecoderSize
        private DataSize maxInitialLineLength = DataSize.ofKilobytes(8);

        @NotNull
        @NettyDecoderSize
        private DataSize maxHeaderSize = DataSize.ofKilobytes(16);
    }
}
