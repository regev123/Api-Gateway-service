# generic-api-gateway

Reusable, per-project API gateway built with Java 17, Spring Boot 3.3, Spring Cloud Gateway WebFlux, Spring Security OAuth2 Resource Server, Actuator, Micrometer, and optional Redis-backed rate limiting.

This repository is intentionally separate from the Auth Service source code. It integrates through contracts only: bearer JWTs, claims, route configuration, headers, and optional JWKS.

Contract types live **inside this service** in the root `exception`, `http`, `identity`, `security`, and `validation` packages under `com.generic.gateway` (mirrored in Auth where applicable). Keep both services aligned when these contracts change.

## Auth Service Contract Discovered

The existing Auth Service in this workspace (`../Auth-service`) currently behaves as follows:

- Java 17, Spring Boot `3.3.5`
- HMAC-signed JWT access tokens using JJWT and `Keys.hmacShaKeyFor(...)`
- Effective signing mode: HMAC SHA-256 with a required `JWT_SECRET` of at least 32 bytes
- Issuer validation exists and defaults to `auth-service`
- No built-in audience validation
- No built-in `nbf` validation
- No built-in JWT token-type claim validation
- Access-token claims actually issued:
  - `sub`: user UUID
  - `email`: normalized email
  - `roles`: string array of authorities
- Access-token TTL default: `15m`
- Refresh tokens are opaque random tokens, persisted only as SHA-256 hashes
- Refresh tokens rotate on refresh
- Refresh-token reuse triggers family-wide revocation
- Logout revokes refresh tokens only
- Password reset revokes all refresh tokens for the user
- No immediate access-token revocation list exists today
- Roles are plain authorities like `AUTH_ADMIN`, without automatic `ROLE_` prefixing
- Public auth endpoints:
  - `POST /api/v1/auth/register`
  - `POST /api/v1/auth/login`
  - `POST /api/v1/auth/refresh`
  - `POST /api/v1/auth/logout`
  - `POST /api/v1/auth/forgot-password`
  - `POST /api/v1/auth/reset-password`
  - `POST /api/v1/auth/validate`
- Protected example endpoint in Auth Service itself:
  - `GET /api/v1/auth/me`
- Auth Service error body is based on a shared contract with fields:
  - `timestamp`
  - `status`
  - `code`
  - `message`
  - `path`
  - optional field errors

## Architecture

This gateway owns:

- perimeter JWT validation
- route-level coarse authorization
- identity-header propagation
- CORS
- request-line, header, and request-body size limits
- secure response headers
- correlation IDs
- gateway-owned error responses
- timeouts, retry rules, and circuit breaking
- optional Redis rate limiting

This gateway does **not** own:

- registration
- login
- refresh-token issuance
- logout business logic
- password reset flows
- user management
- role creation
- token creation

Downstream services must remain private in production. If they are publicly reachable, clients could bypass the gateway and attempt to forge trusted identity headers.

## Package Layout

```text
src/main/java/com/generic/gateway/
├── configuration           # Spring and Netty infrastructure wiring
├── exception               # error contracts, classification, and response writing
├── filter                  # global request/response filters
├── http                    # HTTP header names and list handling
├── identity                # validated JWT identity extraction and propagation contracts
├── properties              # typed configuration and startup validation
├── ratelimit               # policy resolution and Redis enforcement
├── resilience              # retry and circuit-breaker behavior
├── security                # JWT contracts, decoding, and route authorization
└── validation              # startup and Bean Validation policies
```

## Security Approach

- Main JWT validation uses Spring Security OAuth2 Resource Server
- Route authorization is enforced by `RouteAuthorizationManager`; reactive method-security annotations are not used
- Public endpoints allow anonymous requests, but any presented Bearer token is still validated; malformed or expired credentials return `401`
- CSRF is disabled because API clients authenticate with Bearer tokens in the `Authorization` header; the Auth Service login/refresh/logout APIs return tokens in JSON, not session cookies
- Current Auth Service compatibility is provided through HMAC shared-secret validation
- Optional RSA/JWKS mode is supported for migration to a public-key model
- Approved HMAC algorithms: `HS256`, `HS384`, `HS512` (`gateway.security.jwt.hmac-algorithm`)
- The decoder enforces the configured algorithm and does not trust an untrusted JWT header algorithm
- Authorities are mapped from the configured `roles` JSON array claim without adding `ROLE_` automatically
- An empty `roles` array is valid for authentication; role-protected routes still require a matching authority
- Client-supplied `X-Authenticated-*` headers are always stripped before forwarding; the three mandatory identity headers cannot be disabled through configuration
- Additional internal headers configured in `gateway.identity.internal-headers` are also stripped
- Trusted headers added after JWT validation:
  - `X-Authenticated-User-Id` from the configured user-id claim (`sub` by default)
  - `X-Authenticated-User-Email` from the configured email claim when present
  - `X-Authenticated-User-Roles` as a comma-separated list derived from the JSON `roles` string array claim (for example `USER,AUTH_ADMIN`)
- `roles` must be a JSON string array such as `["USER", "AUTH_ADMIN"]`; each role is a case-sensitive ASCII name using only `A-Z`, `a-z`, `0-9`, `_`, `-`, `:`, `.` (no spaces, commas, control characters, or Unicode). Malformed claims are rejected during JWT validation
- `Authorization` is removed before downstream forwarding by default; when `gateway.identity.forward-authorization-header=true`, only validated Bearer tokens from authenticated JWT requests are forwarded

## JWT Modes

### HMAC mode

Use when the Auth Service still signs access tokens with a shared secret.

```yaml
gateway:
  security:
    jwt:
      mode: HMAC
      hmac-algorithm: ${GATEWAY_JWT_HMAC_ALGORITHM:HS256}
      shared-secret: ${GATEWAY_JWT_SHARED_SECRET}
      issuer: ${GATEWAY_JWT_ISSUER:auth-service}
```

Requirements:

- load the secret from environment or an external secret store
- never commit real secrets
- use a secret length that matches the configured algorithm (`HS256` ≥ 32 bytes, `HS384` ≥ 48 bytes, `HS512` ≥ 64 bytes)

Auth Service access-token contract today:

- signing: HMAC SHA-256 via JJWT `Keys.hmacShaKeyFor(...)`
- claims: `sub`, `email`, `roles` (JSON string array), `iss`, `iat`, `exp`
- no `aud` claim and no `token_type` claim in current Auth Service tokens
- audience validation is optional and only applied when `gateway.security.jwt.audiences` is configured

### JWKS mode

Preferred production mode once the Auth Service exposes RSA/JWKS.

```yaml
gateway:
  security:
    jwt:
      mode: JWKS
      jwk-set-uri: https://auth.example.com/.well-known/jwks.json
      issuer: https://auth.example.com
      jws-algorithms:
        - RS256
      jwk-set-connect-timeout: 5s
      jwk-set-read-timeout: 5s
```

JWKS mode validates issuer and optional audiences, restricts allowed asymmetric signature algorithms, and does not require a private key in the gateway. HMAC algorithms are rejected in JWKS mode.

Migration recommendation:

1. Add RSA signing to the Auth Service while keeping the same issuer and claims.
2. Expose a JWKS endpoint.
3. Switch the gateway to `mode: JWKS`.
4. Remove HMAC sharing between services.

## Configuration Model

The gateway is configuration-driven. Project teams should change YAML and environment variables, not Java code.

Main properties:

- `spring.cloud.gateway.routes`
- `gateway.security.public-endpoints`
- `gateway.security.authorization-rules`
- `gateway.security.claims.*`
- `gateway.identity.forward-authorization-header`
- `gateway.cors.*`
- `gateway.request.max-request-body-size`
- `gateway.server.max-initial-line-length`
- `gateway.server.max-header-size`
- `gateway.resilience.*`
- `gateway.rate-limit.*`
- `gateway.trusted-proxy.trusted-cidrs`
- `gateway.security.no-store-paths`
- `gateway.security.response-headers.*`

Only Actuator `health` and `info` are exposed by default. To expose metrics for a private
monitoring network, set `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE=health,info,metrics,prometheus`
and add explicit gateway authorization or network controls for `/actuator/metrics/**` and
`/actuator/prometheus`.

CORS restriction: if `gateway.cors.allow-credentials` is `true`, `gateway.cors.allowed-origins` must list explicit origins and must not contain `*`. Wildcard origins are allowed only when credentials are disabled. Invalid combinations fail fast at startup.

### Secure response headers (`gateway.security.no-store-paths`, `gateway.security.response-headers`)

`SecureResponseHeadersFilter` applies browser security headers on every response through `beforeCommit`, including successful proxied responses, gateway-generated errors, and downstream error responses.

**Always applied globally:**

```http
X-Content-Type-Options: nosniff
X-Frame-Options: DENY
Referrer-Policy: no-referrer
```

**Cache suppression** (`Cache-Control: no-store`, `Pragma: no-cache`) is applied only to configured sensitive paths (`gateway.security.no-store-paths`). Paths use the same Ant-style matcher as authorization and rate limiting. On those paths the gateway **forces** `no-store`, overriding any downstream `Cache-Control`. On all other routes the gateway preserves downstream cache headers when present and does not add `no-store` by default.

Default `no-store-paths`:

```yaml
gateway:
  security:
    no-store-paths:
      - /api/v1/auth/**
```

Example for additional sensitive endpoints:

```yaml
gateway:
  security:
    no-store-paths:
      - /api/v1/auth/**
      - /api/users/me
```

**HSTS** is opt-in, disabled by default for local HTTP development, and **gateway-owned**: any downstream `Strict-Transport-Security` value is removed and replaced only when the gateway policy applies. The `preload` directive is never added automatically (preload requires an explicit operational decision and browser registration).

```yaml
gateway:
  security:
    response-headers:
      hsts-enabled: false          # default
      hsts-max-age: 31536000       # default; seconds (1 year — suitable for production when enabled)
      hsts-include-subdomains: true # default; applies HSTS to every subdomain — enable only when all subdomains support HTTPS
```

When `hsts-enabled` is `true`, the gateway emits `Strict-Transport-Security` only for verified HTTPS requests. Direct HTTPS connections qualify. Behind a reverse proxy or ingress, `X-Forwarded-Proto: https` is honored only when the immediate remote address matches `gateway.trusted-proxy.trusted-cidrs`. Client-supplied forwarded protocol headers from untrusted sources are ignored. Forwarded client IPs are resolved from right to left through configured trusted proxies; malformed chains fall back to the immediate remote address. When HSTS is disabled or the request is not verified HTTPS, no `Strict-Transport-Security` header is sent.

**Intentionally omitted:**

- `X-XSS-Protection` (obsolete)
- `Content-Security-Policy` — this gateway proxies JSON APIs, not browser HTML documents. Add CSP only if the gateway itself serves HTML, Swagger UI, or another browser document; a restrictive default CSP can break Swagger or application frontends.

Incoming request size limits are configured in three separate places:

### Request line (`gateway.server.max-initial-line-length`)

Limits the incoming HTTP request line only: the method, request-target path, query string, and HTTP version (for example `GET /api/example/items?page=1 HTTP/1.1`). Oversized request lines are rejected by the Netty HTTP decoder before routing.

Default: `8KB`. Environment variable: `GATEWAY_SERVER_MAX_INITIAL_LINE_LENGTH`.

### Request headers (`gateway.server.max-header-size`)

Limits the combined size of incoming HTTP headers, including `Authorization` bearer tokens, cookies, and custom client headers. Oversized headers are rejected by the Netty HTTP decoder before routing.

Default: `16KB`. Environment variable: `GATEWAY_SERVER_MAX_HEADER_SIZE`.

The default `16KB` header limit is sized for typical Auth Service access tokens (`sub`, `email`, `roles`, issuer, and expiry claims). Applications with unusually large role or permission claims, embedded metadata, or additional custom JWT claims may need to raise `gateway.server.max-header-size`.

### Request body (`gateway.request.max-request-body-size`)

Request bodies are **not** limited by `gateway.server.*`. Body size must be limited through a separate mechanism: Spring Cloud Gateway's native `RequestSize` default filter (`spring.cloud.gateway.default-filters`), bound to `gateway.request.max-request-body-size`.

Default: `10MB`. Environment variable: `GATEWAY_MAX_REQUEST_BODY_SIZE`.

```yaml
spring:
  cloud:
    gateway:
      default-filters:
        - name: RequestSize
          args:
            maxSize: ${gateway.request.max-request-body-size}

gateway:
  request:
    max-request-body-size: ${GATEWAY_MAX_REQUEST_BODY_SIZE:10MB}
```

`RequestSize` compares the `Content-Length` header to the configured limit and returns `413 Payload Too Large` when the declared body size exceeds the limit. It does **not** inspect bytes as they stream.

Limitations to plan around:

- Requests **without** a `Content-Length` header are not rejected by `RequestSize`, including typical chunked uploads.
- **Chunked transfer encoding** is not counted against the limit by this filter.
- **Streaming uploads** are not bounded in flight; only a declared `Content-Length` is checked.
- **Multipart uploads** are limited only when the client sends an accurate `Content-Length` for the full request.

This is not a substitute for `spring.codec.max-in-memory-size`, which controls WebFlux codec buffering/aggregation rather than the maximum permitted request-body size.

Production deployments should also configure equivalent limits in the reverse proxy, ingress controller, or load balancer in front of the gateway. Coordinate the outer infrastructure limit with the gateway limit so failures are predictable (for example, reject at the edge before a large upload reaches the gateway JVM).

Netty decoder settings (`gateway.server.*`) do **not** limit request body size.

### Upstream HTTP client timeouts (`gateway.resilience.connect-timeout`, `gateway.resilience.response-timeout`)

Global downstream timeouts are configured once in `GatewayHttpClientConfiguration` via Reactor Netty `CONNECT_TIMEOUT_MILLIS` and `responseTimeout()`. There is no `ReadTimeoutHandler`, no additional `HttpClientCustomizer`, and no duplicate Spring Cloud Gateway global HTTP client timeout properties.

- `gateway.resilience.connect-timeout` (default `5s`, env `GATEWAY_CONNECT_TIMEOUT`) — maximum time to establish a TCP connection to an upstream host.
- `gateway.resilience.response-timeout` (default `10s`, env `GATEWAY_RESPONSE_TIMEOUT`) — maximum time to receive a complete upstream response after the connection is established.

Both values must be non-null, strictly positive durations. `connect-timeout` must also fit within `Integer.MAX_VALUE` milliseconds. Invalid values fail fast at startup with Bean Validation messages.

Mapped gateway error responses:

- connection failure, DNS failure, or unavailable upstream → `503` + `UPSTREAM_UNAVAILABLE`
- upstream response timeout → `504` + `UPSTREAM_TIMEOUT`

Correlation IDs are returned in the `X-Correlation-Id` response header
(`HttpHeaderNames.CORRELATION_ID`). Internal exception details are not exposed in the JSON body.

Individual routes may override the global defaults when a downstream service legitimately needs different behavior. Use route `metadata` values in milliseconds:

```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: slow-reporting-service
          uri: http://reporting:8080
          predicates:
            - Path=/api/reports/**
          metadata:
            connect-timeout: 10000
            response-timeout: 120000
```

Rules are deterministic:

1. `public-endpoints` are checked first by path and HTTP method.
2. The first matching authorization rule then applies.
3. If no authorization rule matches, authentication is still required.

Invalid rule shapes fail fast at startup.

Examples are in:

- `examples/application.yml`
- `examples/application-local.yml`

## Local Development

```bash
./mvnw clean verify
cp .env.example .env
docker compose up --build
```

The provided `docker-compose.yml` includes:

- `gateway`
- `auth-service` as an external image reference
- `redis`
- `example-service-stub` via WireMock

## Production Deployment Notes

- Prefer JWKS mode over HMAC for production
- Put Redis on a private network if rate limiting is enabled
- Keep Prometheus and metrics endpoints private
- Configure trusted proxies explicitly
- Disable authorization-header forwarding unless a downstream service explicitly needs raw bearer tokens
- Use short access-token TTLs because the current Auth Service does not immediately revoke issued access tokens

## Token Revocation Reality

Current Auth Service behavior:

- refresh-token revocation: supported
- refresh-token rotation: supported
- refresh-token reuse detection: supported
- logout: revokes refresh tokens
- immediate access-token revocation: **not supported**

That means gateway-side local JWT validation will continue to accept a previously issued access token until it expires.

## Error Model

Gateway-owned failures use the inlined `com.generic.gateway.exception.ErrorResponse` JSON contract:

```json
{
  "timestamp": "2026-01-01T12:00:00Z",
  "status": 401,
  "code": "UNAUTHORIZED",
  "message": "Authentication is required",
  "path": "/api/example/resource",
  "fieldErrors": []
}
```

Correlation IDs are returned in the `X-Correlation-Id` response header
(`HttpHeaderNames.CORRELATION_ID`, set by `CorrelationIdWebFilter`), not in the error body.

The gateway produces its own responses for authentication, authorization, timeouts, circuit-breaker failures, rate-limit failures, and upstream resolution failures.

## OpenAPI Note

The gateway does not own business-domain APIs. Swagger/OpenAPI should be published by the Auth Service and downstream business services, not by the gateway as if it were the source of those operations.

## Adoption Guide

1. Deploy a dedicated gateway instance for one application/system.
2. Configure `GATEWAY_JWT_SHARED_SECRET` or switch to JWKS settings.
3. Configure `spring.cloud.gateway.routes`.
4. Configure `gateway.security.public-endpoints`.
5. Configure `gateway.security.authorization-rules`.
6. Configure CORS allowed origins. If `allow-credentials` is `true`, use explicit origins only (never `*`).
7. Configure trusted proxies.
8. Start the gateway.
9. Verify login through the gateway.
10. Call a protected downstream endpoint.

## curl Examples

### Login through the gateway

```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@demo.local","password":"ChangeMe123!"}'
```

### Refresh

```bash
curl -X POST http://localhost:8080/api/v1/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken":"<refresh-token>"}'
```

### Public endpoint

```bash
curl http://localhost:8080/actuator/health
```

### Authenticated downstream call

```bash
curl http://localhost:8080/api/example/orders \
  -H "Authorization: Bearer <access-token>"
```

### Admin-only call

```bash
curl -X POST http://localhost:8080/api/admin/users \
  -H "Authorization: Bearer <access-token>"
```

### Expected 401

```bash
curl http://localhost:8080/api/example/orders
```

### Expected 403

```bash
curl http://localhost:8080/api/admin/users \
  -H "Authorization: Bearer <non-admin-token>"
```

### Expected 429

```bash
curl http://localhost:8080/api/example/orders \
  -H "Authorization: Bearer <access-token>"
```

## Troubleshooting

- `401 Unauthorized`: check issuer, secret/JWKS, token expiry, and claim mapping
- `403 Forbidden`: check route rule order and roles claim contents
- `429 Too Many Requests`: confirm Redis health and limit policy
- `503 Service Unavailable`: check DNS, route URIs, circuit-breaker state, and upstream availability
- `504 Gateway Timeout`: increase response timeout or inspect downstream latency

## Commands

```bash
./mvnw clean verify
docker compose up --build
```
