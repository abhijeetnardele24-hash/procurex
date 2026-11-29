# ProcureX Final Remediation and Release Verification Plan

> **Date:** November 6, 2026
> **Historical Planning Snapshot:** Preserved as the initial remediation plan. Current verified execution status and `HYDROGEN_SAFE` vs. `CLAUDE_REQUIRED` handoff status are tracked in [docs/release-evidence/1.0/completion-ledger.md](../../release-evidence/1.0/completion-ledger.md).
> **Repository:** `https://github.com/abhijeetnardele24-hash/procurex`
> **Branch:** `codex/procurex-100-percent`
> **Pull Request:** [#2](https://github.com/abhijeetnardele24-hash/procurex/pull/2)
> **Review Verdict:** NOT COMPLETE — DO NOT MERGE (Final Remediation in Progress)

---

## 1. Executive Summary & Objective

The objective of this remediation plan is to address every finding from the independent audit, remove all unsupported claims, fix critical authorization vulnerabilities, replace fake adapters with production-grade ports and adapters, eliminate false test references in traceability, complete missing frontend workflows and tests, overhaul Playwright end-to-end tests into verified lifecycles without conditional bypasses, restore accessibility contrast rules, clean up legacy role references, and establish a bulletproof CI/CD release gate.

---

## 2. Remediation Checklist & Status

| Track | Requirement Area | Status | Target Commit / Slice |
| :--- | :--- | :---: | :--- |
| **Track 1** | **Traceability Validator & 52 Missing Methods** | ⏳ In Progress | `test(traceability): detect nonexistent requirement evidence` & `fix(traceability): repair full-product verification mappings` |
| **Track 2** | **Document Object Authorization** | ⏳ Pending | `fix(security): enforce document object authorization` |
| **Track 3** | **Controlled Bid Opening & Evaluation Security** | ⏳ Pending | `fix(security): protect sealed bids and evaluation access` |
| **Track 4** | **RFQ Vendor Confidentiality DTOs** | ⏳ Pending | `fix(security): enforce vendor rfq confidentiality and isolation` |
| **Track 5** | **Vendor Scorecard & Receipt Isolation** | ⏳ Pending | `fix(security): isolate vendor receipts and scorecards` |
| **Track 6** | **PO Approval Separation (Approver Role Only)** | ⏳ Pending | `fix(approval): require assigned approver for purchase orders` |
| **Track 7** | **Exchange Rates, Snapshot Rollback & PO XSS Escaping** | ⏳ Pending | `fix(domain): reject missing exchange rates and snapshot failures` & `fix(rendering): escape printable purchase order content` |
| **Track 8** | **Production Notification & Malware Scanner Adapters** | ⏳ Pending | `feat(notification): add real delivery adapter and reliable outbox` & `feat(document): integrate fail-closed malware scanning` |
| **Track 9** | **Frontend Workflows, Hook Warnings & Lazy Splitting** | ⏳ Pending | `fix(ui): enforce four-role routes and vendor self-service` & `test(frontend): cover completed procurement workflows` |
| **Track 10** | **Playwright E2E Lifecycle & Strict Axe A11y** | ⏳ Pending | `test(e2e): verify the real procurement lifecycle` |
| **Track 11** | **Four-Role Cleanup & Deprecated Role Repo Check** | ⏳ Pending | `refactor(roles): clean up stale role references and enforce automated check` |
| **Track 12** | **CI/CD Quality Gates & Real Container Health Check** | ⏳ Pending | `ci(security): enforce complete release gates` |
| **Track 13** | **OpenAPI Contract & TypeScript Client Verification** | ⏳ Pending | `chore(api): verify openapi specification and generated client` |
| **Track 14** | **GitGuardian Resolution & Local Production Deployment** | ⏳ Pending | `docs(release): reconcile evidence and deployment status` |

---

## 3. Detailed Work Breakdown & Execution Plan

### Track 1: Traceability Validator & Missing Test Methods
- **Problem:** `scripts/validate_traceability.py` passed because it only checked row counts, not real existence of Java test methods, frontend tests, Playwright journeys, or commit ancestors. 53 rows reference non-existent method names.
- **Solution:**
  1. Enhance `scripts/validate_traceability.py` to:
     - Parse AST / regex of Java test classes and verify the referenced method exists.
     - Verify referenced Playwright journey exists in `apps/web/e2e/procurex.spec.ts`.
     - Verify commit SHA exists and is an ancestor of `HEAD`.
     - Verify non-empty, genuine verification evidence.
  2. Add unit tests for the validator (`tests/test_validate_traceability.py`) covering: missing class, missing method, duplicate ID, missing Playwright journey, non-ancestor commit, empty evidence, and valid 134-row matrix.
  3. Implement the missing test methods across:
     - `RfqLifecycleIntegrationTest`: `testRfqHeaderAndLineItemDetails`, `testInviteEligibleVendors`, `testPublishRfqValidation`, `testRfqClarificationBroadcast`, `testRfqMaterialAmendment`, `testRfqDeadlineExtension`, `testRfqAutoCloseAtDeadline`.
     - `QuotationLifecycleIntegrationTest`: `testCreateQuotationDraft`, `testQuotationCommercialDetails`, `testQuotationTotalsCalculation`, `testSaveAndEditDraftQuotation`, `testSubmitQuotationFreezesVersion`, `testVendorCannotViewCompetitorBids`, `testWithdrawSubmittedQuotation`, `testProcurementCannotAlterVendorBid`, `testLateSubmissionHandling`, `testQuotationVersionRetention`.
     - `EvaluationAndAwardIntegrationTest`: `testSideBySideComparisonMatrix`, `testCurrencyConversionWithApprovedRate`, `testRecordEvaluationScoresAndComments`, `testWeightedScoringFormula`, `testAwardRecommendationLifecycle`, `testNonLowestPriceAwardRequiresJustification`, `testFinalAwardAuthorization`, `testNoAwardOutcome`, `testVendorCannotSeeInternalEvaluationScores`.
     - `PurchaseOrderLifecycleIntegrationTest`: `testPoHeaderAndCommercialTerms`, `testPoSequentialNumbering`, `testPoMonetaryIntegrityFromAward`, `testPoApprovalWorkflow`, `testIssuePoToVendor`, `testVendorAcknowledgePo`, `testPoFullStateTransitions`, `testPoMaterialRevisionRetention`, `testPoCancellationAfterIssue`, `testGeneratePrintablePoDocument`.
     - `ReceiptLifecycleIntegrationTest`: `testRecordGoodsReceipt`, `testReceiptDetailFields`, `testPreventCumulativeOverReceipt`, `testPartialReceiptUpdatesPoStatus`, `testPoCompletionAndShortClose`, `testDamagedDeliveryDiscrepancy`.
     - `VendorPerformanceIntegrationTest`: `testCreateVendorPerformanceReview`, `testConfigurableReviewCriteria`, `testWeightedScoreCalculation`, `testPublishedReviewImmutability`, `testVendorPerformanceTrends`, `testVendorReleasedReviewVisibility`.
     - `ReportingSecurityIntegrationTest`: `testReportEnforcesTenantAndRoleAuthorization`, `testExportAuditLogging`, `testAsyncExportAndDownloadToken`, `testPreventInformationLeakageInAggregates`.

---

### Track 2: Document Object Authorization Service
- **Problem:** Document endpoints check authentication, but lack object-level ownership, tenant, role, and lifecycle state checks.
- **Solution:**
  1. Create `DocumentAuthorizationService` in `com.procurex.document.service`.
  2. Implement authorization checks for upload, list, get metadata, replace, delete, token creation, download, and historical version download.
  3. Enforce tenant boundaries and entity ownership:
     - Requisition docs: Requester can only edit draft; Approver can only view during assigned task; Admin follows policy.
     - Vendor docs: Vendor can only manage own docs; other vendors blocked.
     - Finalized/submitted transactional documents cannot be replaced or deleted.
  4. Add integration tests `DocumentAuthorizationIntegrationTest` with negative cross-tenant and cross-actor assertions.

---

### Track 3: Controlled Bid Opening & Evaluation Security
- **Problem:** Requesters or unassigned users could access evaluation; bids could leak before RFQ close/opening.
- **Solution:**
  1. In `EvaluationService` & `RfqEvaluationController`:
     - Reject access if caller is `REQUESTER` or `VENDOR_USER`.
     - Reject evaluation when RFQ status is `DRAFT`, `PUBLISHED`, or `OPEN`.
     - Require RFQ to be `CLOSED` and explicitly unsealed via controlled transition `unsealBids()`.
     - Verify evaluator is an assigned `APPROVER` or `ADMINISTRATOR`.
     - Log immutable audit event on bid unsealing.
  2. Ensure reporting endpoints (`/api/v1/reports/*`) never expose unsealed quotation data for open RFQs.
  3. Add negative regression tests in `EvaluationAndAwardIntegrationTest`.

---

### Track 4: RFQ Vendor Confidentiality & DTO Separation
- **Problem:** `RfqDetailDto` returned internal target pricing, competitor vendor IDs, and internal notes to invited vendors.
- **Solution:**
  1. Create `VendorRfqDetailResponse` and `InternalRfqDetailResponse`.
  2. For `ROLE_VENDOR_USER`:
     - Verify vendor is among invited vendors; return 404/403 if not invited.
     - Return only public requirements, permitted lines, vendor's own invitation status, public clarifications, and deadlines.
     - Strip internal target prices, internal notes, competitor invitations, and evaluation criteria weights.
  3. Require vendor authorization before submitting or reading clarifications.
  4. Add tests verifying vendor receives clean `VendorRfqDetailResponse`.

---

### Track 5: Vendor Scorecard & Receipt Isolation
- **Problem:** Vendors could query arbitrary vendor IDs for scorecards and receipts.
- **Solution:**
  1. Add `/api/v1/vendors/me/scorecards` endpoint; reject arbitrary vendor ID lookups from `VENDOR_USER`.
  2. Exclude internal reviewer notes from vendor-facing scorecards.
  3. In `ReceiptController`:
     - If caller is `VENDOR_USER`, verify the PO belongs to the authenticated vendor organization.
     - Internal users must be `ADMINISTRATOR` (or assigned receiving authority). `REQUESTER` cannot record receipts.
     - Return 404 for other-vendor or other-tenant POs to prevent enumeration.
  4. Add tests for cross-vendor isolation in `ReceiptLifecycleIntegrationTest` and `VendorPerformanceIntegrationTest`.

---

### Track 6: Purchase Order Approval Separation
- **Problem:** `ADMINISTRATOR` could approve purchase orders directly, violating four-role segregation.
- **Solution:**
  1. Purchase order approval requires explicit assigned `APPROVER` (`ROLE_APPROVER`).
  2. Administrator prepares and submits PO for approval, but cannot self-approve.
  3. PO approval task delegates to approval workflow or checks assigned approver ID against authenticated user.
  4. Material revision to PO invalidates approval and resets status to `DRAFT` or `PENDING_APPROVAL`.
  5. Add negative tests verifying Administrator is denied approval action.

---

### Track 7: Exchange Rates, Snapshot Rollback & Printable PO XSS
- **Problem:**
  - Missing exchange rates defaulted to 1:1.
  - Serialization errors during PO/Quotation snapshot were swallowed.
  - Printable PO rendered unescaped HTML strings.
- **Solution:**
  1. `CurrencyExchangeService`: Fail explicitly with `MissingExchangeRateException` if a required rate is not configured. Persist snapshotted rate on evaluation and award.
  2. Wrap snapshot creation in strict transaction; if JSON serialization or snapshot persistence fails, throw `SnapshotCreationException` and rollback transaction.
  3. `PoPrintView.tsx` / backend print renderer: HTML escape all dynamic strings (`HtmlUtils.htmlEscape` or React auto-escaping without `dangerouslySetInnerHTML`).
  4. Add failure injection tests and stored-XSS tests.

---

### Track 8: Replace Fake Adapters (Notifications & Malware Scanner)
- **Problem:**
  - Outbox email delivery assumed success if string contained `@`.
  - Malware scanner checked only for EICAR string.
- **Solution:**
  1. Notifications:
     - Define `NotificationDeliveryPort`.
     - Implement `SmtpNotificationDeliveryAdapter` (uses Spring `JavaMailSender`).
     - Support local Mailpit configuration (`localhost:1025`).
     - `TestNotificationDeliveryAdapter` active only in `@Profile("test")`.
     - Outbox records attempts, provider message ID, exponential backoff, dead-letter status (`FAILED_PERMANENT`).
  2. Malware Scanning:
     - Define `MalwareScanningPort`.
     - Implement `ClamAvMalwareScanningAdapter` (communicates over socket/REST to clamd) with fail-closed behavior.
     - `TestMalwareScanningAdapter` active only in `@Profile("test")`.
     - Quarantine status retained until clean scan record is stored.

---

### Track 9: Complete Frontend Workflows & Code Splitting
- **Problem:** UI had 9 React useEffect dependency warnings, oversized initial bundle, and some workflows lacked dedicated frontend component tests.
- **Solution:**
  1. Fix all 9 `useEffect` dependency warnings using `useCallback` or proper dependency inclusion.
  2. Implement route-level code splitting (`React.lazy` and `Suspense`) in `App.tsx`.
  3. Add component and view tests for RFQ, Quotation, Evaluation, PO, Receiving, Scorecard, and Outbox.
  4. Enforce route guards: Vendor cannot view Vendor Directory or other vendor scorecards; Requester cannot access Evaluation.

---

### Track 10: Replace Navigation-Only Playwright E2E Tests
- **Problem:** Tests were mostly heading checks; used conditional checks (`if (isVisible)`) and `.disableRules(['color-contrast'])`.
- **Solution:**
  1. Write real 21-step lifecycle journey in `apps/web/e2e/procurex.spec.ts`:
     - Admin sets up data -> Requester creates requisition -> Approver approves -> Admin creates RFQ -> Admin invites vendor -> Admin publishes -> Vendor submits quotation -> Admin unseals bids -> Evaluator scores -> Admin awards -> Admin creates PO -> Approver approves PO -> Admin issues PO -> Vendor acknowledges -> Admin receives goods & logs discrepancy -> Admin publishes vendor review -> Vendor views own scorecard -> Safe CSV export -> Outbox delivery verified.
  2. Remove all `if (button.isVisible())` skipping logic and arbitrary timeouts.
  3. Enable full Axe checks without disabling `color-contrast`.
  4. Add tests across 6 viewports (1440x900, 1280x800, 1024x768, 768x1024, 390x844, 360x800).

---

### Track 11: Four-Role Cleanup & Deprecated Role Check
- **Problem:** Stale references to deprecated roles (`PROCUREMENT_MANAGER`, `FINANCE_REVIEWER`, `BUYER`, etc.) might linger in code or docs.
- **Solution:**
  1. Remove active references across runtime utilities, docs, and configs.
  2. Add automated script `scripts/check_four_roles.py` to enforce that deprecated role names appear only in historical migrations, migration tests, or marked ADRs.

---

### Track 12: CI/CD Pipeline & Real Container Health Verification
- **Problem:** "Container Build & Health Gate" only built the Docker image without starting it or checking health.
- **Solution:**
  1. Update `.github/workflows/ci.yml`:
     - Add `git diff --check`.
     - Add `python scripts/validate_traceability.py --release`.
     - Add `python scripts/check_four_roles.py`.
     - Container Gate: Start PostgreSQL service, start built Docker image, poll `/actuator/health/liveness` and `/actuator/health/readiness`, fail if not 200 UP.
     - Add security scan steps (CodeQL, Gitleaks, Trivy).

---

### Track 13: OpenAPI Specification & Generated Client Verification
- **Problem:** OpenAPI contract must reflect reality and match TypeScript types without drift.
- **Solution:**
  1. Generate or verify `docs/openapi.yaml` (or `swagger.json`).
  2. Verify frontend API client matches endpoint signatures.

---

### Track 14: GitGuardian & Secrets Resolution
- **Problem:** GitGuardian reported password in `application-test.yml` and commit hashes in `full-product.csv`.
- **Solution:**
  1. Ensure test configs use environment variable defaults with non-sensitive placeholder syntax `${DATABASE_PASSWORD:test_db_pass_only}`.
  2. Document why test-only values are non-secret.

---

### Track 15: Deployment Readiness & Honest Status
- **Problem:** No fake deployment URLs. If external credentials unavailable, verify local production container and mark `BLOCKED_EXTERNAL`.
- **Solution:**
  1. Test container locally with PostgreSQL.
  2. Document production readiness and deployment parameters honestly.
  3. Reconcile PR description and release evidence in `docs/release-evidence/1.0/`.
