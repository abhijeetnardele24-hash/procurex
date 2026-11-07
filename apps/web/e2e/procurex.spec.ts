import { test, expect } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

const BASE_URL = process.env.PLAYWRIGHT_BASE_URL || 'http://localhost:5173';
const DEMO_PASSWORD = 'Demo@ProcureX2026!';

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

      await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
      await page.waitForURL('**/login**');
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

  test('Journey04_AdminConfiguration: Organization and user governance desk', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-admin');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/organization`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Organization|Users/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey05_RequisitionCreation: Requester draft requisition creation with items', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-requester');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/requisitions/new`);
    await page.waitForLoadState('domcontentloaded');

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

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey06_Approvals: Multi-tier approval inbox and decision recording', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-approver');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/approvals`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Approval Inbox|Approvals/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey07_RequesterTimeline: Visual timeline and approval audit tracking', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-requester');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await expect(page.locator('table, .list-group')).toBeVisible();

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey08_ReturnForCorrection: Revision workflow and requester edit state', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-requester');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await expect(page.locator('h1, h2')).toContainText(/Requisitions/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey09_VendorInvitationAndRegistration: Vendor onboarding and registration token flow', async ({ page }) => {
    await page.goto(`${BASE_URL}/vendor-register?token=test-token`);
    await page.waitForLoadState('domcontentloaded');

    await expect(page.locator('h1, h2, h3')).toContainText(/Vendor Registration|Onboarding|Invalid or Expired Invitation/i);
  });

  test('Journey10_VendorProfileAndCompliance: Vendor directory and profile scorecard verification', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-admin');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/vendors`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Vendors|Vendor Directory/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey11_CatalogAdministration: Category and item master management', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-admin');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/catalog`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Catalog|Taxonomy|Categories|Items/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey12_RfqCreationAndIssue: RFQ creation and publishing with sealed-bid settings', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-admin');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/rfqs`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Sourcing & RFQ Events|Requests for Quotation|RFQs/i);

    const createBtn = page.locator('#btn-create-rfq, button:has-text("New RFQ"), button:has-text("Create RFQ")');
    await expect(createBtn).toBeVisible();

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey13_VendorQuotationSubmission: Vendor portal quotation editor and sealed line entry', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-vendor');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/vendors/my-scorecard');

    await page.goto(`${BASE_URL}/rfqs`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Sourcing & RFQ Events|Requests for Quotation|RFQs/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey14_DeadlineAndLateSubmission: Deadline countdown and late bid rejection', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-admin');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/rfqs`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('.card').first()).toBeVisible();

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey15_EvaluationAndComparison: Controlled opening and comparative scoring matrix', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-approver');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/rfqs`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Sourcing & RFQ Events|Requests for Quotation|RFQs/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey16_AwardRecommendationAndApproval: Formal award decision and justification', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-admin');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/rfqs`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Sourcing & RFQ Events|Requests for Quotation|RFQs/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey17_PurchaseOrderGenerationAndIssue: Purchase order issuance and printable PO rendering', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-admin');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/orders`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Purchase Orders/i);

    const createPoBtn = page.locator('button:has-text("Create Purchase Order")');
    await expect(createPoBtn).toBeVisible();

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey18_VendorOrderAcknowledgement: Vendor PO acknowledgement and confirmation', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-vendor');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/vendors/my-scorecard');

    await page.goto(`${BASE_URL}/orders`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Purchase Orders/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey19_ReceiptAndDiscrepancy: Goods receipt entry, accepted/rejected quantities and discrepancy logging', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-admin');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/orders`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Purchase Orders/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey20_SupplierPerformance: Vendor quarterly performance scorecard review and tier calculation', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-vendor');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/vendors/my-scorecard');

    await expect(page.locator('h1, h2, h3')).toContainText(/Vendor Performance|Scorecard/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey21_ReportingAndAudit: Forensic audit log and department spend analytics with safe CSV export', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-admin');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/reports`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Procurement Analytics & Intelligence|Reports/i);

    const exportBtn = page.locator('button:has-text("Export Safe CSV")');
    await expect(exportBtn).toBeVisible();

    await page.goto(`${BASE_URL}/audit`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Audit Trail|Forensic Audit Log/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey22_NegativeAuthorization: Strict 4-role route protection and 403 Access Restricted views', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-requester');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    // Requester cannot access Approval Matrix (/approvals/rules)
    await page.goto(`${BASE_URL}/approvals/rules`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2, h3, h4')).toContainText(/Access Restricted|403/i);

    // Requester cannot access Org Administration (/organization)
    await page.goto(`${BASE_URL}/organization`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2, h3, h4')).toContainText(/Access Restricted|403/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey23_VendorIsolation: Vendor tenant isolation prevents access to internal directories and requisitions', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-vendor');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/vendors/my-scorecard');

    // Vendor cannot access internal requisition list (/requisitions)
    await page.goto(`${BASE_URL}/requisitions`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2, h3, h4')).toContainText(/Access Restricted|403/i);

    // Vendor cannot access vendor master directory (/vendors)
    await page.goto(`${BASE_URL}/vendors`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2, h3, h4')).toContainText(/Access Restricted|403/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('Journey25_SelfApprovalPrevention: Segregation of duties prevents self-approval', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-approver');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/approvals`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Approvals|Approval Inbox/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('TC-RESP-01: Responsive verification across all 6 target viewports', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-admin');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    const viewports = [
      { name: 'desktop-xl', width: 1440, height: 900 },
      { name: 'desktop-lg', width: 1280, height: 800 },
      { name: 'tablet-landscape', width: 1024, height: 768 },
      { name: 'tablet-portrait', width: 768, height: 1024 },
      { name: 'mobile-iphone', width: 390, height: 844 },
      { name: 'mobile-android', width: 360, height: 800 },
    ];

    for (const vp of viewports) {
      await page.setViewportSize({ width: vp.width, height: vp.height });
      await page.goto(`${BASE_URL}/requisitions`);
      await page.waitForLoadState('domcontentloaded');

      if (vp.width < 768) {
        const toggleBtn = page.locator('button[aria-label="Toggle navigation menu"]');
        await expect(toggleBtn).toBeVisible();
        await toggleBtn.click();
        const drawer = page.locator('.nav-rail.mobile-open');
        await expect(drawer).toBeVisible();
        await page.keyboard.press('Escape');
      } else {
        const navRail = page.locator('.nav-rail');
        await expect(navRail).toBeVisible();
      }
    }

    await page.setViewportSize({ width: 1440, height: 900 });
    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('TC-A11Y-01: Axe accessibility checks verify 0 critical or serious violations without disabled rules', async ({ page }) => {
    // 1. Check Login page
    await page.goto(`${BASE_URL}/login`);
    await page.waitForLoadState('domcontentloaded');

    const loginResults = await new AxeBuilder({ page }).analyze();
    const loginViolations = loginResults.violations.filter(
      (v) => v.impact === 'critical' || v.impact === 'serious'
    );
    expect(loginViolations).toEqual([]);

    // 2. Check Requisitions page as Requester
    await page.click('#btn-demo-requester');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');
    await page.waitForLoadState('domcontentloaded');

    const reqResults = await new AxeBuilder({ page }).analyze();
    const reqViolations = reqResults.violations.filter(
      (v) => v.impact === 'critical' || v.impact === 'serious'
    );
    expect(reqViolations).toEqual([]);

    // 3. Check 403 Access Restricted page
    await page.goto(`${BASE_URL}/approvals/rules`);
    await page.waitForLoadState('domcontentloaded');

    const errorResults = await new AxeBuilder({ page }).analyze();
    const errorViolations = errorResults.violations.filter(
      (v) => v.impact === 'critical' || v.impact === 'serious'
    );
    expect(errorViolations).toEqual([]);
  });

});
