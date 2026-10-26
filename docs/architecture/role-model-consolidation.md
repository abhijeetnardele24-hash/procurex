# ProcureX Role Model Consolidation & Demo Persona Architecture

## 1. Executive Summary

To streamline deployment, reduce cognitive overhead, and provide an intuitive operational workflow without sacrificing governance or Separation of Duties (SoD), the ProcureX persona model has been consolidated from eight specialized personas into **five permanent, canonical roles**.

This simplified 5-role architecture applies to both the current 50% milestone and the complete 100% target production system.

---

## 2. Five Canonical Roles & Responsibilities

| Canonical Role | User-Facing Label | Primary Responsibilities | Consolidation Mapping (SRS Personas Merged) | Key Constraints & SoD |
| :--- | :--- | :--- | :--- | :--- |
| **`ADMINISTRATOR`** | Administrator | Organization configuration, departments, locations, user provisioning, role assignments, approval matrix rules, security policies, and enterprise audit trail oversight. | Merges `SYSTEM_ADMIN`, `ORG_ADMIN`, `ADMINISTRATOR`, and `AUDITOR`. (Audit log feature preserved; separate compliance auditor persona removed). | Cannot silently bypass audit trails or alter immutable system audit events. |
| **`REQUESTER`** | Requester | Create requisitions, edit drafts, attach line items and files, run validation, submit for approval, correct returned requisitions, cancel pending requests when permitted, track timeline. | Preserves existing `REQUESTER` role. | Cannot approve own requisitions (`FR-APR-005`), cannot onboard vendors, cannot configure approval routing rules. |
| **`APPROVER`** | Approver | Review assigned approval inbox tasks, evaluate requisition line items and attachments, record approval/rejection/return decisions with mandatory comments, inspect decision history. | Merges `APPROVER`, `DEPARTMENT_HEAD`, `FINANCE_REVIEWER`, and `FINANCE_MANAGER`. | Cannot approve requisitions they submitted. Actions restricted strictly to tasks assigned to them via configured routing conditions. |
| **`PROCUREMENT_MANAGER`** | Procurement Manager | Strategic and operational procurement oversight: vendor directory governance, vendor compliance review/approval/suspension, item catalog and master pricing management. (In 100% scope: PO issuance and sourcing awards). | Merges `PROCUREMENT_MANAGER`, `PROCUREMENT_OFFICER`, and `BUYER`. | Isolated from tenant organization user administration; cannot approve requisitions unless explicitly assigned as an approver. |
| **`VENDOR_USER`** | Vendor | External supplier portal: self-registration, company profile maintenance, compliance documents upload, viewing active purchase orders/quotation requests. | Preserves existing `VENDOR_USER` role. | Strictly isolated from internal requisitions, approval matrix, organization settings, and competitor data. |

---

## 3. Preservation of Multi-Step Approvals with Unified APPROVER Role

A critical architectural consideration is ensuring that merging `DEPARTMENT_HEAD`, `FINANCE_REVIEWER`, and `FINANCE_MANAGER` into `APPROVER` does **not** weaken the sequential approval engine or flatten multi-tier workflows.

### How Multi-Step Routing Works Under the Unified Role:
1. **Configurable Thresholds & Context Rules**:
   - The approval engine evaluates sequential rules defined in `approval_rules` based on:
     - Requisition total amount (e.g. Stage 1: $0 – $5,000; Stage 2: $5,000+)
     - Department code (e.g. Engineering, Operations)
     - Spend category code (e.g. IT, Capital Equipment)
     - Delivery location
     - Step sequence order (`step_order = 1`, `step_order = 2`, etc.)
2. **Step Assignment**:
   - Each approval step targets an eligible user with the `APPROVER` role matching the specific rule parameters (e.g., department head or designated finance approver).
   - In organizations with multiple approvers, distinct users holding the `APPROVER` role are assigned to successive sequential steps.
   - For example:
     - Step 1 (Department Review): Assigned to Approver User A (Department Head).
     - Step 2 (Financial Sign-off): Assigned to Approver User B (Finance Director).
   - Both users hold the clean, uniform `APPROVER` role, while workflow assignments and routing limits are governed by rule configuration and user profile parameters rather than rigid, noisy role enums.

---

## 4. Permanent Seeded Demo Accounts (Development & Demo Only)

Only five seeded demo accounts exist in the application. Deprecated demo personas (`officer@procurex.io`, `finance@procurex.io`, `auditor@procurex.io`) have been retired and their historical workflow tasks migrated cleanly.

| Persona Label | Email | Password | Role | Primary Workspace View |
| :--- | :--- | :--- | :--- | :--- |
| **Administrator** | `admin@procurex.io` | `Demo@ProcureX2026!` | `ADMINISTRATOR` | Organization Governance & Audit Trail |
| **Requester** | `requester@procurex.io` | `Demo@ProcureX2026!` | `REQUESTER` | Purchase Requisitions Desk |
| **Approver** | `approver@procurex.io` | `Demo@ProcureX2026!` | `APPROVER` | Approval Task Inbox |
| **Procurement Manager** | `manager@procurex.io` | `Demo@ProcureX2026!` | `PROCUREMENT_MANAGER` | Vendor Directory & Catalog Master |
| **Vendor** | `vendor@apexsupplies.com` | `Demo@ProcureX2026!` | `VENDOR_USER` | Vendor Supplier Portal |

> [!WARNING]
> **DEVELOPMENT & EVALUATION CREDENTIALS ONLY**:
> The demo accounts and default passwords are seeded **strictly** in local development (`dev`) and automated integration testing (`test`) profiles via `DemoDataSeeder`. Production deployments (`prod` profile) automatically disable demo data seeding and mandate single-tenant initial bootstrap credentials.

---

## 5. Current 50% Milestone Scope vs. 100% Target Scope

### Completed in 50% Milestone Showcase:
- **Identity & Access**: 5 canonical roles, Argon2id password hashing, session tokens, tenant isolation, role-based navigation guards, and backend `@PreAuthorize` authorization.
- **Requisitions Lifecycle**: Requisition creation, line item management with catalog picker, tax and total computation, budget code validation, pre-submission rules check, draft saving, submission, and status timeline.
- **Approval Engine**: Rule-based sequential approval instance generation, step progression, approval inbox with SLA countdowns, approval, rejection, and return-for-correction with audit reasons.
- **Vendor Governance**: Vendor directory, status state machine (`DRAFT`, `SUBMITTED`, `ACTIVE`, `SUSPENDED`), document attachments, and compliance review.
- **Catalog Master**: Category and unit-of-measure masters, catalog items with pricing and active status.
- **Organization Administration**: Department and location governance, user invitation and role assignment, delegation registry with dual-attribution audit.
- **System Audit Trail**: Searchable, append-only tamper-evident event log recording actors, actions, timestamps, and metadata.

### Deferred to 100% Target Scope:
- Request for Quotation (RFQ) bidding events and vendor quotation comparison matrix.
- Purchase Order generation, issue, and printable PDF transmission.
- Goods and Services Receipt (GRN/SRN) recording and three-way matching.
- Live vendor performance scorecards and automated quarterly reviews.

---

## 6. End-to-End Five-Persona Showcase Sequence

To demonstrate the cohesive operation of ProcureX across the 5 canonical roles:

1. **Step 1: Requester (`requester@procurex.io`)**:
   - Sign in to the Requester desk.
   - Create a new purchase requisition with line items from the catalog.
   - Run pre-submission validation.
   - Submit the requisition for approval; observe status transition to `SUBMITTED`.
2. **Step 2: Approver (`approver@procurex.io`)**:
   - Sign in to the Approver desk.
   - Open the Approval Inbox; observe the pending task generated for the requisition.
   - Review requisition line items, totals, and justification.
   - Record an approval decision with an audit comment; observe step completion and status update.
3. **Step 3: Procurement Manager (`manager@procurex.io`)**:
   - Sign in to the Procurement Manager desk.
   - Review the Vendor Directory and inspect vendor compliance documents.
   - Access Catalog Management to view categories, items, and active pricing.
   - Verify that administrative organization settings are forbidden (HTTP 403 / route blocked).
4. **Step 4: Administrator (`admin@procurex.io`)**:
   - Sign in to the Administrator desk.
   - Access Organization Governance (departments, locations, user directory, and role assignments).
   - Inspect the System Audit Trail to verify immutable recording of all lifecycle events (requisition submission, approval, delegation).
5. **Step 5: Vendor User (`vendor@apexsupplies.com`)**:
   - Sign in to the external Vendor Portal.
   - Verify access to vendor profile and compliance status.
   - Verify that internal administrative, requisition, and approval routes are inaccessible.
