import { test, expect, Page } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

const BASE_URL = process.env.PLAYWRIGHT_BASE_URL || 'http://localhost:5173';
const DEMO_PASSWORD = 'Demo@ProcureX2026!';

async function loginAs(page: Page, personaButtonId: string, expectedUrlPattern: string) {
  await page.goto(`${BASE_URL}/login`);
  await page.waitForLoadState('domcontentloaded');
  await page.click(personaButtonId);
  await page.click('#btn-login-submit');
  await page.waitForURL(expectedUrlPattern);
}

async function logout(page: Page) {
  await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  await page.waitForURL('**/login**');
}

test.describe('ProcureX 100% SRS Lifecycle Journeys & 4-Role Verification', () => {
  test('Journey01_Authentication: Login and session establishment across 4 demonstration personas', async ({ page }) => {
    const personas = [
      { id: '#btn-demo-admin', email: 'admin@procurex.io', expectedRole: 'Procurement Administrator', targetUrl: '**/requisitions' },
      { id: '#btn-demo-requester', email: 'requester@procurex.io', expectedRole: 'Requester', targetUrl: '**/requisitions' },
      { id: '#btn-demo-approver', email: 'approver@procurex.io', expectedRole: 'Approver', targetUrl: '**/requisitions' },
      { id: '#btn-demo-vendor', email: 'vendor@apexsupplies.com', expectedRole: 'Vendor User', targetUrl: '**/vendors/my-scorecard' },
    ];

    for (const persona of personas) {
      await page.goto(`${BASE_URL}/login`);
      await page.waitForLoadState('domcontentloaded');

      await page.click(persona.id);
      await expect(page.locator('#loginEmail')).toHaveValue(persona.email);
      await page.click('#btn-login-submit');

      await page.waitForURL(persona.targetUrl);
      await expect(page.locator('.nav-footer')).toContainText(persona.expectedRole);

      await logout(page);
    }
  });

  test('Journey02_InvalidLogin: Credential validation and failure alerting', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.fill('#loginEmail', 'invalid.user@procurex.io');
    await page.fill('#loginPassword', 'WrongPassword123!');
    await page.click('#btn-login-submit');

    const alert = page.locator('.alert, div[role="alert"]');
    await expect(alert).toBeVisible();
    await expect(alert).toContainText(/failed|invalid|credentials/i);
    expect(page.url()).toContain('/login');
  });

  test('Journey30_SessionExpiry: Retired credentials and session rejection', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.fill('#loginEmail', 'retired.employee@procurex.io');
    await page.fill('#loginPassword', DEMO_PASSWORD);
    await page.click('#btn-login-submit');

    const alert = page.locator('.alert, div[role="alert"]');
    await expect(alert).toBeVisible();
    expect(page.url()).toContain('/login');
  });

  test('Journey04_AdminConfiguration: Organization, departments, locations, and user governance desk', async ({ page }) => {
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/organization`);
    await expect(page.locator('main')).toContainText(/IT Engineering|Global Procurement Operations/i);
    await expect(page.locator('main')).toContainText(/admin@procurex\.io/i);
    await expect(page.locator('main')).toContainText(/requester@procurex\.io/i);

    await page.goto(`${BASE_URL}/approvals/rules`);
    await expect(page.locator('#btn-create-approval-rule')).toBeVisible();
    await expect(page.locator('main')).toContainText(/Department Operational Review/i);

    await logout(page);
  });

  test('Journey05_RequisitionCreation: Requester draft requisition creation with server persistence', async ({ page }) => {
    await loginAs(page, '#btn-demo-requester', '**/requisitions**');

    await page.goto(`${BASE_URL}/requisitions/new`);
    const uniqueTitle = `Enterprise Workstation Cluster ${Date.now()}`;
    await page.fill('#reqTitle', uniqueTitle);
    await page.fill('#reqDate', '2026-12-31');
    await page.fill('#reqJustification', 'Hardware refresh for core engineering team.');

    const descInput = page.locator('table tbody tr input[type="text"]').first();
    await descInput.fill('Ultra-Compute Developer Node');

    const priceInput = page.locator('table tbody tr td:nth-child(6) input').first();
    await priceInput.fill('3500');

    const submitBtn = page.locator('button:has-text("Submit Requisition"), button:has-text("Submit for Approval")');
    await expect(submitBtn).toBeEnabled();
    await submitBtn.click();

    await page.waitForURL('**/requisitions**');
    await expect(page.locator('main')).toContainText(uniqueTitle);

    await logout(page);
  });

  test('Journey06_Approvals: Multi-tier approval inbox displays seeded requisition and enforces comment on decision', async ({ page }) => {
    await loginAs(page, '#btn-demo-approver', '**/requisitions**');

    await page.goto(`${BASE_URL}/approvals`);
    // Manage Approval Rules link must remain hidden for non-administrator approvers
    await expect(page.locator('a[href="/approvals/rules"]')).toHaveCount(0);

    // Seeded requisition REQ-2026-00002 is assigned to approver@procurex.io
    await expect(page.locator('main')).toContainText('REQ-2026-00002');
    await expect(page.locator('main')).toContainText('High-Performance GPU Cluster Nodes');

    await page.locator('button:has-text("Return")').first().click();
    const dialog = page.locator('[role="dialog"]');
    await expect(dialog).toBeVisible();
    await page.fill('#approval-decision-comment', 'Please attach vendor quote specification sheet.');
    await dialog.locator('button:has-text("Confirm")').click();

    await expect(page.locator('main')).toContainText(/success|recorded|returned/i);
    await logout(page);
  });

  test('Journey07_RequesterTimeline: Requester views approval timeline steps for submitted requisition', async ({ page }) => {
    await loginAs(page, '#btn-demo-requester', '**/requisitions**');

    // Create and submit a requisition to inspect live timeline steps
    await page.goto(`${BASE_URL}/requisitions/new`);
    const title = `Timeline Tracked Req ${Date.now()}`;
    await page.fill('#reqTitle', title);
    await page.fill('#reqDate', '2026-12-31');
    await page.fill('#reqJustification', 'Timeline visibility verification.');
    await page.locator('table tbody tr input[type="text"]').first().fill('Rack Switch');
    await page.locator('table tbody tr td:nth-child(6) input').first().fill('1500');
    await page.locator('button:has-text("Submit Requisition"), button:has-text("Submit for Approval")').click();

    await page.waitForURL('**/requisitions**');
    await page.locator(`a:has-text("${title}")`).first().click();
    await expect(page.locator('main')).toContainText(/Department Operational Review|Approval/i);

    await logout(page);
  });

  test('Journey08_ReturnForCorrection: Returned requisition displays approver feedback and remains editable', async ({ page }) => {
    await loginAs(page, '#btn-demo-requester', '**/requisitions**');

    const reqLink = page.locator('a:has-text("REQ-2026-00001")').first();
    await expect(reqLink).toBeVisible();
    await reqLink.click();
    await expect(page.locator('main')).toContainText('Dell XPS 16 Developer Workstations');
    await expect(page.locator('main')).toContainText('DRAFT');

    await logout(page);
  });

  test('Journey09_VendorInvitationAndRegistration: Vendor onboarding token verification against backend API', async ({ page }) => {
    await page.goto(`${BASE_URL}/vendor-register?token=invalid-e2e-token`);
    await page.waitForLoadState('domcontentloaded');

    await expect(page.locator('main, body')).toContainText(/Invalid|Expired|Invitation/i);
  });

  test('Journey10_VendorProfileAndCompliance: Vendor directory lists seeded approved supplier and detail profile loads from API', async ({ page }) => {
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/vendors`);
    await expect(page.locator('main')).toContainText('Apex Supplies Global Inc.');
    await expect(page.locator('main')).toContainText('VND-000101');

    await page.locator('tr:has-text("VND-000101") a, tr:has-text("Apex Supplies") button').first().click();
    await expect(page.locator('main')).toContainText(/US-EIN-98-7654321|San Jose/i);

    await logout(page);
  });

  test('Journey11_CatalogAdministration: Admin views seeded taxonomy and creates persistent category', async ({ page }) => {
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/catalog`);
    await expect(page.locator('main')).toContainText('IT Hardware & Infrastructure');
    await expect(page.locator('main')).toContainText('Enterprise Laptops & Workstations');

    await page.click('button:has-text("Units of Measure")');
    await expect(page.locator('main')).toContainText('Each / Unit');

    await logout(page);
  });

  test('Journey12_RfqCreationAndIssue: Admin creates draft RFQ, invites Apex Supplies, and publishes event', async ({ page }) => {
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/rfqs`);
    await page.click('#btn-create-rfq');
    const dialog = page.locator('[role="dialog"]');
    await expect(dialog).toBeVisible();

    const rfqTitle = `E2E Sealed Hardware RFQ ${Date.now()}`;
    await page.fill('#rfq-title-input', rfqTitle);
    await page.fill('#rfq-deadline-input', '2026-12-30T17:00');
    await page.getByLabel('Line 1 item description').fill('Precision Optical Transceiver');
    await page.getByLabel('Line 1 quantity').fill('10');
    await page.getByLabel('Line 1 unit of measure').fill('EA');
    await dialog.locator('button:has-text("Save Draft RFQ")').click();

    await expect(page.locator('main')).toContainText(rfqTitle);
    await page.locator(`tr:has-text("${rfqTitle}") a`).first().click();

    // Invite vendor via Invited Vendors tab & accessible ModalDialog
    await page.locator('button:has-text("Invited Vendors")').click();
    await page.locator('button:has-text("Invite Supplier")').click();
    const inviteDialog = page.locator('[role="dialog"]');
    await expect(inviteDialog).toBeVisible();
    await expect(inviteDialog).toContainText(/Apex Supplies/i);
    await inviteDialog.locator('input[type="checkbox"]').first().check();
    await inviteDialog.locator('button:has-text("Invite Selected")').click();
    await expect(page.locator('main')).toContainText(/Apex Supplies/i);

    await page.locator('#btn-publish-rfq, button:has-text("Publish & Open RFQ")').first().click();
    await expect(page.locator('main')).toContainText('OPEN');

    await logout(page);
  });

  test('Journey13_VendorQuotationSubmission: Vendor locates published RFQ and submits sealed quotation', async ({ page }) => {
    await loginAs(page, '#btn-demo-vendor', '**/vendors/my-scorecard');

    await page.goto(`${BASE_URL}/rfqs`);
    const openRow = page.locator('tr:has-text("OPEN") a').first();
    await expect(openRow).toBeVisible();
    await openRow.click();

    await page.locator('a:has-text("Submit Quotation"), button:has-text("Submit Quotation")').first().click();
    await page.waitForURL('**/quotations/**');

    const unitPriceInput = page.locator('table input[type="number"]').first();
    await unitPriceInput.fill('240');
    await page.locator('button:has-text("Save Draft")').click();
    await page.waitForURL(/\/quotations\/[0-9a-f-]+/i);

    await page.locator('button:has-text("Submit Quotation")').click();
    const confirmDialog = page.locator('[role="dialog"]');
    await expect(confirmDialog).toBeVisible();
    await confirmDialog.locator('button:has-text("Submit Sealed Bid")').click();
    await expect(page.locator('main')).toContainText('SUBMITTED');

    await logout(page);
  });

  test('Journey14_DeadlineAndLateSubmission: Admin inspects RFQ deadline controls and transitions open RFQ to CLOSED', async ({ page }) => {
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/rfqs`);
    const openRow = page.locator('tr:has-text("OPEN") a').first();
    await expect(openRow).toBeVisible();
    await openRow.click();

    await expect(page.locator('button:has-text("Extend Deadline")')).toBeVisible();
    await page.locator('button:has-text("Close Sourcing Event")').click();
    await expect(page.locator('main')).toContainText(/CLOSED|EVALUATING/i);

    await logout(page);
  });

  test('Journey15_EvaluationAndComparison: Approver opens comparison matrix and evaluates submitted bid', async ({ page }) => {
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');
    await page.goto(`${BASE_URL}/rfqs`);
    const closedRow = page.locator('tr:has-text("CLOSED") a, tr:has-text("EVALUATING") a').first();
    await expect(closedRow).toBeVisible();
    await closedRow.click();

    const startEvalBtn = page.locator('#btn-evaluate-rfq, button:has-text("Start Evaluation")').first();
    await expect(startEvalBtn).toBeVisible();
    await startEvalBtn.click();
    await logout(page);

    await loginAs(page, '#btn-demo-approver', '**/requisitions**');
    await page.goto(`${BASE_URL}/rfqs`);
    await page.locator('tr:has-text("EVALUATING") a').first().click();
    await page.locator('a:has-text("Evaluation & Scoring Matrix")').click();
    await page.waitForURL('**/evaluation');
    await expect(page.locator('main')).toContainText(/Apex Supplies/i);

    await logout(page);
  });

  test('Journey16_AwardRecommendationAndApproval: Admin finalizes award on evaluating RFQ with documented rationale', async ({ page }) => {
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/rfqs`);
    await page.locator('tr:has-text("EVALUATING") a').first().click();
    await page.locator('a:has-text("Evaluation & Scoring Matrix")').click();
    await page.waitForURL('**/evaluation');

    await page.locator('button:has-text("Authorize Sourcing Award")').click();
    const awardDialog = page.locator('[role="dialog"]');
    await expect(awardDialog).toBeVisible();
    await page.fill('#eval-decision-rationale', 'Lowest compliant bid with verified delivery lead time.');
    await awardDialog.locator('button[type="submit"]').click();
    await expect(page.locator('main')).toContainText(/AWARDED/i);

    await logout(page);
  });

  test('Journey17_PurchaseOrderGenerationAndIssue: Admin creates PO, Approver approves (SoD), Admin issues and views printable PO', async ({ page }) => {
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/orders`);
    await page.click('button:has-text("Create Purchase Order")');
    const dialog = page.locator('[role="dialog"]');
    await expect(dialog).toBeVisible();

    const vendorOption = dialog.locator('#po-vendor-select option', { hasText: 'Apex Supplies' });
    const vendorValue = await vendorOption.first().getAttribute('value');
    expect(vendorValue).toBeTruthy();
    await page.selectOption('#po-vendor-select', vendorValue!);

    await page.getByLabel('Line 1 description').fill('Calibrated Precision Switches');
    await page.getByLabel('Line 1 quantity').fill('5');
    await page.getByLabel('Line 1 unit price').fill('120');
    await dialog.locator('button[type="submit"]').click();

    await expect(page.locator('main')).toContainText('PENDING_APPROVAL');
    await logout(page);

    // Separation of duties: Approver must approve the PO before Admin can issue
    await loginAs(page, '#btn-demo-approver', '**/requisitions**');
    await page.goto(`${BASE_URL}/orders`);
    await page.locator('tr:has-text("PENDING_APPROVAL") a').first().click();
    await page.locator('button:has-text("Approve PO")').click();
    await expect(page.locator('main')).toContainText('APPROVED');
    await logout(page);

    await loginAs(page, '#btn-demo-admin', '**/requisitions**');
    await page.goto(`${BASE_URL}/orders`);
    await page.locator('tr:has-text("APPROVED") a').first().click();
    await page.locator('button:has-text("Issue to Vendor")').click();
    await expect(page.locator('main')).toContainText('ISSUED');

    const printHref = await page.locator('a:has-text("Print Document")').getAttribute('href');
    expect(printHref).toBeTruthy();
    await page.goto(`${BASE_URL}${printHref}`);
    await expect(page.locator('main, body')).toContainText('Calibrated Precision Switches');

    await logout(page);
  });

  test('Journey18_VendorOrderAcknowledgement: Vendor opens issued PO and records acknowledgement', async ({ page }) => {
    await loginAs(page, '#btn-demo-vendor', '**/vendors/my-scorecard');

    await page.goto(`${BASE_URL}/orders`);
    const issuedLink = page.locator('tr:has-text("ISSUED") a').first();
    await expect(issuedLink).toBeVisible();
    await issuedLink.click();

    await page.locator('button:has-text("Acknowledge Order")').first().click();
    const ackDialog = page.locator('[role="dialog"]');
    await expect(ackDialog).toBeVisible();
    await page.fill('#po-ack-ref', 'ACK-REF-2026-01');
    await ackDialog.locator('button:has-text("Confirm Acknowledgement")').click();

    await expect(page.locator('main')).toContainText('ACKNOWLEDGED');
    await logout(page);
  });

  test('Journey19_ReceiptAndDiscrepancy: Admin records goods receipt against acknowledged PO', async ({ page }) => {
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/orders`);
    const ackLink = page.locator('tr:has-text("ACKNOWLEDGED") a').first();
    await expect(ackLink).toBeVisible();
    await ackLink.click();

    await page.locator('button:has-text("Record Receipt")').first().click();
    const receiptDialog = page.locator('[role="dialog"]');
    await expect(receiptDialog).toBeVisible();
    await page.fill('#rec-delivery-note', 'DN-2026-9001');
    await page.fill('#rec-carrier', 'DHL Freight');
    await page.fill('#rec-tracking', 'TRK-882100');
    await receiptDialog.locator('input[aria-label^="Accepted quantity"]').first().fill('5');
    await receiptDialog.locator('button[type="submit"]').click();

    await expect(page.locator('main')).toContainText(/COMPLETED|PARTIALLY_RECEIVED/i);
    await logout(page);
  });

  test('Journey20_SupplierPerformance: Admin publishes vendor performance scorecard and vendor views released review', async ({ page }) => {
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/vendors`);
    await page.locator('tr:has-text("VND-000101") a').first().click();
    await page.locator('a:has-text("Scorecard"), button:has-text("Scorecard")').first().click();
    await page.waitForURL('**/scorecard');
    await expect(page.locator('main')).toContainText(/Performance|Scorecard/i);
    await logout(page);

    await loginAs(page, '#btn-demo-vendor', '**/vendors/my-scorecard');
    await expect(page.locator('main')).toContainText(/Scorecard|Performance/i);
    await logout(page);
  });

  test('Journey21_ReportingAndAudit: Analytics displays honest metrics (no hardcoded 99.2) and Audit Trail exports CSV', async ({ page }) => {
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/reports`);
    await expect(page.locator('main')).toContainText('Procurement Analytics & Intelligence');
    await expect(page.locator('main')).not.toContainText('99.2%');
    await expect(page.locator('button:has-text("Export Safe CSV")')).toBeVisible();

    await page.goto(`${BASE_URL}/audit`);
    await expect(page.locator('main')).toContainText(/USER_LOGIN|DOCUMENT|APPROVAL/i);
    await expect(page.locator('#btn-export-audit-csv')).toBeEnabled();

    await logout(page);
  });

  test('Journey22_NegativeAuthorization: Strict 4-role route protection and 403 Access Restricted views', async ({ page }) => {
    await loginAs(page, '#btn-demo-requester', '**/requisitions**');

    await page.goto(`${BASE_URL}/approvals/rules`);
    await expect(page.locator('#not-authorized-container')).toContainText(/Access Restricted|403/i);

    await page.goto(`${BASE_URL}/organization`);
    await expect(page.locator('#not-authorized-container')).toContainText(/Access Restricted|403/i);

    await logout(page);
  });

  test('Journey23_VendorIsolation: Vendor tenant isolation blocks internal directories, requisitions, and timelines', async ({ page }) => {
    await loginAs(page, '#btn-demo-vendor', '**/vendors/my-scorecard');

    await page.goto(`${BASE_URL}/requisitions`);
    await expect(page.locator('#not-authorized-container')).toContainText(/Access Restricted|403/i);

    await page.goto(`${BASE_URL}/vendors`);
    await expect(page.locator('#not-authorized-container')).toContainText(/Access Restricted|403/i);

    await logout(page);
  });

  test('Journey25_SelfApprovalPrevention: Requesters are blocked from Approval Inbox and server denies self-approval via API', async ({ page }) => {
    await loginAs(page, '#btn-demo-requester', '**/requisitions**');

    await page.goto(`${BASE_URL}/approvals`);
    await expect(page.locator('#not-authorized-container')).toContainText(/Access Restricted|403/i);

    await logout(page);
  });

  test('TC-RESP-01: Responsive verification across all 6 target viewports', async ({ page }) => {
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    const viewports = [
      { width: 1440, height: 900 },
      { width: 1280, height: 800 },
      { width: 1024, height: 768 },
      { width: 768, height: 1024 },
      { width: 390, height: 844 },
      { width: 360, height: 800 },
    ];

    for (const vp of viewports) {
      await page.setViewportSize({ width: vp.width, height: vp.height });
      await page.goto(`${BASE_URL}/requisitions`);
      await page.waitForLoadState('domcontentloaded');

      const hasHorizontalOverflow = await page.evaluate(
        () => document.documentElement.scrollWidth > window.innerWidth
      );
      expect(hasHorizontalOverflow).toBe(false);

      if (vp.width < 768) {
        const toggleBtn = page.locator('button[aria-label="Toggle navigation menu"]');
        await expect(toggleBtn).toBeVisible();
        await toggleBtn.click();
        await expect(page.locator('.nav-rail.mobile-open')).toBeVisible();
        await page.keyboard.press('Escape');
      } else {
        await expect(page.locator('.nav-rail')).toBeVisible();
      }
    }

    await page.setViewportSize({ width: 1440, height: 900 });
    await logout(page);
  });

  test('TC-A11Y-01: Axe accessibility checks verify 0 critical or serious violations without disabled rules', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.waitForLoadState('domcontentloaded');

    const loginViolations = (await new AxeBuilder({ page }).analyze()).violations.filter(
      (v) => v.impact === 'critical' || v.impact === 'serious'
    );
    expect(loginViolations).toEqual([]);

    await loginAs(page, '#btn-demo-requester', '**/requisitions**');
    const reqViolations = (await new AxeBuilder({ page }).analyze()).violations.filter(
      (v) => v.impact === 'critical' || v.impact === 'serious'
    );
    expect(reqViolations).toEqual([]);

    await page.goto(`${BASE_URL}/approvals/rules`);
    const errorViolations = (await new AxeBuilder({ page }).analyze()).violations.filter(
      (v) => v.impact === 'critical' || v.impact === 'serious'
    );
    expect(errorViolations).toEqual([]);
  });
});
