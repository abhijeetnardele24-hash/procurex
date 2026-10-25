# ADR-002: Authentication, Session Management, and MFA

## Status
Accepted

## Context
Enterprise procurement requires robust security controls against credential stuffing, brute-force attacks, session hijacking, and unauthorized account access (FR-AUTH-001 through FR-AUTH-009). Storing tokens in client-side storage (such as `localStorage`) exposes the application to XSS token theft.

## Decision
1. **Password Hashing**: We use **Argon2id** (`argon2-jvm` / Spring Security Argon2PasswordEncoder) with explicit parameters (`memory=65536, iterations=3, parallelism=1`).
2. **Session Model**: Server-side, database-backed sessions with opaque random identifiers (UUIDv4).
   - Session identifiers are set in `HttpOnly`, `Secure` (in production), `SameSite=Lax` cookies.
   - Sessions are bounded by an inactivity timeout (30 minutes) and absolute lifetime (12 hours).
   - All sessions are individually revocable; deactivating an account or administrative revocation invalidates all active sessions immediately (`FR-AUTH-007`).
3. **CSRF Protection**: State-changing requests (`POST`, `PUT`, `DELETE`, `PATCH`) must supply a CSRF token.
   - We use Spring Security's `CookieCsrfTokenRepository` with `HttpOnly=false` for the CSRF cookie, sent by the SPA client via the `X-XSRF-TOKEN` header.
4. **Multi-Factor Authentication (MFA)**:
   - Time-Based One-Time Passwords (TOTP RFC 6238) using HMAC-SHA1 and 30-second intervals.
   - Privileged roles (Administrator, Procurement Manager) require MFA enrollment.
   - MFA secrets are encrypted at rest using AES-256-GCM.
   - Single-use cryptographically random recovery codes (8 codes generated at enrollment) hashed with Argon2id.
5. **Rate Limiting & Account Lockout**:
   - 5 failed consecutive authentication attempts triggers a 15-minute temporary lockout (`FR-AUTH-005`).
   - Non-enumerating responses: Login failures, password reset requests, and invitation verification return generic responses to prevent user enumeration.

## Consequences
- **Positive**: Immune to localStorage token theft, full session revocation capabilities, enterprise-grade authentication.
- **Negative**: Requires database write on login/logout and session validation lookup; mitigated via indexed session token lookup.
