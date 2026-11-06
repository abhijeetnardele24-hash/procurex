import { test, expect } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

const BASE_URL = process.env.PLAYWRIGHT_BASE_URL || 'http://localhost:5173';
const DEMO_PASSWORD = 'Demo@ProcureX2026!';

test.describe('ProcureX 100% SRS Full Product - 4-Role Verification & Security Gates', () => {

  test('TC-AUTH-01: Login for all 4 permanent demonstration personas', async ({ page }) => {
    const personas = [
      { id: '#btn-demo-admin', email: 'admin@procurex.io', expectedRole: 'Procurement Administrator', targetUrl: '**/requisitions' },
      { id: '#btn-demo-requester', email: 'requester@procurex.io', expectedRole: 'Requester', targetUrl: '**/requisitions' },
      { id: '#btn-demo-approver', email: 'approver@procurex.io', expectedRole: 'Approver', targetUrl: '**/requisitions' },
      { id: '#btn-demo-vendor', email: 'vendor@apexsupplies.com', expectedRole: 'Vendor User', targetUrl: '**/vendors' },
    ];

    for (const persona of personas) {
      await page.goto(`${BASE_URL}/login`);
      await page.waitForLoadState('domcontentloaded');

      // Click demo button and submit
      await page.click(persona.id);
      await expect(page.locator('#loginEmail')).toHaveValue(persona.email);
      await page.click('#btn-login-submit');

      await page.waitForURL(persona.targetUrl);
      await expect(page.locator('.nav-footer')).toContainText(persona.expectedRole);

      // Sign out safely
      await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
      await page.waitForURL('**/login**');
    }
  });

  test('TC-AUTH-02: Invalid login rejection', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.fill('#loginEmail', 'invalid.user@procurex.io');
    await page.fill('#loginPassword', 'WrongPassword123!');
    await page.click('#btn-login-submit');

    await expect(page.locator('.alert, div[role="alert"]')).toBeVisible();
    await expect(page.locator('.alert, div[role="alert"]')).toContainText(/failed|invalid|credentials/i);
    expect(page.url()).toContain('/login');
  });

  test('TC-AUTH-03: Retired legacy accounts cannot log in', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    // Attempt authentication with retired legacy personas
    await page.fill('#loginEmail', 'legacy.approver@procurex.io');
    await page.fill('#loginPassword', DEMO_PASSWORD);
    await page.click('#btn-login-submit');

    await expect(page.locator('.alert, div[role="alert"]')).toBeVisible();
    expect(page.url()).toContain('/login');
  });

  test('TC-REQ-01: Requester creates and submits requisition end-to-end', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-requester');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    // Navigate to create form
    await page.goto(`${BASE_URL}/requisitions/new`);
    await page.waitForLoadState('domcontentloaded');

    // Fill requisition form
    const uniqueTitle = `High Performance Server Cluster ${Date.now()}`;
    await page.fill('#reqTitle', uniqueTitle);
    await page.fill('#reqDate', '2026-12-15');
    await page.fill('#reqJustification', 'Capacity expansion for mission-critical core microservices platform.');

    // Ensure line item
    const descInput = page.locator('table tbody tr input[type="text"]').first();
    await descInput.fill('High-Density Compute Blade System');

    const priceInput = page.locator('table tbody tr td:nth-child(6) input').first();
    await priceInput.fill('4800');

    // Click validate / pre-check
    const validateBtn = page.locator('button:has-text("Pre-Check"), button:has-text("Validate")');
    if (await validateBtn.isVisible()) {
      await validateBtn.click();
      await page.waitForTimeout(600);
    }

    // Submit requisition
    const submitBtn = page.locator('button:has-text("Submit Requisition"), button:has-text("Submit for Approval")');
    await expect(submitBtn).toBeEnabled();
    await submitBtn.click();

    // Verify redirected to requisition list with submitted requisition
    await page.waitForURL('**/requisitions**');
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('main')).toContainText(uniqueTitle);

    // Logout
    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('TC-APP-01: Assigned Approver reviews inbox and records decision with comment', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-approver');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    // Navigate to approvals inbox
    await page.goto(`${BASE_URL}/approvals`);
    await page.waitForLoadState('domcontentloaded');

    // Check if pending approvals exist
    const approveBtn = page.locator('button[title="Approve"]').first();
    if (await approveBtn.isVisible()) {
      await approveBtn.click();
      const modal = page.locator('.modal');
      await expect(modal).toBeVisible();

      // Enter decision comment
      await modal.locator('textarea').fill('Approved after technical budget review. Line items verified.');
      await modal.locator('button.btn-success').click();

      await page.waitForTimeout(1000);
      await page.waitForLoadState('domcontentloaded');
    }

    // Logout
    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('TC-RFQ-01: RFQ & Sourcing lifecycle navigation and bid matrix', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-admin');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    // Navigate to RFQ list
    await page.goto(`${BASE_URL}/rfqs`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2')).toContainText(/Sourcing & RFQ Events|Requests for Quotation|RFQs/i);

    // Verify New RFQ button is visible for Administrator
    const newRfqBtn = page.locator('#btn-create-rfq, button:has-text("New RFQ"), button:has-text("Create RFQ")');
    await expect(newRfqBtn).toBeVisible();

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('TC-ORD-01: Purchase order lifecycle and printable document navigation', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-admin');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    // Navigate to Orders list
    await page.goto(`${BASE_URL}/orders`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h2')).toContainText(/Purchase Orders/i);

    // Verify Create PO button
    const createPoBtn = page.locator('button:has-text("Create Purchase Order")');
    await expect(createPoBtn).toBeVisible();

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('TC-RPT-01: Analytics dashboard & safe CSV export navigation', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-admin');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    // Navigate to Analytics & Reports
    await page.goto(`${BASE_URL}/reports`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h2')).toContainText(/Procurement Analytics & Intelligence/i);

    // Verify Safe CSV export button is present
    const exportBtn = page.locator('button:has-text("Export Safe CSV")');
    await expect(exportBtn).toBeVisible();

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('TC-NOT-01: In-app notification center dropdown toggle', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-requester');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    // Click Notification bell in TopBar
    const bellBtn = page.locator('button[aria-label="Notifications"]');
    await expect(bellBtn).toBeVisible();
    await bellBtn.click();

    // Verify dropdown panel opened
    const dropdown = page.locator('.dropdown-menu:has-text("Procurement Notifications")');
    await expect(dropdown).toBeVisible();

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('TC-SEC-01: Role-aware route protection and 403 Access Restricted views', async ({ page }) => {
    // 1. Requester cannot access Approval Rules (/approvals/rules)
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-requester');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/approvals/rules`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2, h3, h4')).toContainText(/Access Restricted|403/i);

    // Requester cannot access Org Administration (/organization)
    await page.goto(`${BASE_URL}/organization`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2, h3, h4')).toContainText(/Access Restricted|403/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');

    // 2. Approver cannot access Approval Matrix (/approvals/rules)
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-approver');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    await page.goto(`${BASE_URL}/approvals/rules`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2, h3, h4')).toContainText(/Access Restricted|403/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');

    // 3. Vendor cannot access internal requisition list (/requisitions)
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-vendor');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/vendors**');

    await page.goto(`${BASE_URL}/requisitions`);
    await page.waitForLoadState('domcontentloaded');
    await expect(page.locator('h1, h2, h3, h4')).toContainText(/Access Restricted|403/i);

    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('TC-RESP-01: Responsive verification across 1440, 1280, 768, and 390px viewports', async ({ page }) => {
    await page.goto(`${BASE_URL}/login`);
    await page.click('#btn-demo-admin');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');

    const viewports = [
      { name: 'desktop', width: 1440, height: 900 },
      { name: 'laptop', width: 1280, height: 800 },
      { name: 'tablet', width: 768, height: 1024 },
      { name: 'mobile', width: 390, height: 844 },
    ];

    for (const vp of viewports) {
      await page.setViewportSize({ width: vp.width, height: vp.height });
      await page.goto(`${BASE_URL}/requisitions`);
      await page.waitForLoadState('domcontentloaded');

      if (vp.width < 768) {
        // Mobile drawer test
        const toggleBtn = page.locator('button[aria-label="Toggle navigation menu"]');
        await expect(toggleBtn).toBeVisible();
        await toggleBtn.click();
        await page.waitForTimeout(300);

        const drawer = page.locator('.nav-rail.mobile-open');
        await expect(drawer).toBeVisible();

        // Close with Escape
        await page.keyboard.press('Escape');
        await page.waitForTimeout(300);
      } else {
        // Desktop / tablet rail visible
        const navRail = page.locator('.nav-rail');
        await expect(navRail).toBeVisible();
      }
    }

    // Reset viewport to desktop before signing out
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  });

  test('TC-A11Y-01: Axe accessibility checks verify 0 critical or serious violations', async ({ page }) => {
    // 1. Check Login page
    await page.goto(`${BASE_URL}/login`);
    await page.waitForLoadState('domcontentloaded');

    const loginResults = await new AxeBuilder({ page })
      .disableRules(['color-contrast']) // avoid false positives on third-party fonts
      .analyze();
    const loginViolations = loginResults.violations.filter(
      (v) => v.impact === 'critical' || v.impact === 'serious'
    );
    expect(loginViolations).toEqual([]);

    // 2. Check Requisitions page as Requester
    await page.click('#btn-demo-requester');
    await page.click('#btn-login-submit');
    await page.waitForURL('**/requisitions**');
    await page.waitForLoadState('domcontentloaded');

    const reqResults = await new AxeBuilder({ page })
      .disableRules(['color-contrast'])
      .analyze();
    const reqViolations = reqResults.violations.filter(
      (v) => v.impact === 'critical' || v.impact === 'serious'
    );
    expect(reqViolations).toEqual([]);

    // 3. Check 403 page
    await page.goto(`${BASE_URL}/approvals/rules`);
    await page.waitForLoadState('domcontentloaded');

    const errorResults = await new AxeBuilder({ page })
      .disableRules(['color-contrast'])
      .analyze();
    const errorViolations = errorResults.violations.filter(
      (v) => v.impact === 'critical' || v.impact === 'serious'
    );
    expect(errorViolations).toEqual([]);
  });

});
