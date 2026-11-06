# ADR-003: Role-Based Access Control and Separation of Duties

## Status
Accepted (Amended to Permanent Exactly 4-Role Architecture)

## Context
Enterprise procurement requires separation of duties (SoD) to prevent fraud, unauthorized purchases, and self-enrichment (SRS Section 3.2, FR-ORG-002, FR-ORG-003, FR-APR-004, FR-APR-005). Following the 100% architecture mandate, the platform is consolidated into **exactly four permanent roles**:
1. `ADMINISTRATOR` (Display Label: *Procurement Administrator*)
2. `REQUESTER` (Display Label: *Requester*)
3. `APPROVER` (Display Label: *Approver*)
4. `VENDOR_USER` (Display Label: *Vendor User*)

The intermediate role `PROCUREMENT_MANAGER` is permanently eliminated and all its responsibilities are merged into `ADMINISTRATOR`.

## Decision
1. **Four Canonical Roles Matrix**:
   - `ADMINISTRATOR` (*Procurement Administrator*): Organization profile, user invitations, role assignments, department/location structures, approval matrix configuration, security policies, catalog administration, vendor governance, sourcing events (RFQ), quotation evaluation, award recommendations, purchase order issuance, receiving oversight, and system-wide audit trail access.
   - `REQUESTER` (*Requester*): Create, edit, validate, submit, and track purchase requisitions. Strictly barred from approving own requisitions (`FR-APR-005`) or configuring approval rules.
   - `APPROVER` (*Approver*): Review assigned requisitions in approval inbox. Approve, reject, or return with mandatory audit comments. Multi-step routing is achieved through user and rule configuration (thresholds, department scope, sequence order) rather than disparate role enums. Approval decisions remain strictly exclusive to `APPROVER` (`FR-APR-004`).
   - `VENDOR_USER` (*Vendor User*): External supplier portal access. View own profile, submit registration, upload compliance documents, receive authorized RFQs, submit/withdraw quotations, view own purchase orders, and acknowledge deliveries. Strictly isolated from competitor bids and internal procurement governance.
2. **Deny-by-Default Authorization**:
   - Server-side Spring Security `@PreAuthorize` rules evaluate role, organization ownership, and record state.
   - Frontend navigation and button visibility are purely ergonomic; the backend rejects any unauthorized request with HTTP `403 Forbidden`.
3. **Self-Approval Prevention (`FR-APR-005`)**:
   - The approval service explicitly verifies that `requisition.requester_id != current_user_id`. Any attempt to approve one's own requisition is rejected and logged as a security alert in `audit_events`.
4. **Delegation (`FR-ORG-004`, `FR-ORG-005`)**:
   - Users may delegate authority to an authorized peer for a bounded date range with an explicit reason.
   - Delegated actions capture both the acting delegate and the original delegating authority in the immutable decision history.
5. **Flyway Migration & Historical Attribution**:
   - `V10__consolidate_four_roles.sql` migrates all legacy `PROCUREMENT_MANAGER` users to `ADMINISTRATOR` and revokes active sessions to require re-authentication.
   - Historical audit records retain the original actor roles at the time the action took place.

## Consequences
- **Positive**: Clean 4-persona mental model, eliminates redundant roles, simplifies navigation and permission assignment, fully preserves multi-tier threshold routing and separation of duties.
- **Reference**: Detailed consolidation analysis documented in [docs/superpowers/specs/2026-11-06-procurex-100-percent-design.md](../superpowers/specs/2026-11-06-procurex-100-percent-design.md).
