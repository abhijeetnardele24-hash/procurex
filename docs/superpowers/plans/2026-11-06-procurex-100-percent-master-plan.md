# ProcureX 100% SRS Master Execution Plan

> **Historical Planning Snapshot (Nov 6, 2026)**: Preserved as the original 4-role implementation slice plan. Live verification status and remaining security/infrastructure work are tracked in [docs/release-evidence/1.0/completion-ledger.md](../../release-evidence/1.0/completion-ledger.md).

**Goal**: Deliver 100% of the 134 SRS-defined functional requirements on branch `codex/procurex-100-percent` using the permanent 4-role architecture, verified vertical slices, and end-to-end evidence.

---

## Slice 1: Four-Role Consolidation & Migration (FR-AUTH, FR-ORG, Role Arch)
- **Scope**:
  - Remove `PROCUREMENT_MANAGER` from `com.procurex.identity.domain.Role` and frontend types.
  - Create Flyway migration `V10__consolidate_four_roles.sql` to migrate `PROCUREMENT_MANAGER` users to `ADMINISTRATOR` and revoke active sessions.
  - Update `DemoDataSeeder.java` to seed exactly four demo personas: Administrator (`admin@procurex.io`), Requester (`requester@procurex.io`), Approver (`approver@procurex.io`), Vendor (`vendor@apexsupplies.com`).
  - Update all controllers (`CatalogController`, `VendorController`, `RequisitionController`) and frontend components/views to 4 canonical roles.
  - Update tests: `ConsolidatedRoleSecurityIntegrationTest.java`, `NavRail.test.tsx`, `roles.test.ts`.
- **Target Commit**: `refactor(auth): consolidate ProcureX into four permanent roles`

---

## Slice 2: Sourcing and RFQ Lifecycle (FR-RFQ-001 through FR-RFQ-010)
- **Scope**:
  - Flyway migration `V11__init_sourcing_and_rfq.sql`.
  - Entities: `Rfq`, `RfqLine`, `RfqVendorInvitation`, `RfqClarification`.
  - Backend: `RfqService`, `RfqController`, DTOs, validations (deadline after issue, only eligible approved vendors, category checks, draft to scheduled/open/closed/evaluating/awarded/cancelled/no-award states).
  - Clarification messages and deadline extensions with audit trail.
  - Frontend: `RfqListView`, `RfqDetailView`, `RfqCreateModal`, `RfqClarificationModal`.
  - Tests: `RfqLifecycleIntegrationTest.java`, unit tests, Playwright RFQ journey.
- **Target Commit**: `feat(sourcing): implement RFQ lifecycle`

---

## Slice 3: Vendor Quotation Lifecycle (FR-QUO-001 through FR-QUO-010)
- **Scope**:
  - Flyway migration `V12__init_quotations.sql`.
  - Entities: `Quotation`, `QuotationLine`, `QuotationAttachment`.
  - Backend: `QuotationService`, `QuotationController`, DTOs, line items, taxes, freight, discounts, fixed-precision calculations, draft saving, submission lock, sealed quotation visibility boundary, quotation withdrawal.
  - Vendor isolation enforcement (`FR-QUO-006` - vendor cannot see competitors).
  - Frontend: `VendorQuotationDeskView`, `QuotationEditorView`, `QuotationWithdrawModal`.
  - Tests: `QuotationLifecycleIntegrationTest.java`, Playwright quotation draft and submission.
- **Target Commit**: `feat(quotation): implement secure vendor quotation workflow`

---

## Slice 4: Controlled Evaluation, Scoring & Award (FR-EVL-001 through FR-EVL-010)
- **Scope**:
  - Flyway migration `V13__init_evaluations_and_awards.sql`.
  - Entities: `QuotationEvaluation`, `EvaluationScore`, `SourcingAward`.
  - Backend: `EvaluationService`, `AwardService`, `EvaluationController`, `AwardController`. Side-by-side normalized quotation comparison matrix, weighted scoring formula, non-lowest price justification, award recommendation, authorization, and No-Award outcome.
  - Evaluator comments, internal score isolation from vendors (`FR-EVL-010`).
  - Frontend: `RfqEvaluationMatrixView`, `AwardRecommendationModal`, `NoAwardModal`.
  - Tests: `EvaluationAndAwardIntegrationTest.java`, Playwright evaluation and award flow.
- **Target Commit**: `feat(evaluation): add controlled bid evaluation and award lifecycle`

---

## Slice 5: Purchase Order Lifecycle & PDF Generation (FR-PO-001 through FR-PO-011)
- **Scope**:
  - Flyway migration `V14__init_purchase_orders.sql`.
  - Entities: `PurchaseOrder`, `PurchaseOrderLine`, `PurchaseOrderRevision`.
  - Backend: `PurchaseOrderService`, `PurchaseOrderController`, atomic PO sequence generator (`PO-YYYY-XXXXX`), state machine (`DRAFT`, `PENDING_APPROVAL`, `APPROVED`, `ISSUED`, `ACKNOWLEDGED`, `PARTIALLY_RECEIVED`, `COMPLETED`, `CANCELLED`, `CLOSED`), vendor acknowledgement, revision retention, cancellation authorization, printable PO document endpoint.
  - Frontend: `PurchaseOrderListView`, `PurchaseOrderDetailView`, `PoAcknowledgeModal`, `PoPrintView`.
  - Tests: `PurchaseOrderLifecycleIntegrationTest.java`, Playwright PO issue & acknowledgement.
- **Target Commit**: `feat(order): implement purchase order lifecycle`

---

## Slice 6: Receipts, Delivery & Discrepancies (FR-REC-001 through FR-REC-006)
- **Scope**:
  - Flyway migration `V15__init_receipts_and_performance.sql` (Part A: Receipts).
  - Entities: `Receipt`, `ReceiptLine`.
  - Backend: `ReceiptService`, `ReceiptController`, goods/service receipt recording, accepted/rejected/damaged quantities, cumulative tolerance check (`FR-REC-003`), partial receipt transitions, PO completion logic, short-closing.
  - Frontend: `ReceiptEntryModal`, `ReceiptsHistoryTab` on PO detail.
  - Tests: `ReceiptLifecycleIntegrationTest.java`, Playwright receipt & discrepancy flow.
- **Target Commit**: `feat(receiving): add delivery and discrepancy workflow`

---

## Slice 7: Vendor Performance Reviews & Scorecards (FR-PERF-001 through FR-PERF-006)
- **Scope**:
  - Flyway migration `V15` (Part B: Performance).
  - Entities: `VendorPerformanceReview`, `ReviewCriteriaScore`.
  - Backend: `VendorPerformanceService`, `VendorPerformanceController`, configurable criteria (Quality, Delivery, Responsiveness, Commercial, Compliance), weighted score calculation, published scorecard immutability, trend analysis, role-scoped vendor visibility (`FR-PERF-006`).
  - Frontend: `VendorScorecardView`, `PerformanceReviewModal`, `VendorPortalScorecardTab`.
  - Tests: `VendorPerformanceIntegrationTest.java`, Playwright performance scorecard flow.
- **Target Commit**: `feat(performance): add vendor performance reviews and scorecards`

---

## Slice 8: Notifications, Outbox & Background Processing (FR-NOT-001 through FR-NOT-006)
- **Scope**:
  - Flyway migration `V16__init_notifications_and_reporting.sql` (Part A: Notifications).
  - Entities: `Notification`, `NotificationOutbox`.
  - Backend: `NotificationService`, `NotificationController`, in-app notifications, mark read/unread, transactional outbox pattern for email dispatches, retry loop with exponential backoff, dead-letter state, safe non-confidential email references (`FR-NOT-003`).
  - Frontend: `NotificationBellDropdown`, `NotificationsInboxView`.
  - Tests: `NotificationOutboxIntegrationTest.java`.
- **Target Commit**: `feat(notification): implement in-app notifications and transactional outbox`

---

## Slice 9: Search, Reporting, Dashboards & Safe Exports (FR-RPT-001 through FR-RPT-007)
- **Scope**:
  - Flyway migration `V16` (Part B: Reporting).
  - Backend: `ReportingService`, `ReportingController`, role-specific dashboard metrics, filtered procurement reporting, formula injection sanitization on CSV exports (`FR-RPT-004`), export audit logging (`FR-RPT-005`), async large export handler.
  - Frontend: `AnalyticsDashboardView`, `ReportExportModal`.
  - Tests: `ReportingSecurityIntegrationTest.java`, Playwright reporting & CSV export flow.
- **Target Commit**: `feat(reporting): add role-scoped procurement analytics and safe CSV exports`

---

## Slice 10: Document Security Hardening & Malware Scanner Simulation (FR-DOC-004)
- **Scope**:
  - Backend: `MalwareScanService`, quarantine status, document upload scan lifecycle.
  - Verification: `DocumentSecurityIntegrationTest.java` test for `FR-DOC-004`.
- **Target Commit**: `feat(document): implement malware scanning quarantine boundary`

---

## Slice 11: End-to-End Acceptance Tests, Accessibility & CI/CD Pipeline
- **Scope**:
  - 30 Playwright acceptance journeys covering all SRS workflows.
  - Axe accessibility verification on all screens (zero critical/serious violations).
  - Traceability validation script verifying all 134 requirements in `docs/traceability/full-product.csv`.
  - CI pipeline update with all 23 verification gates.
- **Target Commit**: `test(e2e): verify complete procurement lifecycle and accessibility`
