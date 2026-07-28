# Api-Gateway-service

Reusable **Spring Cloud Gateway** for microservice systems. Validates JWTs from an auth service, enforces route-level authorization, and forwards trusted identity headers to downstream services.

The runnable module lives in [`generic-api-gateway/`](generic-api-gateway/).

## Features

- **JWT resource server** — HMAC (shared secret) or JWKS (RSA) validation, aligned with a typical auth-service contract (`sub`, `email`, `roles`)
- **Route authorization** — role-based rules per path and HTTP method
- **Trusted identity propagation** — strips spoofed `X-Authenticated-*` headers and sets trusted ones for downstream calls
- **CORS** — validated configuration (no `*` origins when credentials are enabled)
- **Rate limiting** — optional Redis-backed limits for auth, authenticated, and anonymous traffic
- **Resilience** — circuit breaker, retries, and timeouts via Resilience4j
- **Security headers** — HSTS and related response hardening
- **Unified errors** — consistent JSON error contract with correlation IDs
- **Startup validation** — fails fast on invalid gateway configuration

## Stack

- Java 17
- Spring Boot 3.3.5
- Spring Cloud Gateway 2023.0.3
- Spring Security OAuth2 Resource Server
- Redis (optional, for rate limiting)
- Resilience4j

## Quick start

### Prerequisites

- JDK 17+
- Maven 3.9+ (or use the included wrapper in `generic-api-gateway/`)
- Docker (optional, for local dependencies or full containerized stack)

### Docker scripts

Like the auth-service repo, helper scripts live in [`scripts/`](scripts/):

| Script | Purpose |
|--------|---------|
| `scripts/dev-up.ps1` / `dev-up.sh` | Start Redis + WireMock stub (default) |
| `scripts/dev-up.ps1 -Auth` / `dev-up.sh --auth` | Also start auth-service container |
| `scripts/dev-up.ps1 -App` / `dev-up.sh --app` | Full stack: gateway + auth + dependencies |
| `scripts/dev-down.ps1` / `dev-down.sh` | Stop compose services |
| `scripts/test.ps1` / `test.sh` | Run `./mvnw clean verify` |

```powershell
# Dependencies only (run gateway on host with examples/application-local.yml)
.\scripts\dev-up.ps1

# Full stack in Docker (set AUTH_SERVICE_IMAGE if not using the compose default)
.\scripts\dev-up.ps1 -App
```

Docker files: [`generic-api-gateway/Dockerfile`](generic-api-gateway/Dockerfile), [`generic-api-gateway/docker-compose.yml`](generic-api-gateway/docker-compose.yml).

### Run locally

```bash
cd generic-api-gateway

# Required when using HMAC JWT mode (minimum 32 bytes)
export GATEWAY_JWT_SHARED_SECRET=01234567890123456789012345678901

./mvnw spring-boot:run
```

On Windows (PowerShell):

```powershell
cd generic-api-gateway
$env:GATEWAY_JWT_SHARED_SECRET = "01234567890123456789012345678901"
.\mvnw.cmd spring-boot:run
```

See [`generic-api-gateway/examples/application.yml`](generic-api-gateway/examples/application.yml) for a full routing and authorization example.

### Build and test

```bash
cd generic-api-gateway
export GATEWAY_JWT_SHARED_SECRET=01234567890123456789012345678901
./mvnw clean verify
```

## Configuration

All settings are under the `gateway` prefix. Key areas:

| Area | Purpose |
|------|---------|
| `gateway.security.jwt` | JWT validation mode, secret or JWKS URI, issuer, audiences |
| `gateway.security.public-endpoints` | Paths that skip authentication |
| `gateway.security.authorization-rules` | Required roles per route |
| `gateway.cors` | Allowed origins, methods, headers |
| `gateway.identity` | Whether to forward the `Authorization` header downstream |
| `gateway.rate-limit` | Redis-backed rate limits (disabled by default) |
| `gateway.resilience` | Timeouts, retries, circuit breaker |
| `gateway.trusted-proxy` | CIDRs allowed to set `X-Forwarded-*` headers |

Routes are standard Spring Cloud Gateway routes in `spring.cloud.gateway.routes`.

Default application config: [`generic-api-gateway/src/main/resources/application.yml`](generic-api-gateway/src/main/resources/application.yml).

## Auth service contract

Designed to work with JWT access tokens that include:

- `sub` — user id
- `email` — user email (optional depending on config)
- `roles` — list of role names (e.g. `AUTH_ADMIN`, `USER`)

Public auth endpoints (`/api/v1/auth/login`, `/register`, `/refresh`, etc.) are unauthenticated by default.

## CI

GitHub Actions runs a full `./mvnw clean verify` on every push and pull request to `main`/`master`, including a **100% line coverage** gate via JaCoCo.

Workflow: [`.github/workflows/ci.yml`](.github/workflows/ci.yml)

```text
checkout → JDK 17 → docker info → mvnw clean verify
```

To run the same checks locally:

```powershell
.\scripts\test.ps1
```

## Project layout

```
Api-Gateway-service/
├── README.md
├── scripts/               # dev-up, dev-down, test (PowerShell + bash)
└── generic-api-gateway/
    ├── pom.xml
    ├── examples/          # Sample application.yml files
    ├── src/main/java/     # Gateway implementation
    └── src/test/java/     # Unit and integration tests
```

## License

Add your license here.
