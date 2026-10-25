# ADR-003: Role-Based Access Control and Separation of Duties

## Status
Accepted

## Context
Enterprise procurement requires separation of duties (SoD) to prevent fraud, unauthorized purchases, and self-enrichment (SRS Section 3.2, FR-ORG-002, FR-ORG-003, FR-APR-004, FR-APR-005).

## Decision
1. **Roles Matrix**:
   - `REQUESTER`: Create, edit, submit, and cancel own draft/returned purchase requisitions. Strictly barred from approving own requisitions or selecting vendors.
   - `APPROVER`: Review assigned requisitions within department and financial thresholds. Approve, reject, or return with comments. Strictly prohibited from approving own requisitions (`FR-APR-005`).
   - `PROCUREMENT_OFFICER`: Manage vendor onboarding, review compliance documents, configure categories/units.
   - `PROCUREMENT_MANAGER`: Elevated procurement authority, configure approval rules, approve requisitions exceeding officer thresholds.
   - `VENDOR_USER`: External supplier portal access. View own profile, submit registration, upload compliance documents. Completely isolated from other vendors.
   - `FINANCE_REVIEWER`: Verify budget codes, taxation, and high-value requisitions (>= INR 500,000).
   - `AUDITOR`: Read-only access across all records, versions, and audit logs within scope. No create, update, or delete capabilities.
   - `ADMINISTRATOR`: Manage tenant profile, user invitations, role assignments, numbering sequences, and platform reference data. Cannot silently alter or erase audit events.
2. **Deny-by-Default Authorization**:
   - Server-side Spring Security `@PreAuthorize` rules evaluate role, organization ownership, and record state.
   - Frontend navigation and button visibility are purely ergonomic; the backend rejects any unauthorized request with HTTP `403 Forbidden`.
3. **Self-Approval Prevention (`FR-APR-005`)**:
   - The approval service explicitly verifies that `requisition.requester_id != current_user_id`. Any attempt to approve one's own requisition is rejected and logged as a security alert in `audit_events`.
4. **Delegation (`FR-ORG-004`, `FR-ORG-005`)**:
   - Users may delegate authority to an authorized peer for a bounded date range with an explicit reason.
   - Delegated actions capture both the acting delegate and the original delegating authority in the immutable decision history.

## Consequences
- **Positive**: Compliant with enterprise SOX/financial governance, prevents conflict of interest, full auditability.
- **Negative**: Requires rigorous authorization tests for every role against every API endpoint.
