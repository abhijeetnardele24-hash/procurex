# Security Policy for ProcureX

ProcureX takes data protection, financial integrity, and application security seriously.

---

## 1. Supported Versions

| Version | Supported          |
| ------- | ------------------ |
| 1.0.x (Phase 1) | :white_check_mark: |
| < 1.0.0 | :x:                |

---

## 2. Reporting a Vulnerability

If you discover a security vulnerability, please do **NOT** open a public GitHub issue. Instead, report it responsibly:

1. Email the core security team at `security@procurex.io` (or the repository owner).
2. Include:
   - Vulnerability description and impact.
   - Proof-of-concept steps or HTTP request payloads.
   - Affected endpoints or components.
3. You will receive an initial response within 24 hours.
4. Security fixes will be released in coordinated patch releases.

---

## 3. Mandatory Security Architecture Controls

ProcureX enforces strict architectural controls across the codebase:
- **Tenant Isolation**: Multi-tenant database queries must include tenant predicate (`organization_id`). Direct object references (IDOR) across tenants are strictly blocked.
- **Server-Side Authorization**: `@PreAuthorize` guards verify user role, organization ownership, and workflow state. Frontend guards are ergonomic only.
- **Session Protection**: Server-side opaque sessions in `HttpOnly`, `Secure`, `SameSite=Lax` cookies. No access tokens in `localStorage`.
- **CSRF Defense**: `CookieCsrfTokenRepository` with `X-XSRF-TOKEN` headers required on all mutating endpoints.
- **Password Security**: Argon2id adaptive password hashing (`memory=65536, iterations=3, parallelism=1`).
- **MFA Enforcement**: Privileged roles require RFC 6238 TOTP verification with single-use recovery codes.
- **Sensitive Data Masking**: Bank details are encrypted at rest with AES-256-GCM, masked in UI, and excluded from general queries and logs.
- **Safe File Attachments**: Magic-byte signature verification, 10MB limits, and strict `Content-Disposition: attachment` response headers.
- **Append-Only Auditing**: Material events are recorded transactionally and cannot be updated or deleted by any user or administrator.
