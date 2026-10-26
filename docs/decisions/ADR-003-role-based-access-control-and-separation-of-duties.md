# ADR-003: Role-Based Access Control and Separation of Duties

## Status
Accepted (Amended to 5-Role Canonical Model)

## Context
Enterprise procurement requires separation of duties (SoD) to prevent fraud, unauthorized purchases, and self-enrichment (SRS Section 3.2, FR-ORG-002, FR-ORG-003, FR-APR-004, FR-APR-005). To prevent persona fragmentation and configuration friction while fully upholding SoD, the role architecture consolidates eight SRS personas into five canonical, permanent roles across both the 50% milestone and 100% target production system.

## Decision
1. **Consolidated Roles Matrix**:
   - `ADMINISTRATOR`: Organization profile, user invitations, role assignments, department/location structures, approval matrix configuration, security policies, and system-wide audit trail access. (Merges SRS `SYSTEM_ADMIN`, `ORG_ADMIN`, `ADMINISTRATOR`, and `AUDITOR` access).
   - `REQUESTER`: Create, edit, validate, submit, and track purchase requisitions. Strictly barred from approving own requisitions (`FR-APR-005`) or managing vendors.
   - `APPROVER`: Review assigned requisitions in approval inbox. Approve, reject, or return with mandatory audit comments. Multi-step routing is achieved through user and rule configuration (thresholds, department scope, sequence order) rather than disparate role enums. (Merges SRS `APPROVER`, `DEPARTMENT_HEAD`, `FINANCE_REVIEWER`, and `FINANCE_MANAGER`).
   - `PROCUREMENT_MANAGER`: Procurement oversight, vendor directory management, vendor compliance reviews, catalog items, and pricing structures. (Merges SRS `PROCUREMENT_MANAGER`, `PROCUREMENT_OFFICER`, and `BUYER`).
   - `VENDOR_USER`: External supplier portal access. View own profile, submit registration, upload compliance documents. Strictly isolated from internal organization records.
2. **Deny-by-Default Authorization**:
   - Server-side Spring Security `@PreAuthorize` rules evaluate role, organization ownership, and record state.
   - Frontend navigation and button visibility are purely ergonomic; the backend rejects any unauthorized request with HTTP `403 Forbidden`.
3. **Self-Approval Prevention (`FR-APR-005`)**:
   - The approval service explicitly verifies that `requisition.requester_id != current_user_id`. Any attempt to approve one's own requisition is rejected and logged as a security alert in `audit_events`.
4. **Delegation (`FR-ORG-004`, `FR-ORG-005`)**:
   - Users may delegate authority to an authorized peer for a bounded date range with an explicit reason.
   - Delegated actions capture both the acting delegate and the original delegating authority in the immutable decision history.

## Consequences
- **Positive**: Clean 5-persona mental model, eliminates redundant demo accounts, simplifies navigation and permission assignment, fully preserves multi-tier threshold routing.
- **Reference**: Detailed consolidation analysis and migration mapping documented in [docs/architecture/role-model-consolidation.md](../architecture/role-model-consolidation.md).
