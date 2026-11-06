# ProcureX 100% SRS Product Architecture & Technical Design Specification

**Document Reference**: `SPEC-PROCUREX-100-PERCENT`  
**Date**: 2026-11-06  
**Status**: APPROVED BASELINE ARCHITECTURE  
**Target Release**: ProcureX 1.0 (100% SRS Functional Scope: 134 Requirements)  
**Authoritative Scope**: `docs/SRS-WT.pdf` (All 134 Functional Requirements `FR-*`)

---

## 1. Executive Summary & Vision

ProcureX is an enterprise-grade, secure, multi-tenant B2B Procurement and Vendor Management Platform. Following the verified completion of Phase 1 (covering 67 foundational requirements), this specification defines the target architecture, domain models, database schema, API contracts, security enforcement, user experience, and testing harness to achieve **100% completion of the 134 SRS-defined requirements**.

The system operates as a unified, robust modular monolith built with Java 21 / Spring Boot on the backend, React 18 / TypeScript / Vite on the frontend, and PostgreSQL for relational persistence, audit immutability, and state consistency.

---

## 2. Permanent Four-Role Architecture

The entire platform is consolidated into **exactly four permanent canonical roles**:

1. **`ADMINISTRATOR`** (Display Label: *Procurement Administrator*)
2. **`REQUESTER`** (Display Label: *Requester*)
3. **`APPROVER`** (Display Label: *Approver*)
4. **`VENDOR_USER`** (Display Label: *Vendor User*)

### 2.1 Role Elimination: `PROCUREMENT_MANAGER`
The legacy role `PROCUREMENT_MANAGER` is permanently eliminated:
- Its domain responsibilities (catalog administration, vendor governance, sourcing/RFQ creation, quotation evaluation, award recommendations, purchase order issuance, receiving oversight) are merged into **`ADMINISTRATOR` (Procurement Administrator)**.
- Database migration `V10__consolidate_four_roles.sql` migrates all existing user records with role `PROCUREMENT_MANAGER` to `ADMINISTRATOR`.
- Active sessions for migrated users are immediately revoked to force clean re-authentication under the consolidated role.
- Historical audit event actor roles are preserved as immutable historical records.

### 2.2 Role Responsibility & Separation of Duties (SoD) Matrix

| Domain Operation | ADMINISTRATOR | REQUESTER | APPROVER | VENDOR_USER | SoD Enforcement Rules |
| :--- | :---: | :---: | :---: | :---: | :--- |
| **Org & User Admin** | Read / Write | Forbidden | Forbidden | Forbidden | Only Admin manages tenants, departments, users, settings. |
| **Audit Log Inspection** | Read Only | Forbidden | Forbidden | Forbidden | Audit records are immutable; no user can update/delete. |
| **Catalog & Categories** | Read / Write | Read Only | Read Only | Forbidden | Admin manages master items/pricing; Requester selects. |
| **Requisition Drafting** | Read / Write | Read / Write | Forbidden | Forbidden | Requester builds line items; calculates totals. |
| **Requisition Submission** | Read / Write | Submit | Forbidden | Forbidden | Submission locks version, triggers approval workflow. |
| **Requisition Approval** | Forbidden* | Forbidden | Approve/Reject/Return | Forbidden | **Self-approval strictly blocked** (`FR-APR-005`). Admin cannot decide unless explicitly assigned as an approver. |
| **Vendor Governance** | Invite / Approve / Suspend | Read Only | Read Only | Self-Profile Only | Admin reviews compliance documents and approves status. |
| **RFQ Sourcing Events** | Create / Publish / Amend | Read Only (Own) | Read Only | View Invited RFQs | Sourcing restricted to approved active vendors (`FR-RFQ-004`). |
| **Quotation Submission** | View Sealed / Post-Deadline | Forbidden | Forbidden | Draft / Submit / Withdraw | Sealed bids: competitor bids & internal scores strictly hidden from vendors (`FR-QUO-006`, `FR-EVL-010`). |
| **Evaluation & Award** | Evaluate / Score / Award | Read Only | Forbidden | Forbidden | Controlled quotation opening; justification required for non-lowest price. |
| **Purchase Orders** | Generate / Issue / Revise | Read Only (Own) | Sign-off (if rule) | Acknowledge / Reject | PO generated from approved award with org sequence (`FR-PO-001`, `FR-PO-003`). |
| **Receiving (GRN/SRN)** | Record / Discrepancy | Read Only | Forbidden | View Delivery Status | Receiver records accepted/rejected quantities; updates PO status. |
| **Vendor Scorecards** | Create / Publish Review | Read Only | Forbidden | View Released Scores | Weighted criteria; trends visible internally; released views only to vendor. |
| **Reports & Dashboards** | Full Org Analytics | Personal Reqs | Approval Tasks | Own RFQs & Orders | Strict object-level filtering; CSV injection sanitized (`FR-RPT-004`). |

---

## 3. Modular Monolith Bounded Contexts

```
apps/api/src/main/java/com/procurex/
├── identity/          # Authentication, Argon2id, Sessions, 4 Roles, MFA
├── organization/      # Multi-tenancy, Departments, Locations, Delegations
├── audit/             # Append-only immutable audit trail, correlation IDs
├── document/          # Virus-scan boundary, magic-byte checks, secure streaming
├── catalog/           # Categories, Units of Measure, Catalog Items
├── vendor/            # Vendor directory, compliance docs, AES-256-GCM bank details
├── requisition/       # Requisitions, line items, versions, lifecycle state machine
├── approval/          # Sequential approval engine, rule matrix, SLA & escalations
├── sourcing/          # RFQ management, vendor invitations, amendments, deadlines
├── quotation/         # Vendor bids, taxes, discounts, sealed bidding, withdrawal
├── evaluation/        # Side-by-side comparison, weighted scoring, justification
├── award/             # Award recommendations, approvals, No-Award decisions
├── order/             # Purchase Orders, revisions, cancellations, PDF generator
├── receipt/           # Receipts (GRN/SRN), partials, damaged/rejected items
├── performance/       # Vendor performance evaluations, criteria, score trends
├── notification/      # In-app notifications, transactional outbox, retry logic
└── reporting/         # Role-scoped analytics, dashboard counters, safe CSV exports
```

---

## 4. End-to-End Business Lifecycles & State Machines

### 4.1 Request-to-Pay Lifecycle Flow
1. **Requisition**: `DRAFT` ➔ `SUBMITTED` ➔ `UNDER_APPROVAL` ➔ `APPROVED` (or `REJECTED` / `RETURNED_FOR_CORRECTION` / `CANCELLED`).
2. **Sourcing (RFQ)**: `DRAFT` ➔ `SCHEDULED` ➔ `OPEN` ➔ `CLOSED` ➔ `EVALUATING` ➔ `AWARDED` (or `CANCELLED` / `NO_AWARD`).
3. **Quotation**: `DRAFT` ➔ `SUBMITTED` ➔ `UNDER_EVALUATION` ➔ `AWARDED` (or `REJECTED` / `WITHDRAWN`).
4. **Award**: `RECOMMENDED` ➔ `APPROVED` (or `REJECTED`).
5. **Purchase Order**: `DRAFT` ➔ `PENDING_APPROVAL` ➔ `APPROVED` ➔ `ISSUED` ➔ `ACKNOWLEDGED` ➔ `PARTIALLY_RECEIVED` ➔ `COMPLETED` (or `CANCELLED` / `CLOSED`).
6. **Receipt**: `RECORDED` (Accepted, Rejected, Damaged quantities logged against PO line items).
7. **Performance Review**: `DRAFT` ➔ `PUBLISHED` (Read-only scorecard with weighted criteria).

---

## 5. Database Architecture & Flyway Migration Strategy

### 5.1 Flyway Roadmap
- `V1` to `V9`: Existing verified Phase 1 migrations.
- `V10__consolidate_four_roles.sql`: Eliminate `PROCUREMENT_MANAGER`, migrate existing users to `ADMINISTRATOR`, invalidate active sessions.
- `V11__init_sourcing_and_rfq.sql`: `rfqs`, `rfq_lines`, `rfq_vendor_invitations`, `rfq_clarifications`.
- `V12__init_quotations.sql`: `quotations`, `quotation_lines`, `quotation_attachments`.
- `V13__init_evaluations_and_awards.sql`: `quotation_evaluations`, `evaluation_scores`, `sourcing_awards`.
- `V14__init_purchase_orders.sql`: `purchase_orders`, `purchase_order_lines`, `purchase_order_revisions`.
- `V15__init_receipts_and_performance.sql`: `receipts`, `receipt_lines`, `vendor_performance_reviews`, `review_criteria_scores`.
- `V16__init_notifications_and_reporting.sql`: `notifications`, `notification_outbox`, `report_export_jobs`.

---

## 6. Frontend Warm Precision Liquid Glass Architecture

- **Color System**: Warm ivory/beige canvases (`#FAF8F5`, `#F3EFEA`), deep charcoal/pine nav rails (`#121816`), warm amber/copper accent (`#C27835`).
- **Liquid Glass Materials**: Frosted translucent cards (`rgba(255, 255, 255, 0.72)` with `backdrop-filter: blur(12px)`), crisp 1px borders (`rgba(200, 190, 180, 0.35)`).
- **Navigation**: NavRail with 4-role permission gates; clear visual indication of active workspace.
- **Responsiveness**: Fluid layout verified at desktop (1440×900, 1280×800), tablet (1024×768, 768×1024), and mobile (390×844, 360×800) with zero horizontal overflow.
- **Accessibility**: WCAG 2.2 AA compliant focus traps, aria landmarks, skip links, contrast ratios >= 4.5:1.

---

## 7. Security & OWASP Hardening Baseline

1. **Authentication**: Argon2id password hashing, session cookies with `HttpOnly; SameSite=Lax`, brute-force lockout, single-use reset tokens.
2. **Authorization**: Deny-by-default Spring Security `@PreAuthorize` method security; multi-tenant org filtering on every query.
3. **Data Protection**: AES-256-GCM authenticated encryption for vendor bank details (`FR-VEN-012`), UI masking.
4. **Document Security**: Magic byte inspection, anti-executable headers (`X-Content-Type-Options: nosniff`), virus-quarantine simulation boundary (`FR-DOC-004`).
5. **CSV Injection Prevention**: Formulas beginning with `=`, `+`, `-`, `@` sanitized with leading apostrophes (`FR-RPT-004`).
6. **Audit Immutability**: Dedicated append-only `audit_events` table; prohibited from UPDATE and DELETE operations at both API and repository levels.
