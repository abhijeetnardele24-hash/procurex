# ProcureX 50% Implementation Plan & Execution Roadmap

**Authoritative Baseline**: `docs/SRS-WT.pdf`  
**Execution Contract**: `docs/PROCUREX-50-PERCENT-IMPLEMENTATION-PROMPT.md`  
**Target Branch**: `codex/procurex-phase-1`  
**Target Scope**: 67 of 134 Functional Requirements (50.0%)

---

## 1. Executive Summary & Exact Scope Boundary

ProcureX is an enterprise B2B procurement and vendor-management platform. This 50% milestone delivers a fully functional, hardened, and auditable **request-to-approved-requisition** slice.

### In-Scope Functional Requirements (67 Items)
1. **Authentication & Identity (`FR-AUTH-001` - `FR-AUTH-009`)**: 9 items
   - User authentication, normalized email uniqueness, password complexity/history, password reset token lifecycle, brute-force lock/throttle, account lifecycle (active/suspended/deactivated), session management & revocation, TOTP MFA with recovery codes, audit logging of auth events.
2. **Organization & Access (`FR-ORG-001` - `FR-ORG-006`)**: 6 items
   - Organization tenant master data, departments, locations, user invitation & role assignments, administrator role delegation limits, delegation with time-bounds and reasons, delegated audit attribution, numbering sequences & document prefixes.
3. **Vendor Management & Onboarding (`FR-VEN-001` - `FR-VEN-012`)**: 12 items
   - Vendor invitations with expiry, registration from token, company & contact master data, duplicate detection (tax ID, normalized name), compliance document uploads (type/expiry/issue), document expiration alerts, staff review (approve/reject/return/suspend/reactivate), status audit events, suspended vendor transaction prohibition, strict vendor tenant isolation, encrypted & masked vendor bank details (feature-flagged).
4. **Categories & Units (`FR-CAT-001` - `FR-CAT-005`)**: 5 items
   - Hierarchical category tree, active/inactive lifecycle, units of measure with quantity validation, internal catalog items with specifications, vendor-category assignment review.
5. **Purchase Requisitions (`FR-REQ-001` - `FR-REQ-012`)**: 12 items
   - Draft creation, requisition header & line items, unit price & line item specs, fixed-precision monetary calculations (`BigDecimal`), attachments with file controls, draft editing, server validation before submit, approval workflow generation, approver return for correction, cancellation workflow, unique org reference number, bounded search & filter.
6. **Sequential Approvals (`FR-APR-001` - `FR-APR-010`)**: 10 items
   - Rule-based approval step determination (amount, department, category), sequential approval step enforcement, decision capture (approve/reject/return with mandatory comment on reject/return), financial authority limit enforcement, self-approval prohibition, immutable decision records & data version reviewed, rejected requisition terminal state, material change re-approval invalidation, overdue task indicators, approval timeline & task inbox.
7. **Protected Documents (`FR-DOC-001`, `FR-DOC-002`, `FR-DOC-003`, `FR-DOC-005`, `FR-DOC-006`)**: 5 items
   - File validation (magic bytes, MIME type, size limit 10MB), metadata separation in DB, authorized short-lived access, safe download headers (`Content-Disposition: attachment`, nosniff, frame-ancestors 'none'), document replacement versioning & retention. (`FR-DOC-004` malware scanning explicitly deferred).
8. **Audit Trail (`FR-AUD-001` - `FR-AUD-005`)**: 5 items
   - Append-only transactional audit events, standardized event schema (actor, role, org, target, timestamp, correlationId, outcome, delta), strict exclusion of passwords/tokens/secrets, auditor search & export, immutability (no update/delete permissions).
9. **Administration & Reference Data (`FR-ADM-001` - `FR-ADM-003`)**: 3 items
   - Reference data & rule administration, configuration validation & versioning, soft-deactivation instead of deletion for referenced records.

### Explicitly Deferred (Phase 2 Scope - 67 Items)
- RFQ Management (`FR-RFQ-001` - `FR-RFQ-010`)
- Vendor Quotations (`FR-QUO-001` - `FR-QUO-010`)
- Technical/Commercial Evaluation & Award (`FR-EVL-001` - `FR-EVL-010`)
- Purchase Orders (`FR-PO-001` - `FR-PO-010`)
- Receipts & Inspection (`FR-REC-001` - `FR-REC-006`)
- Vendor Performance & Scorecards (`FR-PERF-001` - `FR-PERF-004`)
- Deferred Notifications (`FR-NOT-001` - `FR-NOT-006`)
- Advanced Reports & Large Async Exports (`FR-RPT-001` - `FR-RPT-007`)
- Malware scanning provider integration (`FR-DOC-004`)

---

## 2. Technical Architecture & Technology Baseline

### Monorepo Structure
```text
procurex/
├── apps/
│   ├── web/                    # React 18 + TypeScript + Vite + TanStack Query + Bootstrap 5 Sass
│   └── api/                    # Java 21 LTS + Spring Boot 3.3.x + Spring Security + Spring Data JPA
├── docs/
│   ├── architecture/           # Architecture diagrams and system context
│   ├── decisions/              # ADR-001 through ADR-010
│   ├── runbooks/               # Local dev, deployment, rollback, incident runbooks
│   └── traceability/           # phase-1.csv (67 requirement matrix)
├── infra/
│   ├── compose/                # Local Docker Compose setup (Postgres, Mailpit, MinIO)
│   └── deployment/             # Multi-stage production Dockerfile and Render Blueprint
├── .github/
│   ├── workflows/              # ci.yml (quality gates, tests, security scans), deploy.yml
│   ├── ISSUE_TEMPLATE/
│   ├── PULL_REQUEST_TEMPLATE.md
│   └── CODEOWNERS
├── compose.yaml
├── render.yaml
├── CONTRIBUTING.md
├── SECURITY.md
├── README.md
└── .env.example
```

### Backend Foundation
- **Language**: Java 21 LTS
- **Framework**: Spring Boot 3.3.5
- **Security**: Spring Security 6, Argon2id password hashing, database-backed sessions with `HttpOnly` `SameSite=Lax` cookies, Spring Security CSRF with `CookieCsrfTokenRepository`.
- **MFA**: TOTP RFC 6238 via java-otp / google-authenticator library, encrypted seed storage, single-use recovery codes.
- **Data & Transactions**: Spring Data JPA, Hibernate, PostgreSQL, Flyway migrations (`db/migration/V1__*.sql`).
- **Isolation**: Tenant-scoped queries with mandatory `organization_id` predicates; UUIDv4 primary keys.
- **Arithmetic**: `BigDecimal` / `NUMERIC(15, 2)` for monetary values; `NUMERIC(12, 4)` for quantities.
- **Documents**: Storage abstraction (`StorageService`) with Local Filesystem provider for dev and S3-compatible provider for cloud; magic byte verification (`Tika` / header bytes).
- **Email**: Notification Outbox pattern with transactional persistence; Resend HTTP API adapter for production, Mailpit adapter for local dev.

### Frontend Foundation
- **Framework**: React 18 with strict TypeScript and Vite.
- **Routing & State**: React Router v6, TanStack Query (server state), React Hook Form with Zod schemas.
- **Design System & Styling**: Custom SCSS design tokens (Procurement Ink `#152536`, Ledger Blue `#1F5A7A`, Action Cobalt `#175CD3`, Verified Teal `#087E8B`, Review Amber `#B54708`, Work Surface `#F5F7F9`), IBM Plex Sans typography, 8px spacing, signature control strip, full WCAG 2.2 AA accessibility, responsive stacked layouts.
- **API Client**: Strongly typed TypeScript API client matching OpenAPI schema.

---

## 3. Architecture Decision Records (ADRs) to Commit

1. **ADR-001**: Logical multi-tenancy enforced by mandatory `organization_id` on tenant records.
2. **ADR-002**: Database-backed opaque sessions in `HttpOnly` cookies, CSRF tokens, Argon2id, and TOTP MFA.
3. **ADR-003**: Role-based access control (RBAC), separation of duties, and self-approval prevention.
4. **ADR-004**: Sequential approval workflow engine with snapshotting and optimistic locking.
5. **ADR-005**: Monetary precision, INR currency baseline, and line-item calculation rules.
6. **ADR-006**: Feature-flagged encrypted vendor bank details with application-layer AES-GCM-256.
7. **ADR-007**: Protected document storage, magic-byte validation, and quarantine status without premature malware claim.
8. **ADR-008**: Transactional email outbox pattern with Resend and Mailpit adapters.
9. **ADR-009**: $0 Free-tier deployment on Render (Single Web Service serving API + React static bundle) and Neon PostgreSQL.
10. **ADR-010**: Monorepo build toolchain (Maven Wrapper, npm workspaces, multi-stage Dockerfile).

---

## 4. Atomic Commit Progression Plan

Each commit will be verified with automated checks and reference relevant SRS requirement IDs in the commit message:

1. `chore(repo): establish monorepo toolchain and quality gates`
2. `docs(adr): record phase-one architecture and security decisions`
3. `feat(platform): add database migrations tenancy and audit foundation`
4. `feat(auth): implement secure authentication and session lifecycle`
5. `feat(organization): add organization users roles and reference data`
6. `feat(vendor): deliver invitation onboarding and governance workflow`
7. `feat(catalog): add category and unit administration`
8. `feat(requisition): deliver draft calculation and submission workflow`
9. `feat(approval): add rule-based sequential approvals and history`
10. `feat(documents): add protected attachment lifecycle`
11. `feat(web): complete enterprise workflows and responsive states`
12. `ci(delivery): add security gates container build and free deployment`
13. `test(acceptance): verify critical journeys and traceability`
14. `docs(release): document demo operations limitations and evidence`
