# Security Policy

## Reporting

Report security issues privately to the maintainers for the project that adopted this gateway.

## Supported Modes

- Preferred production mode: RSA/JWKS validation with the gateway holding only the public key or JWKS URI.
- Backward-compatible mode for the current Auth Service: HMAC validation with a shared secret loaded from environment or an external secret manager.

## Operational Requirements

- Do not expose downstream services publicly in production.
- Do not commit JWT secrets, private keys, refresh tokens, or real `.env` files.
- Keep access tokens short-lived because the current Auth Service does not support immediate access-token revocation.
- Restrict actuator metrics and Prometheus scraping to private networks.
- Treat `X-Authenticated-*` headers as internal-only and trust them only when they come from the gateway.
