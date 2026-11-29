# ProcureX Role Model Consolidation & Demo Persona Architecture

## 1. Executive Summary

To streamline deployment, reduce cognitive overhead, and provide an intuitive operational workflow without sacrificing governance or Separation of Duties (SoD), ProcureX consolidates legacy SRS personas into **exactly four permanent canonical roles**: `ADMINISTRATOR`, `REQUESTER`, `APPROVER`, and `VENDOR_USER`.

As recorded in [ADR-003](../decisions/ADR-003-role-based-access-control-and-separation-of-duties.md) and migrated via `V10__consolidate_four_roles.sql`, historical `PROCUREMENT_MANAGER`, `DEPARTMENT_HEAD`, `FINANCE_REVIEWER`, and `AUDITOR` authorities were retired as active enum roles and consolidated into this permanent 4-role model.

---

## 2. Four Canonical Roles & Responsibilities

| Canonical Role | User-Facing Label | Primary Responsibilities | Historical Consolidation Mapping | Key Constraints & SoD |
| :--- | :--- | :--- | :--- | :--- |
| **`ADMINISTRATOR`** | Procurement Administrator | Organization configuration, departments, locations, user provisioning, role assignments, approval matrix configuration, security policies, vendor directory governance, item catalog administration, RFQ sourcing, bid evaluation/award, PO issuance/receiving oversight, and enterprise audit trail inspection. | Consolidates historical admin, procurement officer/buyer/manager, and compliance auditor responsibilities (`V10`). | Cannot silently bypass audit trails or alter immutable system audit events. |
| **`REQUESTER`** | Requester | Create requisitions, edit drafts, attach line items and files, run validation, submit for approval, correct returned requisitions, cancel pending requests when permitted, track timeline. | Preserves `REQUESTER`. | Cannot approve own requisitions (`FR-APR-005`), cannot onboard vendors, cannot configure approval routing rules. |
| **`APPROVER`** | Approver | Review assigned approval inbox tasks, evaluate requisition line items and attachments, record approval/rejection/return decisions with mandatory comments, inspect decision history. | Consolidates multi-tier department and finance approver functions into sequential rule-routed `APPROVER` assignments. | Cannot approve requisitions they submitted (`FR-APR-005`). Actions restricted strictly to tasks assigned to them via configured routing conditions. |
| **`VENDOR_USER`** | Vendor User | External supplier portal: self-registration, company profile maintenance, compliance document uploads, participating in invited RFQs, submitting/withdrawing quotations, viewing and acknowledging purchase orders, and viewing published vendor scorecards. | Preserves `VENDOR_USER`. | Strictly isolated from internal requisitions, approval matrix, organization settings, and competitor data. |

---

## 3. Preservation of Multi-Step Approvals with Unified APPROVER Role

Merging multi-department and financial review tiers into `APPROVER` does **not** weaken the sequential approval engine or flatten multi-tier workflows.

### How Multi-Step Routing Works Under the Unified Role:
1. **Configurable Thresholds & Context Rules**:
   - The approval engine evaluates sequential rules defined in `approval_rules` based on:
     - Requisition total amount (e.g. Stage 1: $0 – $5,000; Stage 2: $5,000+)
     - Department code (e.g. Engineering, Operations)
     - Spend category code (e.g. IT, Capital Equipment)
     - Delivery location
     - Step sequence order (`step_order = 1`, `step_order = 2`, etc.)
2. **Step Assignment**:
   - Each approval step targets an eligible user with the `APPROVER` role matching the specific rule parameters.
   - In organizations with multiple approvers, distinct users holding the `APPROVER` role are assigned to successive sequential steps.

---

## 4. Permanent Seeded Demo Accounts (Development & Demo Only)

Only four seeded demo accounts exist in `dev` and `test` environments (`DemoDataSeeder.java`).

| Persona Label | Email | Password | Role | Primary Workspace View |
| :--- | :--- | :--- | :--- | :--- |
| **Procurement Administrator** | `admin@procurex.io` | `Demo@ProcureX2026!` | `ADMINISTRATOR` | Organization Governance, Sourcing, POs & Audit Trail |
| **Requester** | `requester@procurex.io` | `Demo@ProcureX2026!` | `REQUESTER` | Purchase Requisitions Desk |
| **Approver** | `approver@procurex.io` | `Demo@ProcureX2026!` | `APPROVER` | Approval Task Inbox |
| **Vendor User** | `vendor@apexsupplies.com` | `Demo@ProcureX2026!` | `VENDOR_USER` | Vendor Supplier Portal |

> [!WARNING]
> **DEVELOPMENT & EVALUATION CREDENTIALS ONLY**:
> The demo accounts and default passwords are seeded **strictly** in local development (`dev`) and automated integration testing (`test`) profiles via `DemoDataSeeder`. Production deployments (`prod` profile) automatically disable demo data seeding and mandate single-tenant initial bootstrap credentials.

---

## 5. End-to-End Four-Persona Showcase Sequence

1. **Requester (`requester@procurex.io`)**: Create a purchase requisition from catalog or manual items, validate, and submit for approval (`SUBMITTED`).
2. **Approver (`approver@procurex.io`)**: Open Approval Inbox, inspect line items and totals, and approve or return with an audit comment.
3. **Procurement Administrator (`admin@procurex.io`)**: Approve vendor compliance, create/publish an RFQ inviting approved vendors, evaluate submitted bids on the comparison matrix, authorize award/PO, and inspect the append-only Audit Trail.
4. **Vendor User (`vendor@apexsupplies.com`)**: Sign in to Vendor Portal, respond to invited RFQs via quotation editor, acknowledge issued POs, and inspect published scorecards while strictly isolated from internal procurement routes.
