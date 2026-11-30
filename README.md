# ProcureX

> A secure, auditable B2B procurement and vendor management platform for managing the complete purchase lifecycle - from requisition and approval to sourcing, purchase order issuance, receipt, and vendor performance review.

[![Status](https://img.shields.io/badge/status-requirements%20baseline-1f6feb)](#project-status)
[![Architecture](https://img.shields.io/badge/architecture-modular%20monolith-8250df)](#system-architecture)
[![Frontend](https://img.shields.io/badge/frontend-React%20%2B%20TypeScript-149eca)](#technology-stack)
[![Backend](https://img.shields.io/badge/backend-Java%20%2B%20Spring%20Boot-6db33f)](#technology-stack)
[![Database](https://img.shields.io/badge/database-PostgreSQL-4169e1)](#technology-stack)

## Table of contents

- [Overview](#overview)
- [Project status](#project-status)
- [Problem statement](#problem-statement)
- [Objectives and success criteria](#objectives-and-success-criteria)
- [Users and roles](#users-and-roles)
- [Release scope](#release-scope)
- [Core business workflow](#core-business-workflow)
- [System architecture](#system-architecture)
- [Domain modules](#domain-modules)
- [Technology stack](#technology-stack)
- [Data architecture](#data-architecture)
- [API design](#api-design)
- [Security and privacy](#security-and-privacy)
- [Reliability, performance, and accessibility](#reliability-performance-and-accessibility)
- [Testing strategy](#testing-strategy)
- [Deployment and operations](#deployment-and-operations)
- [Planned repository structure](#planned-repository-structure)
- [Local development](#local-development)
- [Delivery roadmap](#delivery-roadmap)
- [Open decisions](#open-decisions)
- [Contributing](#contributing)
- [Documentation](#documentation)

## Overview

ProcureX replaces fragmented procurement processes spread across email, spreadsheets, paper approvals, and messaging tools with one controlled system of record. It gives internal teams and vendors a consistent workflow, makes responsibility visible at each stage, and preserves the evidence behind approvals and commercial decisions.

The first release is designed as a responsive web application backed by a versioned REST API. The backend follows a modular-monolith architecture so workflows that span requisitions, approvals, quotations, awards, and purchase orders can remain transactionally consistent without introducing premature distributed-system complexity.

## Project status

ProcureX enforces the permanent **four-role enterprise architecture** (`ADMINISTRATOR`, `REQUESTER`, `APPROVER`, `VENDOR_USER`) across end-to-end procurement modules (IAM, Organization, Vendor Onboarding, Requisitions, Sequential Approvals, Sourcing/RFQ, Quotations, Evaluation & Award, Purchase Orders, Goods Receipt, Scorecards, Reporting, and Audit Trail). Live verification status and remaining security/infrastructure hardening gates are tracked in [docs/release-evidence/1.0/completion-ledger.md](docs/release-evidence/1.0/completion-ledger.md).

| Area | State |
| --- | --- |
| Software Requirements Specification | Baseline defined (`docs/SRS-WT.pdf`, 134 FR identifiers tracked) |
| Architecture & Modular Monolith | **Implemented** |
| Backend-Enforced Authorization | **Enforced (4 Canonical Roles, Deny by Default)** |
| Frontend Web Client & Design System | **Warm Precision Liquid Glass (React 18 + Vite + TypeScript)** |
| Remaining Release Blockers | Tracked in [completion-ledger.md](docs/release-evidence/1.0/completion-ledger.md) (security, CI, and deployment hardening) |

## Problem statement

Manual procurement introduces recurring operational and governance risks:

- approvals happen outside a controlled workflow;
- vendor records and compliance documents become inconsistent;
- quotation comparison is slow and difficult to audit;
- users cannot reliably see current ownership or status;
- purchasing decisions can lose their supporting evidence;
- duplicate records and unauthorized purchases are harder to prevent;
- reporting requires manual spreadsheet consolidation.

ProcureX addresses these problems with enforced workflow states, role- and scope-aware authorization, versioned commercial records, append-only audit history, and tenant-safe reporting.

## Objectives and success criteria

The product is intended to:

- digitize purchase requests, approvals, sourcing, and ordering;
- make workflow status and responsibility visible;
- create a complete, auditable history of material decisions;
- standardize vendor onboarding and compliance tracking;
- enable fair line-level quotation comparison;
- improve data quality and reduce duplicate vendors;
- provide dependable operational and management reporting;
- create clear extension points for later ERP, identity, finance, and analytics integrations.

Initial acceptance targets from the SRS are:

| Measure | Target |
| --- | ---: |
| Pilot requisitions completed without offline approval records | >= 90% |
| Approval actions with actor, timestamp, and comments | 100% |
| RFQs with comparable line-level vendor responses | >= 95% |
| Material changes represented in audit history | 100% |
| Open severity 1 or 2 defects at go-live | 0 |
| Monthly availability, excluding approved maintenance | >= 99.5% |

## Users and roles

ProcureX consolidates enterprise procurement into **exactly four permanent canonical roles** that balance comprehensive governance with operational simplicity:

| Role | Human-Facing Label | Primary capabilities | Key restriction |
| :--- | :--- | :--- | :--- |
| `ADMINISTRATOR` | Procurement Administrator | Organization configuration, user provisioning, security policies, approval rules, vendor governance, item catalog, RFQ sourcing, evaluation/award, PO issuance, receiving oversight, and audit trail inspection. | Cannot silently bypass audit trails or alter immutable system audit events. |
| `REQUESTER` | Requester | Create, edit, attach items, validate, submit, and track purchase requisitions. | Strictly barred from approving own requisitions (FR-APR-005), configuring approval rules, or managing vendors. |
| `APPROVER` | Approver | Review assigned inbox tasks, evaluate requisition line items, and approve, reject, or return with comments (supporting multi-step threshold routing). | Actions restricted strictly to tasks assigned to them via configured routing conditions; cannot approve own requisitions. |
| `VENDOR_USER` | Vendor User | External supplier portal: self-registration, company profile maintenance, compliance document uploads, responding to invited RFQs, submitting/withdrawing quotations, viewing and acknowledging own purchase orders, and viewing published vendor scorecards. | Strictly isolated from internal requisitions, approval matrix, organization settings, and competitor data. |

For full architectural rationale, migration history (`V10__consolidate_four_roles.sql`), and demo account details, see [ADR-003](docs/decisions/ADR-003-role-based-access-control-and-separation-of-duties.md) and [Role Model Consolidation Architecture](docs/architecture/role-model-consolidation.md).

Separation of duties is a default control. Emergency overrides, if enabled, require elevated permission, a reason, and a permanent audit event.

## Release scope

### MVP Release 1

- organization, department, user, role, and reference-data administration;
- secure authentication, authorization, password reset, session revocation, and account lifecycle;
- vendor invitation, registration, onboarding, compliance review, activation, and suspension;
- purchase requisitions with line items, attachments, totals, submission, and version history;
- configurable sequential approval workflows and decision history;
- RFQ creation, vendor invitation, amendments, deadlines, and clarification messages;
- vendor quotation drafting, calculation, controlled submission, withdrawal, and versioning;
- technical and commercial comparison, scoring, award recommendation, and approval;
- purchase order creation, approval, issue, revision, cancellation, and printable output;
- goods and service receipt recording, partial receipt, rejection, and completion;
- vendor scorecards and performance reviews;
- in-app and email notifications with retry and delivery tracking;
- role-safe dashboards, reports, CSV exports, and append-only audit history;
- containerized deployment, schema migrations, backups, monitoring, security tests, and critical end-to-end tests.

### Explicitly out of scope

- payment processing, general ledger, accounts payable, and tax filing;
- advanced warehouse or inventory optimization;
- automated contract authoring and legal approval;
- native Android or iOS applications;
- autonomous vendor selection without human authorization;
- a production-specific ERP integration;
- cross-border customs and regulatory processing.

## Core business workflow

```mermaid
flowchart LR
    A[Requester creates requisition] --> B{Approval workflow}
    B -->|Return| A
    B -->|Reject| X[Closed - rejected]
    B -->|Approve| C[Procurement creates RFQ]
    C --> D[Eligible vendors invited]
    D --> E[Vendors submit quotations]
    E --> F[Technical and commercial evaluation]
    F --> G{Award approval}
    G -->|No award| Y[RFQ closed - no award]
    G -->|Approved| H[Purchase order created]
    H --> I{PO approval}
    I -->|Approved| J[PO issued to vendor]
    J --> K[Goods or service receipt]
    K --> L[Completion and vendor review]
```

Every approval applies to a specific immutable version. Material changes invalidate affected approvals and start a new approval cycle. Server time governs RFQ deadlines, and formally submitted quotations cannot be edited in place.

## System architecture

### High-level architecture

```mermaid
flowchart TB
    subgraph Clients[Client layer]
        IU[Internal users]
        VU[Vendor users]
        WEB[React + TypeScript web client]
        IU --> WEB
        VU --> WEB
    end

    subgraph Edge[Application edge]
        TLS[HTTPS / reverse proxy]
        API[Versioned REST API\nSpring Boot]
        WEB --> TLS --> API
    end

    subgraph App[ProcureX modular monolith]
        IAM[Identity and access]
        ORG[Organization]
        VEN[Vendor]
        REQ[Requisition]
        APR[Approval]
        SRC[Sourcing and quotation]
        PO[Purchase order]
        REC[Receipt]
        RPT[Reporting]
        AUD[Audit]
        NOT[Notification]

        API --> IAM
        API --> ORG
        API --> VEN
        API --> REQ
        API --> APR
        API --> SRC
        API --> PO
        API --> REC
        API --> RPT
    end

    subgraph Data[Data and external services]
        PG[(PostgreSQL)]
        OBJ[(Protected object storage)]
        MAIL[Email provider]
    end

    IAM --> PG
    ORG --> PG
    VEN --> PG
    REQ --> PG
    APR --> PG
    SRC --> PG
    PO --> PG
    REC --> PG
    RPT --> PG
    AUD --> PG
    VEN --> OBJ
    REQ --> OBJ
    SRC --> OBJ
    PO --> OBJ
    NOT --> MAIL
```

### Architectural principles

1. **Modular monolith first.** Domain boundaries are explicit, but Release 1 remains one deployable backend to protect transaction consistency and operational simplicity.
2. **Backend authorization is authoritative.** Hidden buttons and routes improve UX but never replace server-side resource, tenant, scope, and action checks.
3. **Tenant ownership is explicit.** Every procurement transaction belongs to exactly one organization, and all data access is organization-aware.
4. **State transitions are controlled.** Submitted, approved, awarded, and issued records are versioned instead of silently overwritten.
5. **Side effects do not own the transaction.** A committed procurement action must not be rolled back because email or analytics processing fails.
6. **Audit evidence is part of the write.** Audit events proving a committed change are written within the same transaction.
7. **Integrations use adapters.** Email, object storage, identity, ERP, finance, and other external systems remain behind explicit interfaces.
8. **Extract services only when justified.** A module may become a separate service later when independent scaling, deployment, ownership, or reliability requirements outweigh distributed-system costs.

## Domain modules

| Module | Responsibility |
| --- | --- |
| Identity and access | Authentication, authorization, sessions, password policy, account lifecycle |
| Organization | Tenant profile, departments, locations, currencies, roles, and configuration |
| Vendor | Supplier master data, contacts, categories, documents, status, and performance |
| Requisition | Purchase need capture, line items, attachments, totals, and lifecycle |
| Approval | Rule evaluation, steps, assignment, delegation, decisions, escalation data, and history |
| Sourcing | RFQs, invitations, clarifications, quotation submission, evaluation, and award |
| Purchase order | Order generation, approval, issue, acknowledgement, revisions, and status |
| Receipt | Goods and service receipts, variances, rejections, and evidence |
| Reporting | Dashboards, operational reports, exports, saved filters, and asynchronous jobs |
| Audit | Append-only security and business-event history |
| Notification | In-app/email message generation, retries, and delivery status |

Cross-module access should occur through approved application services or published domain events. Modules must not update another module's tables directly.

## Technology stack

| Layer | Baseline | Purpose |
| --- | --- | --- |
| Web client | React 18 + TypeScript 5 + Vite 8 | Accessible, component-based user interface with compile-time type safety |
| UI system | Bootstrap | Responsive layout and consistent standard controls |
| Backend | Java LTS + Spring Boot | REST endpoints, validation, security, transactions, and modular business logic |
| Security | Spring Security | Authentication, sessions/tokens, authorization, and security headers |
| Persistence | Spring Data JPA + Hibernate | Transactional relational persistence |
| Database | PostgreSQL | Integrity, fixed-precision finance data, reporting, JSONB, and indexing |
| Migrations | Flyway | Version-controlled schema evolution |
| API contract | OpenAPI | Machine-readable API documentation and client/test generation |
| Files | Protected object storage | Private attachments with metadata, checksums, and short-lived access |
| Delivery | Docker containers | Reproducible development, test, staging, and production packaging |
| CI | GitHub Actions | Quality gates, security checks, and reproducible container image builds |
| Observability | Structured logs, metrics, traces, health endpoints | Incident diagnosis, capacity management, and alerting |

The supported local and CI baseline is Java 21 LTS, Node.js 24 LTS, PostgreSQL 16, Flyway migrations, and the repository-pinned Maven/npm dependency graphs.

## Data architecture

Core records use UUID primary keys; human-readable organization-scoped reference numbers remain separate. Money and quantities use fixed-precision database types, never binary floating point. Business timestamps are stored as `TIMESTAMPTZ` in UTC and displayed in the user's configured time zone.

```mermaid
erDiagram
    ORGANIZATION ||--o{ USER_MEMBERSHIP : has
    ORGANIZATION ||--o{ VENDOR : owns
    ORGANIZATION ||--o{ REQUISITION : owns
    USER ||--o{ USER_MEMBERSHIP : receives
    ROLE ||--o{ USER_MEMBERSHIP : grants
    VENDOR ||--o{ VENDOR_DOCUMENT : provides
    REQUISITION ||--|{ REQUISITION_LINE : contains
    REQUISITION ||--o{ APPROVAL_INSTANCE : requires
    REQUISITION ||--o{ RFQ : sources
    RFQ ||--|{ RFQ_LINE : contains
    RFQ ||--o{ QUOTATION : receives
    VENDOR ||--o{ QUOTATION : submits
    QUOTATION ||--|{ QUOTATION_LINE : contains
    RFQ ||--o| AWARD : resolves_to
    AWARD }o--|| QUOTATION : selects_version
    AWARD ||--o| PURCHASE_ORDER : creates
    PURCHASE_ORDER ||--|{ PURCHASE_ORDER_LINE : contains
    PURCHASE_ORDER ||--o{ RECEIPT : fulfilled_by
    VENDOR ||--o{ PERFORMANCE_REVIEW : evaluated_by
    ORGANIZATION ||--o{ AUDIT_EVENT : records
```

Database protections include foreign keys, unique constraints, practical check constraints, optimistic locking, lifecycle status instead of destructive deletion, and indexes driven by measured query plans. Flexible non-critical attributes may use JSONB; core searchable relationships stay normalized.

## API design

The web application consumes JSON REST endpoints under a stable versioned base path such as `/api/v1`.

API conventions:

- standard HTTP methods and status codes;
- bounded pagination, sorting, and authorization-aware filters;
- edge validation before domain logic executes;
- stable error codes, safe messages, field details, timestamps, and correlation IDs;
- idempotency for retry-sensitive operations with material side effects;
- unknown-field rejection where silent acceptance could hide client defects;
- OpenAPI schemas, authentication rules, errors, and examples;
- rate limits on authentication, invitation, export, and file endpoints;
- controlled multipart or pre-signed transfer flows for attachments.

Example error envelope:

```json
{
  "code": "REQUISITION_VALIDATION_FAILED",
  "message": "The requisition contains invalid fields.",
  "fieldErrors": [
    { "field": "requiredByDate", "code": "LEAD_TIME_TOO_SHORT" }
  ],
  "timestamp": "2026-10-13T00:00:00Z",
  "correlationId": "b7b56a9a-2633-4fd6-a2fb-4c7e3e841cbe"
}
```

## Security and privacy

Security is designed around least privilege, deny-by-default authorization, separation of duties, secure defaults, and complete accountability.

### Mandatory controls

- authenticate and authorize every protected request for action, resource, organization, and scope;
- prevent cross-user and cross-tenant direct-object access;
- isolate vendor users from internal evaluation and competitor data;
- use adaptive one-way password hashing and non-enumerating authentication responses;
- keep session or access tokens unpredictable, time-limited, securely transmitted, and revocable;
- validate untrusted input on the server and use parameterized persistence operations;
- protect state-changing browser requests against CSRF according to the chosen auth design;
- apply restrictive CORS, CSP, frame, transport, and content-type policies;
- never expose stack traces, SQL, internal paths, configuration, or secrets in API errors;
- scan dependencies and container images before release;
- validate upload media type, signature, size, and access context; quarantine for malware scanning;
- encrypt production traffic and supported storage; keep secrets outside source control;
- mask sensitive financial or personal fields in logs and interfaces;
- prohibit production data in lower environments unless approved masking is applied;
- make audit history append-only to standard users and administrators.

Security release evidence includes role-authorization tests, tenant-isolation tests, dependency and image scans, configuration review, file-upload tests, and manual testing of critical workflows.

## Reliability, performance, and accessibility

### Initial service targets

| Quality attribute | Target |
| --- | --- |
| Standard server-side reads | 95th percentile <= 2 seconds |
| Standard server-side writes | 95th percentile <= 3 seconds |
| Essential dashboard data | <= 3 seconds under reference load |
| Common indexed search, first page | <= 2 seconds |
| Concurrent interactive users | >= 100 |
| Vendor records | >= 10,000 |
| Requisitions | >= 100,000 |
| RFQs | >= 50,000 |
| Quotations | >= 250,000 |
| Availability | >= 99.5% monthly, excluding approved maintenance |
| Initial recovery point objective | <= 24 hours |
| Initial recovery time objective | <= 8 hours |

The approved load model, production data volume, network assumptions, and concurrency mix must be documented before performance acceptance.

The web client targets **WCAG 2.2 Level AA**, including keyboard operation, visible focus, programmatic labels and errors, non-color status cues, meaningful landmarks, and accessible responsive tables. Release browsers are the latest two stable major versions of Chrome, Edge, and Firefox; Safari is validated when required by the target population.

## Testing strategy

```mermaid
flowchart TB
    U[Unit tests\nDomain rules and calculations]
    C[Component tests\nModule behavior]
    I[Integration tests\nPostgreSQL, migrations, adapters]
    A[API contract tests\nValidation, auth, pagination, idempotency]
    E[End-to-end tests\nCritical user journeys]
    S[Security tests\nRoles, tenants, sessions, uploads]
    P[Performance tests\nLatency and capacity]
    X[Accessibility tests\nAutomation + manual assistive-tech checks]
    R[Recovery tests\nBackup and restore]

    U --> C --> I --> A --> E
    S --> E
    P --> E
    X --> E
    R --> E
```

Minimum CI quality gates are formatting, static analysis, unit tests, integration tests, API contract checks, dependency scanning, secret scanning, and container-image scanning. Staging additionally runs critical end-to-end, accessibility, performance-smoke, migration, and recovery checks.

Release exit requires all in-scope `Must` requirements to be implemented and tested, no open severity 1 or 2 defects, passing critical journeys in staging, demonstrated backup restoration, prepared operational documentation and alerts, and product-owner acceptance.

## Deployment and operations

ProcureX will maintain separate development, test, staging, and production environments. Staging should be production-like enough to validate migrations, configuration, integration adapters, and deployment procedures.

```mermaid
flowchart LR
    DEV[Developer branch] --> PR[Pull request]
    PR --> CI[Build, test, scan]
    CI -->|pass| MAIN[Protected main branch]
    MAIN --> IMG[Versioned container images]
    IMG --> STG[Staging deployment]
    STG --> QA[Migration, E2E, security, accessibility]
    QA -->|approved| PROD[Production deployment]
    PROD --> MON[Logs, metrics, traces, alerts]
```

Operational requirements:

- protected, environment-specific configuration with fail-safe production startup;
- immutable versioned migrations after production use;
- expand-migrate-contract for destructive or compatibility-sensitive schema changes;
- repeatable, versioned application deployment with documented rollback conditions;
- automated encrypted backups with monitored completion;
- quarterly isolated restore tests at minimum;
- coordinated database and object-storage recovery;
- health indicators that expose readiness without secrets;
- structured logs with correlation identifiers and no confidential content;
- owned alerts with response procedures;
- durable background-job records for progress, retry count, failure, and final outcome.

## Planned repository structure

```text
procurex/
├── apps/
│   ├── web/                    # React + TypeScript application
│   └── api/                    # Spring Boot modular monolith
│       └── src/main/java/.../
│           ├── identity/
│           ├── organization/
│           ├── vendor/
│           ├── requisition/
│           ├── approval/
│           ├── sourcing/
│           ├── purchaseorder/
│           ├── receipt/
│           ├── reporting/
│           ├── audit/
│           └── notification/
├── docs/
│   ├── SRS-WT.pdf
│   ├── architecture/
│   ├── decisions/              # Architecture Decision Records
│   └── runbooks/
├── infra/
│   ├── compose/
│   └── deployment/
├── .github/workflows/
├── compose.yaml
├── CONTRIBUTING.md
└── README.md
```

This structure is a target, not a statement that every path already exists.

## Local development

The supported local presentation stack is PostgreSQL + Mailpit + the Spring Boot API + the React/Vite client:

```bash
# Clone the repository
git clone https://github.com/abhijeetnardele24-hash/procurex.git
cd procurex

# Start PostgreSQL and local supporting services
docker compose up -d

# Run the Spring Boot API
cd apps/api
./mvnw spring-boot:run

# In a second terminal, run the React client
cd apps/web
npm ci
npm run dev
```

On Windows PowerShell, run `mvn spring-boot:run "-Dspring-boot.run.profiles=dev"` from `apps/api` when Maven is installed globally, or use `.\mvnw.cmd`. The UI is available at `http://localhost:5173`, the API health check at `http://localhost:8080/actuator/health`, Mailpit at `http://localhost:8025`, and the administrator's tenant-safe database viewer at `http://localhost:5173/admin/data`.

Copy `.env.example` only when local overrides are required and keep real secrets out of Git. Complete setup, demo personas, native PostgreSQL instructions, and database-inspection guidance are in [the local development runbook](docs/runbooks/local-development.md).

## Delivery roadmap

### Phase 0 - decisions and foundations

- resolve tenancy, role matrix, approval thresholds, currency/tax, file, email, hosting, and retention decisions;
- create Architecture Decision Records and a requirements traceability mechanism;
- establish repository protections, coding standards, CI, dependency management, and security scanning;
- create the local container environment, API skeleton, web skeleton, migrations, and observability baseline.

### Phase 1 - identity, organization, and vendors

- authentication, account lifecycle, roles, permissions, and tenant-aware access;
- organization, department, location, currency, and reference data;
- vendor invitation, registration, master data, documents, status, and duplicate detection.

### Phase 2 - requisitions and approvals

- requisition headers, lines, calculations, attachments, search, and numbering;
- sequential approval rules, assignments, decision versioning, delegation, notifications, and audit evidence.

### Phase 3 - sourcing and quotations

- RFQ creation, vendor eligibility, publication, amendments, and deadlines;
- vendor quotation workspace, commercial calculations, submission locking, withdrawal, and confidentiality tests.

### Phase 4 - evaluation, awards, and orders

- line-level comparison, compliance, weighted scoring, and award justification;
- award approval, purchase order generation, document output, issue, revision, cancellation, and vendor acknowledgement.

### Phase 5 - receipt, performance, and reporting

- partial/final receipts, tolerances, rejection evidence, and order completion;
- vendor performance scorecards and trends;
- dashboards, standard reports, safe exports, and asynchronous large-export jobs.

### Phase 6 - production readiness

- security, accessibility, performance, and recovery verification;
- production-like migration rehearsal, monitoring, alerts, support runbooks, and user acceptance;
- close all release criteria and obtain product-owner approval.

## Open decisions

The following decisions block detailed design or implementation and must be recorded before the corresponding work begins:

| ID | Decision | Required before |
| --- | --- | --- |
| OD-001 | Single-organization deployment or multi-tenant service | Database schema baseline |
| OD-002 | Approved role and permission matrix | Authorization implementation |
| OD-003 | Approval thresholds, hierarchy, delegation, and escalation | Workflow implementation |
| OD-004 | Supported currencies, tax treatment, and exchange-rate source | Commercial calculation implementation |
| OD-005 | Mandatory vendor fields and documents by category | Vendor onboarding implementation |
| OD-006 | Whether vendor bank details are excluded from Release 1 | Data model approval |
| OD-007 | File types, limits, retention, and malware-scanning provider | Attachment implementation |
| OD-008 | Email provider and sending domain | Notification integration |
| OD-009 | Final RPO, RTO, availability, and volume targets | Production readiness review |
| OD-010 | Hosting provider and deployment topology | Infrastructure implementation |
| OD-011 | Legal retention and privacy procedures | Production launch |
| OD-012 | Whether AI-assisted features belong in a later release | Roadmap approval |

## Contributing

Until a dedicated contribution guide is added:

1. create a short-lived branch from `main`;
2. reference the relevant requirement or decision ID in the change;
3. keep module boundaries explicit and avoid cross-module table writes;
4. add tests for business rules, authorization, tenant isolation, and failure behavior;
5. update OpenAPI, migrations, operational notes, and traceability when affected;
6. never commit secrets, credentials, personal data, production exports, or sensitive documents;
7. open a pull request and wait for required checks and review.

Use [Conventional Commits](https://www.conventionalcommits.org/) for readable history, for example:

```text
feat(requisition): validate minimum lead time
fix(authorization): block cross-tenant quotation access
docs(adr): record session management decision
```

## Documentation

The complete requirements baseline is available at [`docs/SRS-WT.pdf`](docs/SRS-WT.pdf). Requirement identifiers in code, tests, issues, and pull requests should remain traceable to that document.

The repository does not currently declare an open-source license. All rights remain with the project owners until a license is explicitly approved and added.

---

**ProcureX** - controlled procurement, defensible decisions, and a complete audit trail.
