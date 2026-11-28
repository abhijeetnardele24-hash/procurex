# ADR-004: Sequential Approval Workflow Engine

## Status
Accepted

## Context
Requisitions must be approved in a controlled, auditable, and predictable sequence based on monetary value, department, and category before any commercial purchase order can be created (SRS Section 6.6, FR-APR-001 through FR-APR-010).

## Decision
1. **Rule Evaluation & Workflow Snapshotting**:
   - When a requisition is submitted (`POST /api/v1/requisitions/{id}/submit`), the rule engine queries active approval rules for the organization and evaluates criteria:
     - Requisition total amount range (e.g. `< 50,000`, `50,000 - 499,999.99`, `>= 500,000`).
     - Department match (or wildcard).
     - Category match (or wildcard).
   - The engine generates an `approval_instance` containing ordered `approval_steps` (step 1, step 2, step 3) frozen against the specific immutable requisition version.
2. **Sequential Step Progression**:
   - Only the currently active step (`step_order = current_step` and `status = 'PENDING'`) may receive a decision.
   - Future steps cannot be acted upon prematurely.
3. **Decisions & Mandatory Comments**:
   - `APPROVE`: Advances the workflow to the next step. If all steps are complete, the requisition transitions to `APPROVED`. Optional comment.
   - `REJECT`: Immediately terminates the approval workflow. The requisition transitions to `REJECTED` (terminal state, cannot proceed to sourcing). Mandatory comment (`FR-APR-003`).
   - `RETURN`: Returns the requisition to `RETURNED_FOR_CORRECTION` status. Enables the requester to edit and resubmit. Mandatory comment (`FR-APR-003`, `FR-REQ-009`).
4. **Optimistic Concurrency & Idempotency**:
   - Decision endpoints accept an `Idempotency-Key` and enforce `@Version` optimistic locking on the approval instance to prevent concurrent conflicting decisions (`409 Conflict`).
5. **Material Change Invalidation (`FR-APR-008`)**:
   - Editing an approved or submitted requisition creates a new immutable version and invalidates prior approvals, initiating a fresh approval cycle.

## Default Approval Thresholds (INR)
All sequential approval steps are assigned to designated `APPROVER` users via `approval_rules` (see [ADR-003](ADR-003-role-based-access-control-and-separation-of-duties.md)):
- **Below INR 50,000**: Step 1: Designated Department `APPROVER`.
- **INR 50,000 to INR 499,999.99**: Step 1: Department `APPROVER`; Step 2: Senior / Category `APPROVER`.
- **INR 500,000 and above**: Step 1: Department `APPROVER`; Step 2: Finance-Designated `APPROVER`; Step 3: Executive `APPROVER`.

## Consequences
- **Positive**: Strict financial controls, clear decision trail, tamper-proof version snapshotting.
- **Negative**: Parallel approval steps deferred to Phase 2 (schema is prepared with `step_order` and `is_parallel` flag).
