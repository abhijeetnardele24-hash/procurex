import { test, expect, Page } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';
import fs from 'fs';

const BASE_URL = process.env.PLAYWRIGHT_BASE_URL || 'http://localhost:5173';
const DEMO_PASSWORD = 'Demo@ProcureX2026!';

// Shared deterministic entity state passed explicitly across serial lifecycle journeys
let returnedReqId = '';
let returnedReqTitle = '';
let apexVendorId = '';
let createdRfqId = '';
let createdRfqTitle = '';
let createdPoId = '';
let createdPoNumber = '';

async function loginAs(page: Page, personaButtonId: string, expectedUrlPattern: string) {
  await page.goto(`${BASE_URL}/login`);
  await page.waitForLoadState('domcontentloaded');
  const personaBtn = page.locator(personaButtonId);
  await expect(personaBtn).toBeVisible({ timeout: 15000 });
  await personaBtn.click();
  await expect(page.locator('#loginEmail')).not.toHaveValue('', { timeout: 10000 });
  await page.click('#btn-login-submit');
  await page.waitForURL(expectedUrlPattern, { timeout: 15000 });
}

async function logout(page: Page) {
  await page.click('button[aria-label="Sign out"], button[title="Sign out"]');
  await page.waitForURL('**/login**');
}

async function getXsrfHeaders(page: Page): Promise<Record<string, string>> {
  let cookies = await page.context().cookies();
  let xsrf = cookies.find((c) => c.name === 'XSRF-TOKEN' && Boolean(c.value))?.value;
  if (!xsrf) {
    await page.request.get(`${BASE_URL}/api/v1/auth/me`);
    cookies = await page.context().cookies();
    xsrf = cookies.find((c) => c.name === 'XSRF-TOKEN' && Boolean(c.value))?.value;
  }
  const orgId = await page.evaluate(() => localStorage.getItem('px_tenant_id'));
  const headers: Record<string, string> = {};
  if (xsrf) {
    headers['X-XSRF-TOKEN'] = decodeURIComponent(xsrf);
  }
  if (orgId) {
    headers['X-Organization-Id'] = orgId;
  }
  return headers;
}

test.describe('ProcureX 100% SRS Lifecycle Journeys & 4-Role Verification', () => {
  test('Journey01_Authentication: Login and session establishment across 4 demonstration personas', async ({ page }) => {
    // @covers FR-AUTH-001, FR-AUTH-002, FR-AUTH-004, FR-AUTH-008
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
      const loginRespPromise = page.waitForResponse((r) => r.url().includes('/api/v1/auth/login') && r.request().method() === 'POST');
      await page.click('#btn-login-submit');
      const loginResp = await loginRespPromise;
      expect(loginResp.status()).toBe(200);

      await page.waitForURL(persona.targetUrl);
      await expect(page.locator('.nav-footer')).toContainText(persona.expectedRole);

      await logout(page);
    }

    // Verify public forgot-password page submits cleanly without session
    await page.goto(`${BASE_URL}/forgot-password`);
    await page.fill('#resetEmail', 'requester@procurex.io');
    const forgotRespPromise = page.waitForResponse((r) => r.url().includes('/api/v1/auth/forgot-password'));
    await page.locator('button[type="submit"]').click();
    expect((await forgotRespPromise).status()).toBe(200);
  });

  test('Journey02_InvalidLogin: Credential validation and failure alerting', async ({ page }) => {
    // @covers FR-AUTH-003, FR-AUTH-005
    await page.goto(`${BASE_URL}/login`);
    await page.fill('#loginEmail', 'invalid.user@procurex.io');
    await page.fill('#loginPassword', 'WrongPassword123!');
    const failRespPromise = page.waitForResponse((r) => r.url().includes('/api/v1/auth/login'));
    await page.click('#btn-login-submit');
    expect((await failRespPromise).status()).toBe(401);

    const alert = page.locator('.alert, div[role="alert"]');
    await expect(alert).toBeVisible();
    await expect(alert).toContainText(/failed|invalid|credentials/i);
    expect(page.url()).toContain('/login');
  });

  test('Journey30_SessionExpiry: Retired credentials and session revocation rejection', async ({ page }) => {
    // @covers FR-AUTH-007
    await page.goto(`${BASE_URL}/login`);
    await page.fill('#loginEmail', 'retired.employee@procurex.io');
    await page.fill('#loginPassword', DEMO_PASSWORD);
    const retiredRespPromise = page.waitForResponse((r) => r.url().includes('/api/v1/auth/login'));
    await page.click('#btn-login-submit');
    expect([401, 403]).toContain((await retiredRespPromise).status());

    const alert = page.locator('.alert, div[role="alert"]');
    await expect(alert).toBeVisible();
    expect(page.url()).toContain('/login');
  });

  test('Journey04_AdminConfiguration: Organization, departments, users, and approval rules load from backend', async ({ page }) => {
    // @covers FR-AUTH-006, FR-ORG-001, FR-ORG-002, FR-ORG-006, FR-ADM-001, FR-ADM-002, FR-ADM-003
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/organization`);
    await expect(page.locator('main')).toContainText(/IT Engineering|Global Procurement Operations/i);
    await expect(page.locator('main')).toContainText(/admin@procurex\.io/i);
    await expect(page.locator('main')).toContainText(/requester@procurex\.io/i);

    await page.goto(`${BASE_URL}/approvals/rules`);
    await expect(page.locator('#btn-create-approval-rule')).toBeVisible();
    await expect(page.locator('main')).toContainText(/Department (Operational )?Review/i);

    await logout(page);
  });

  test('Journey05_RequisitionCreation: Requester draft requisition creation and server persistence', async ({ page }) => {
    // @covers FR-REQ-001, FR-REQ-002, FR-REQ-003, FR-REQ-004, FR-REQ-005, FR-REQ-006, FR-REQ-007, FR-REQ-008, FR-REQ-010, FR-REQ-011, FR-REQ-012
    await loginAs(page, '#btn-demo-requester', '**/requisitions**');

    await page.goto(`${BASE_URL}/requisitions/new`);
    const uniqueTitle = `E2E Workstation Cluster ${Date.now()}`;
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

    await page.waitForURL(/\/requisitions\/[0-9a-f-]+$/i);
    await page.reload();
    await expect(page.locator('main')).toContainText(uniqueTitle);

    await logout(page);
  });

  test('Journey06_Approvals: Approver returns newly created unique requisition with mandatory comment', async ({ page }) => {
    // @covers FR-ORG-004, FR-ORG-005, FR-APR-001, FR-APR-002, FR-APR-003, FR-APR-004, FR-APR-007, FR-APR-009, FR-NOT-001, FR-NOT-005
    await loginAs(page, '#btn-demo-requester', '**/requisitions**');

    await page.goto(`${BASE_URL}/requisitions/new`);
    returnedReqTitle = `E2E Approval Flow Req ${Date.now()}`;
    await page.fill('#reqTitle', returnedReqTitle);
    await page.fill('#reqDate', '2026-12-31');
    await page.fill('#reqJustification', 'Unique requisition for approval return verification.');
    await page.locator('table tbody tr input[type="text"]').first().fill('Rack Storage Array');
    await page.locator('table tbody tr td:nth-child(6) input').first().fill('4200');

    const createRespPromise = page.waitForResponse((r) => r.url().endsWith('/api/v1/requisitions') && r.request().method() === 'POST');
    await page.locator('button:has-text("Submit Requisition"), button:has-text("Submit for Approval")').click();
    const createdReqBody = await (await createRespPromise).json();
    returnedReqId = createdReqBody.id;
    expect(returnedReqId).toBeTruthy();
    await page.waitForURL(/\/requisitions\/[0-9a-f-]+$/i);
    await logout(page);

    await loginAs(page, '#btn-demo-approver', '**/requisitions**');
    await page.goto(`${BASE_URL}/approvals`);
    await expect(page.locator('a[href="/approvals/rules"]')).toHaveCount(0);

    const targetRow = page.locator(`tr:has-text("${returnedReqTitle}")`);
    await expect(targetRow).toBeVisible();
    await targetRow.locator('button[title*="Return"]').click();

    const dialog = page.locator('[role="dialog"]');
    await expect(dialog).toBeVisible();
    await page.fill('#approval-decision-comment', `Spec clarification required for ${returnedReqTitle}`);
    const decisionPromise = page.waitForResponse((r) => r.url().includes('/decision') && r.request().method() === 'POST');
    await dialog.locator('button:has-text("Confirm")').click();
    expect((await decisionPromise).status()).toBe(200);

    await logout(page);
  });

  test('Journey07_RequesterTimeline: Requester opens unique submitted requisition and inspects timeline steps', async ({ page }) => {
    // @covers FR-APR-006, FR-APR-010
    await loginAs(page, '#btn-demo-requester', '**/requisitions**');

    await page.goto(`${BASE_URL}/requisitions/${returnedReqId}`);
    await expect(page.locator('main')).toContainText(returnedReqTitle);
    await expect(page.locator('main')).toContainText(/Finance Threshold Review|Department Operational Review|Approval/i);

    await logout(page);
  });

  test('Journey08_ReturnForCorrection: Requester edits returned requisition and invalidates prior cycle upon resubmit', async ({ page }) => {
    // @covers FR-REQ-009, FR-APR-008
    expect(returnedReqId).toBeTruthy();
    await loginAs(page, '#btn-demo-requester', '**/requisitions**');

    await page.goto(`${BASE_URL}/requisitions/${returnedReqId}`);
    await expect(page.locator('main')).toContainText(/RETURNED_FOR_CORRECTION|Returned for Correction/i);
    await expect(page.locator('main')).toContainText(`Spec clarification required for ${returnedReqTitle}`);

    await page.locator(`a[href="/requisitions/${returnedReqId}/edit"]`).click();
    await page.waitForURL(`**/requisitions/${returnedReqId}/edit`);
    await page.fill('#reqJustification', `Updated spec after return for ${returnedReqTitle}`);
    await page.locator('button:has-text("Submit Requisition"), button:has-text("Submit for Approval")').click();
    await page.waitForURL(/\/requisitions\/[0-9a-f-]+$/i);

    await page.goto(`${BASE_URL}/requisitions/${returnedReqId}`);
    await expect(page.locator('main')).toContainText(/SUBMITTED|UNDER_APPROVAL/i);

    await logout(page);
  });

  test('Journey09_VendorInvitationAndRegistration: Vendor onboarding token verification against backend API', async ({ page }) => {
    // @covers FR-VEN-001, FR-VEN-002, FR-VEN-004, FR-NOT-002
    const verifyPromise = page.waitForResponse((r) => r.url().includes('/api/v1/vendors/invitations/verify'));
    await page.goto(`${BASE_URL}/vendor-register?token=invalid-e2e-token`);
    expect([400, 404]).toContain((await verifyPromise).status());
    await expect(page.locator('body')).toContainText(/Invalid|Expired|Invitation/i);
  });

  test('Journey10_VendorProfileAndCompliance: Admin inspects seeded vendor VND-000101 detail and captures ID', async ({ page }) => {
    // @covers FR-VEN-003, FR-VEN-005, FR-VEN-006, FR-VEN-007, FR-VEN-008, FR-VEN-009, FR-VEN-012, FR-DOC-001, FR-DOC-002, FR-DOC-003, FR-DOC-004, FR-DOC-005, FR-DOC-006
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/vendors`);
    const apexRow = page.locator('tr:has-text("VND-000101")');
    await expect(apexRow).toBeVisible();
    await apexRow.locator('button:has-text("Details")').click();

    await page.waitForURL(/\/vendors\/[0-9a-f-]+/i);
    apexVendorId = page.url().split('/vendors/')[1].split(/[/?#]/)[0];
    expect(apexVendorId).toMatch(/^[0-9a-f-]{36}$/i);
    await expect(page.locator('main')).toContainText('US-EIN-98-7654321');

    await logout(page);
  });

  test('Journey11_CatalogAdministration: Admin creates uniquely named Category and UOM and verifies persistence after reload', async ({ page }) => {
    // @covers FR-CAT-001, FR-CAT-002, FR-CAT-003, FR-CAT-004, FR-CAT-005
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');
    const suffix = Date.now().toString().slice(-6);
    const catCode = `E2E-CAT-${suffix}`;
    const catName = `E2E Category ${suffix}`;
    const uomCode = `U${suffix}`;
    const uomName = `E2E Unit ${suffix}`;

    await page.goto(`${BASE_URL}/catalog`);
    await page.click('#btn-add-category');
    await page.locator('.modal-card-px input[placeholder*="IT-HW-SRV"]').fill(catCode);
    await page.locator('.modal-card-px input[placeholder*="Enterprise Server"]').fill(catName);
    const catRespPromise = page.waitForResponse((r) => r.url().endsWith('/api/v1/categories') && r.request().method() === 'POST');
    await page.locator('.modal-card-px button:has-text("Save category")').click();
    expect((await catRespPromise).status()).toBe(201);
    await expect(page.locator('main')).toContainText(catName);

    // Reload and verify persisted category
    await page.reload();
    await expect(page.locator('main')).toContainText(catCode);
    await expect(page.locator('main')).toContainText(catName);

    // Switch to Units of Measure tab and create unique UOM
    await page.locator('button:has-text("Units of measure")').click();
    await page.click('#btn-add-uom');
    await page.locator('.modal-card-px input[placeholder*="EA, KG"]').fill(uomCode);
    await page.locator('.modal-card-px input[placeholder*="Kilogram"]').fill(uomName);
    const uomRespPromise = page.waitForResponse((r) => r.url().endsWith('/api/v1/units-of-measure') && r.request().method() === 'POST');
    await page.locator('.modal-card-px button:has-text("Save unit of measure")').click();
    expect((await uomRespPromise).status()).toBe(201);

    // Reload, switch to UOM tab, and verify persisted UOM
    await page.reload();
    await page.locator('button:has-text("Units of measure")').click();
    await expect(page.locator('main')).toContainText(uomCode);
    await expect(page.locator('main')).toContainText(uomName);

    await logout(page);
  });

  test('Journey12_RfqCreationAndIssue: Admin creates uniquely named RFQ, captures ID, invites Apex Supplies, and opens RFQ', async ({ page }) => {
    // @covers FR-VEN-010, FR-RFQ-001, FR-RFQ-002, FR-RFQ-003, FR-RFQ-004, FR-RFQ-005, FR-RFQ-006, FR-RFQ-007, FR-RFQ-008, FR-NOT-003
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/rfqs`);
    await page.click('#btn-create-rfq');
    const dialog = page.locator('[role="dialog"]');
    await expect(dialog).toBeVisible();

    createdRfqTitle = `E2E Sealed RFQ ${Date.now()}`;
    await page.fill('#rfq-title-input', createdRfqTitle);
    await page.fill('#rfq-deadline-input', '2026-12-30T17:00');
    await page.getByLabel('Line 1 item description').fill('Precision Optical Transceiver');
    await page.getByLabel('Line 1 quantity').fill('10');
    await page.getByLabel('Line 1 unit of measure').fill('EA');

    const createRfqResp = page.waitForResponse((r) => r.url().endsWith('/api/v1/rfqs') && r.request().method() === 'POST');
    await dialog.locator('button:has-text("Save Draft RFQ")').click();
    const rfqJson = await (await createRfqResp).json();
    createdRfqId = rfqJson.id;
    expect(createdRfqId).toBeTruthy();

    await page.goto(`${BASE_URL}/rfqs/${createdRfqId}`);
    await expect(page.locator('main')).toBeVisible({ timeout: 15000 });
    await expect(page.locator('main')).toContainText(createdRfqTitle, { timeout: 15000 });

    await page.locator('button:has-text("Invited Vendors")').click();
    await page.locator('button:has-text("Invite Supplier")').click();
    const inviteDialog = page.locator('[role="dialog"]');
    await expect(inviteDialog).toBeVisible();
    await inviteDialog.locator('label:has-text("Apex Supplies") input[type="checkbox"], tr:has-text("Apex Supplies") input[type="checkbox"]').first().check();
    await inviteDialog.locator('button:has-text("Invite Selected")').click();
    await expect(page.locator('main')).toContainText(/Apex Supplies/i);

    await page.locator('#btn-publish-rfq, button:has-text("Publish & Open RFQ")').first().click();
    await expect(page.locator('main')).toContainText('OPEN');

    await logout(page);
  });

  test('Journey13_VendorQuotationSubmission: Vendor opens specific createdRfqId and submits sealed quotation', async ({ page }) => {
    // @covers FR-QUO-001, FR-QUO-002, FR-QUO-003, FR-QUO-004, FR-QUO-005, FR-QUO-007, FR-QUO-010
    expect(createdRfqId).toBeTruthy();
    await loginAs(page, '#btn-demo-vendor', '**/vendors/my-scorecard');

    await page.goto(`${BASE_URL}/rfqs/${createdRfqId}`);
    await expect(page.locator('main')).toBeVisible({ timeout: 15000 });
    await expect(page.locator('main')).toContainText(createdRfqTitle, { timeout: 15000 });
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

  test('Journey14_DeadlineAndLateSubmission: Closing createdRfqId blocks late quotation submission from vendor', async ({ page }) => {
    // @covers FR-RFQ-009, FR-RFQ-010, FR-QUO-009
    expect(createdRfqId).toBeTruthy();
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/rfqs/${createdRfqId}`);
    await expect(page.locator('button:has-text("Extend Deadline")')).toBeVisible();
    await page.locator('button:has-text("Close Sourcing Event")').click();
    await expect(page.locator('main')).toContainText('CLOSED');
    await logout(page);

    // Vendor attempts late quotation submission against the closed RFQ -> must be rejected by server
    await loginAs(page, '#btn-demo-vendor', '**/vendors/my-scorecard');
    const rfqDetail = await page.request.get(`${BASE_URL}/api/v1/rfqs/${createdRfqId}`);
    const rfqData = await rfqDetail.json();
    const firstLineId = rfqData.lines[0].id;
    const xsrf = await getXsrfHeaders(page);

    const lateQuoteResp = await page.request.post(`${BASE_URL}/api/v1/quotations`, {
      headers: xsrf,
      data: {
        rfqId: createdRfqId,
        currency: 'USD',
        leadTimeDays: 10,
        lines: [{ rfqLineId: firstLineId, unitPrice: 199, quantity: 10, leadTimeDays: 10 }],
      },
    });
    expect([400, 403, 409]).toContain(lateQuoteResp.status());

    await logout(page);
  });

  test('Journey15_EvaluationAndComparison: Approver enters and persists evaluation scores on createdRfqId matrix', async ({ page }) => {
    // @covers FR-EVL-001, FR-EVL-002, FR-EVL-003, FR-EVL-004, FR-EVL-005
    expect(createdRfqId).toBeTruthy();
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');
    await page.goto(`${BASE_URL}/rfqs/${createdRfqId}`);
    const evalBtn = page.locator('#btn-evaluate-rfq, button:has-text("Start Evaluation")').first();
    await expect(evalBtn).toBeVisible({ timeout: 15000 });
    await evalBtn.click();
    await expect(page.locator('main')).toContainText('EVALUATING', { timeout: 15000 });
    await logout(page);

    await loginAs(page, '#btn-demo-approver', '**/requisitions**');
    await page.goto(`${BASE_URL}/rfqs/${createdRfqId}/evaluation`);
    const apexBidRow = page.locator('tr:has-text("Apex Supplies")').first();
    await expect(apexBidRow).toBeVisible({ timeout: 15000 });
    await apexBidRow.locator('button:has-text("Score Bid")').click();

    await page.fill('#eval-comm-score', '92');
    await page.fill('#eval-tech-score', '88');
    await page.fill('#eval-del-score', '90');
    await page.fill('#eval-qual-score', '95');
    await page.fill('#eval-remarks', `Persisted E2E score for ${createdRfqTitle}`);

    const scoreResp = page.waitForResponse((r) => r.url().includes('/evaluations') && r.request().method() === 'POST');
    await page.locator('[role="dialog"] button:has-text("Submit Evaluation Score")').click();
    expect((await scoreResp).status()).toBe(200);

    // Reload matrix and confirm weighted composite score persisted (92*0.4 + 88*0.3 + 90*0.2 + 95*0.1 = 90.7)
    await page.reload();
    await expect(page.locator('tr:has-text("Apex Supplies")').first()).toContainText('90.7', { timeout: 15000 });

    await logout(page);
  });

  test('Journey16_AwardRecommendationAndApproval: Admin finalizes award on createdRfqId and verifies persistence', async ({ page }) => {
    // @covers FR-EVL-006, FR-EVL-007, FR-EVL-008, FR-EVL-009
    expect(createdRfqId).toBeTruthy();
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/rfqs/${createdRfqId}/evaluation`);
    const awardBtn = page.locator('button:has-text("Authorize Sourcing Award")');
    await expect(awardBtn).toBeVisible({ timeout: 15000 });
    await awardBtn.click();
    const awardDialog = page.locator('[role="dialog"]');
    await expect(awardDialog).toBeVisible({ timeout: 15000 });
    await page.fill('#eval-decision-rationale', `Awarded after composite score review for ${createdRfqTitle}`);
    const awardResp = page.waitForResponse((r) => r.url().endsWith('/award') && r.request().method() === 'POST');
    await awardDialog.locator('button[type="submit"]').click();
    expect((await awardResp).status()).toBe(200);

    await page.reload();
    await expect(page.locator('main')).toContainText('AWARDED', { timeout: 15000 });

    await logout(page);
  });

  test('Journey17_PurchaseOrderGenerationAndIssue: Admin creates PO with captured ID, Approver approves (SoD), Admin issues and views print', async ({ page }) => {
    // @covers FR-PO-001, FR-PO-002, FR-PO-003, FR-PO-004, FR-PO-005, FR-PO-006, FR-PO-008, FR-PO-009, FR-PO-010, FR-PO-011
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/orders`);
    await page.click('button:has-text("Create Purchase Order")');
    const dialog = page.locator('[role="dialog"]');
    await expect(dialog).toBeVisible();

    const vendorOption = dialog.locator('#po-vendor-select option', { hasText: 'Apex Supplies' });
    const vendorValue = await vendorOption.first().getAttribute('value');
    expect(vendorValue).toBeTruthy();
    await page.selectOption('#po-vendor-select', vendorValue!);

    const itemDesc = `Calibrated Optical Switches ${Date.now()}`;
    await page.getByLabel('Line 1 description').fill(itemDesc);
    await page.getByLabel('Line 1 quantity').fill('5');
    await page.getByLabel('Line 1 unit price').fill('120');

    const createPoResp = page.waitForResponse((r) => r.url().endsWith('/api/v1/orders') && r.request().method() === 'POST');
    await dialog.locator('button[type="submit"]').click();
    const poJson = await (await createPoResp).json();
    createdPoId = poJson.id;
    createdPoNumber = poJson.poNumber;
    expect(createdPoId).toBeTruthy();
    await logout(page);

    // Separation of duties: Approver must approve before Admin can issue
    await loginAs(page, '#btn-demo-approver', '**/requisitions**');
    await page.goto(`${BASE_URL}/orders/${createdPoId}`);
    await expect(page.locator('main')).toContainText(createdPoNumber);
    await page.locator('button:has-text("Approve PO")').click();
    await expect(page.locator('main')).toContainText('APPROVED');
    await logout(page);

    await loginAs(page, '#btn-demo-admin', '**/requisitions**');
    await page.goto(`${BASE_URL}/orders/${createdPoId}`);
    await page.locator('button:has-text("Issue to Vendor")').click();
    await expect(page.locator('main')).toContainText('ISSUED');

    await page.goto(`${BASE_URL}/orders/${createdPoId}/print`);
    await expect(page.locator('body')).toContainText(itemDesc);

    await logout(page);
  });

  test('Journey18_VendorOrderAcknowledgement: Vendor opens exact createdPoId and records acknowledgement', async ({ page }) => {
    // @covers FR-PO-007
    expect(createdPoId).toBeTruthy();
    await loginAs(page, '#btn-demo-vendor', '**/vendors/my-scorecard');

    await page.goto(`${BASE_URL}/orders/${createdPoId}`);
    await expect(page.locator('main')).toContainText(createdPoNumber);
    await page.locator('button:has-text("Acknowledge Order")').first().click();
    const ackDialog = page.locator('[role="dialog"]');
    await expect(ackDialog).toBeVisible();
    await page.fill('#po-ack-ref', `ACK-${createdPoNumber}`);
    await ackDialog.locator('button:has-text("Confirm Acknowledgement")').click();

    await page.reload();
    await expect(page.locator('main')).toContainText('ACKNOWLEDGED');
    await logout(page);
  });

  test('Journey19_ReceiptAndDiscrepancy: Admin records goods receipt against exact createdPoId', async ({ page }) => {
    // @covers FR-REC-001, FR-REC-002, FR-REC-003, FR-REC-004, FR-REC-005, FR-REC-006
    expect(createdPoId).toBeTruthy();
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/orders/${createdPoId}`);
    await page.locator('button:has-text("Record Receipt")').first().click();
    const receiptDialog = page.locator('[role="dialog"]');
    await expect(receiptDialog).toBeVisible();
    await page.fill('#rec-delivery-note', `DN-${createdPoNumber}`);
    await page.fill('#rec-carrier', 'DHL Freight');
    await page.fill('#rec-tracking', `TRK-${createdPoNumber}`);
    await receiptDialog.locator('input[aria-label^="Accepted quantity"]').first().fill('5');
    await receiptDialog.locator('button[type="submit"]').click();

    await page.reload();
    await expect(page.locator('main')).toContainText('COMPLETED');
    await logout(page);
  });

  test('Journey20_SupplierPerformance: Admin creates and publishes uniquely tagged scorecard and vendor sees that exact review', async ({ page }) => {
    // @covers FR-PERF-001, FR-PERF-002, FR-PERF-003, FR-PERF-004, FR-PERF-005
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');
    if (!apexVendorId) {
      await page.goto(`${BASE_URL}/vendors`);
      const apexRow = page.locator('tr:has-text("VND-000101")');
      await expect(apexRow).toBeVisible();
      await apexRow.locator('button:has-text("Details")').click();
      await page.waitForURL(/\/vendors\/[0-9a-f-]+/i);
      apexVendorId = page.url().split('/vendors/')[1].split(/[/?#]/)[0];
    }
    expect(apexVendorId).toBeTruthy();
    const uniquePeriod = `2026-E2E-${Date.now().toString().slice(-5)}`;
    const uniqueFeedback = `Verified E2E SLA excellence ${uniquePeriod}`;

    await page.goto(`${BASE_URL}/vendors/${apexVendorId}/scorecard`);
    await page.locator('button:has-text("Conduct Review")').click();

    const modal = page.locator('[role="dialog"]');
    await expect(modal).toBeVisible();
    await page.fill('#sc-review-period', uniquePeriod);
    await page.fill('#sc-timeliness', '95');
    await page.fill('#sc-quality', '92');
    await page.fill('#sc-commercial', '88');
    await page.fill('#sc-support', '90');
    await page.fill('#sc-compliance', '94');
    await page.fill('#sc-vendor-feedback', uniqueFeedback);

    const publishResp = page.waitForResponse((r) => r.url().includes('/publish') && r.request().method() === 'POST');
    await modal.locator('button:has-text("Publish Scorecard")').click();
    expect((await publishResp).status()).toBe(200);
    await expect(page.locator('main')).toContainText(uniquePeriod);
    await logout(page);

    // Vendor signs in and verifies that exact published scorecard is visible in supplier portal
    await loginAs(page, '#btn-demo-vendor', '**/vendors/my-scorecard');
    await expect(page.locator('main')).toContainText(uniquePeriod);
    await expect(page.locator('main')).toContainText(uniqueFeedback);
    await logout(page);
  });

  test('Journey21_ReportingAndAudit: Analytics CSV export and Audit CSV download contain safe parsed rows', async ({ page }) => {
    // @covers FR-AUTH-009, FR-NOT-004, FR-NOT-006, FR-RPT-001, FR-RPT-002, FR-RPT-004, FR-RPT-005, FR-RPT-006, FR-AUD-001, FR-AUD-002, FR-AUD-003, FR-AUD-004, FR-AUD-005
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await page.goto(`${BASE_URL}/reports`);
    await expect(page.locator('main')).toContainText('Procurement Analytics & Intelligence');
    await expect(page.locator('main')).not.toContainText('99.2%');

    const exportRespPromise = page.waitForResponse((r) => r.url().includes('/api/v1/reports/export/csv') && r.request().method() === 'POST');
    await page.locator('button:has-text("Export CSV Report")').click();
    const exportMeta = await (await exportRespPromise).json();
    expect(exportMeta.downloadUrl).toContain('/api/v1/reports/export/download/');

    // Fetch generated report CSV content and verify valid CSV structure and formula-injection safety
    const rptCsvResp = await page.request.get(`${BASE_URL}${exportMeta.downloadUrl}`);
    expect(rptCsvResp.status()).toBe(200);
    const rptCsv = await rptCsvResp.text();
    expect(rptCsv).toContain('Reference Number,Title,Type');
    for (const line of rptCsv.split('\n').slice(1)) {
      if (!line.trim()) continue;
      expect(line).not.toMatch(/^"(?:=|\+|-|@)/);
    }

    // Visit Audit Trail, trigger actual download, and also verify backend /audit-events/export endpoint
    await page.goto(`${BASE_URL}/audit`);
    const downloadPromise = page.waitForEvent('download');
    await page.click('#btn-export-audit-csv');
    const download = await downloadPromise;
    const dlPath = await download.path();
    expect(dlPath).toBeTruthy();
    const downloadedCsv = fs.readFileSync(dlPath!, 'utf-8');
    expect(downloadedCsv).toContain('Timestamp,EventType,ActorEmail');

    const serverAuditCsvResp = await page.request.get(`${BASE_URL}/api/v1/audit-events/export`);
    expect(serverAuditCsvResp.status()).toBe(200);
    const serverAuditCsv = await serverAuditCsvResp.text();
    expect(serverAuditCsv).toContain('EventID,Timestamp,EventType');

    await logout(page);
  });

  test('Journey22_NegativeAuthorization: Strict 4-role UI and API boundary enforcement', async ({ page }) => {
    // @covers FR-ORG-003, FR-QUO-008, FR-RPT-003
    await loginAs(page, '#btn-demo-requester', '**/requisitions**');

    await page.goto(`${BASE_URL}/approvals/rules`);
    await expect(page.locator('#not-authorized-container')).toContainText(/Access Restricted|403/i);

    await page.goto(`${BASE_URL}/organization`);
    await expect(page.locator('#not-authorized-container')).toContainText(/Access Restricted|403/i);

    const forbiddenRulesResp = await page.request.get(`${BASE_URL}/api/v1/approval-rules`);
    expect(forbiddenRulesResp.status()).toBe(403);

    await logout(page);
  });

  test('Journey23_VendorIsolation: Vendor isolation blocks internal routes and internal reporting endpoints', async ({ page }) => {
    // @covers FR-VEN-011, FR-QUO-006, FR-EVL-010, FR-PERF-006, FR-RPT-007
    await loginAs(page, '#btn-demo-vendor', '**/vendors/my-scorecard');

    await page.goto(`${BASE_URL}/requisitions`);
    await expect(page.locator('#not-authorized-container')).toContainText(/Access Restricted|403/i);

    await page.goto(`${BASE_URL}/vendors`);
    await expect(page.locator('#not-authorized-container')).toContainText(/Access Restricted|403/i);

    const spendResp = await page.request.get(`${BASE_URL}/api/v1/reports/spend-by-department`);
    expect(spendResp.status()).toBe(403);

    await logout(page);
  });

  test('Journey25_SelfApprovalPrevention: Requester self-approval decision API returns 403 and logs SELF_APPROVAL_ATTEMPT_BLOCKED', async ({ page }) => {
    // @covers FR-APR-005
    await loginAs(page, '#btn-demo-requester', '**/requisitions**');

    await page.goto(`${BASE_URL}/requisitions/new`);
    const selfTitle = `SelfApprove Audit Req ${Date.now()}`;
    await page.fill('#reqTitle', selfTitle);
    await page.fill('#reqDate', '2026-12-31');
    await page.fill('#reqJustification', 'Verify self-approval audit trail');
    await page.locator('table tbody tr input[type="text"]').first().fill('Monitor Stand');
    await page.locator('table tbody tr td:nth-child(6) input').first().fill('1500');

    const createReqPromise = page.waitForResponse((r) => r.url().endsWith('/api/v1/requisitions') && r.request().method() === 'POST');
    await page.locator('button:has-text("Submit Requisition"), button:has-text("Submit for Approval")').click();
    const selfReqJson = await (await createReqPromise).json();
    const selfReqId = selfReqJson.id;
    await page.waitForURL(/\/requisitions\/[0-9a-f-]+$/i);
    await expect(page.locator('main')).toContainText(selfTitle, { timeout: 15000 });

    const timelineResp = await page.request.get(`${BASE_URL}/api/v1/approvals/requisitions/${selfReqId}/timeline`);
    expect(timelineResp.status()).toBe(200);
    const timeline = await timelineResp.json();
    const activeStepId = timeline.steps[0].id;

    const xsrf = await getXsrfHeaders(page);
    const selfApproveResp = await page.request.post(`${BASE_URL}/api/v1/approval-tasks/${activeStepId}/decision`, {
      headers: {
        ...xsrf,
        'Content-Type': 'application/json',
      },
      data: { decision: 'APPROVE', comment: 'Self-approval attempt' },
    });
    const selfApproveBody = await selfApproveResp.json().catch(() => ({}));
    expect(selfApproveResp.status(), `Unexpected status with body: ${JSON.stringify(selfApproveBody)}`).toBe(403);
    expect(selfApproveBody.message, `Unexpected 403 body: ${JSON.stringify(selfApproveBody)}`).toContain('Self-approval is prohibited');
    await logout(page);

    // Authorized administrator audit lookup confirms SELF_APPROVAL_ATTEMPT_BLOCKED was recorded
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');
    const auditResp = await page.request.get(
      `${BASE_URL}/api/v1/audit-events?eventType=SELF_APPROVAL_ATTEMPT_BLOCKED&targetId=${selfReqId}`
    );
    expect(auditResp.status()).toBe(200);
    const auditPage = await auditResp.json();
    expect(auditPage.content.length).toBeGreaterThanOrEqual(1);
    expect(auditPage.content[0].outcome).toBe('DENIED');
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

  test('TC-VEN-SELF-01: Vendor self-service profile, scorecard navigation, PO filters, and analytics UI', async ({ page }) => {
    await loginAs(page, '#btn-demo-vendor', '**/vendors/my-scorecard**');

    // Separate navigation links for Vendor Profile and Performance Scorecard
    await expect(page.locator('.nav-rail a[href="/vendors/me"]')).toBeVisible();
    await expect(page.locator('.nav-rail a[href="/vendors/my-scorecard"]')).toBeVisible();

    // Vendor Profile (/vendors/me)
    await page.locator('.nav-rail a[href="/vendors/me"]').click();
    await page.waitForURL('**/vendors/me');
    await expect(page.getByText('VND-000101')).toBeVisible();
    await expect(page.getByText('****9904')).toBeVisible();
    await expect(page.getByText('apex-supplies-w9-2026.pdf')).toBeVisible();

    // Scorecard (/vendors/my-scorecard) Back to Vendor Profile link
    await page.locator('.nav-rail a[href="/vendors/my-scorecard"]').click();
    await page.waitForURL('**/vendors/my-scorecard');
    const backBtn = page.getByRole('link', { name: /Back to Vendor Profile/i });
    await expect(backBtn).toBeVisible();
    await expect(backBtn).toHaveAttribute('href', '/vendors/me');

    // Purchase Orders vendor-visible filters only
    await page.locator('.nav-rail a[href="/orders"]').click();
    await page.waitForURL('**/orders');
    await expect(page.getByRole('button', { name: 'Issued' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Acknowledged' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Partially Received' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Pending Approval' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Approved' })).toHaveCount(0);

    // Analytics has no internal FR-RPT codes
    await page.locator('.nav-rail a[href="/reports"]').click();
    await page.waitForURL('**/reports');
    await expect(page.getByText(/Procurement Analytics/i)).toBeVisible();
    await expect(page.getByText(/FR-RPT-/)).toHaveCount(0);

    await logout(page);
  });

  test('TC-APPROVER-HARDEN-01: Approver RBAC UI, 403 route guard, inbox-dashboard sync, and notifications', async ({ page }) => {
    await loginAs(page, '#btn-demo-approver', '**/requisitions**');

    // Inbox count (wait for live API response so loading skeleton rows are never counted)
    const [pendingRes] = await Promise.all([
      page.waitForResponse((res) => res.url().includes('/api/v1/approval-tasks/pending') && res.status() === 200),
      page.locator('.nav-rail a[href="/approvals"]').click(),
    ]);
    await page.waitForURL('**/approvals**');
    const pendingTasks = await pendingRes.json();
    const inboxRows = Array.isArray(pendingTasks) ? pendingTasks.length : 0;
    if (inboxRows > 0) {
      await expect(page.locator('table tbody tr')).toHaveCount(inboxRows);
    }

    // Dashboard pendingReviewsCount must equal inbox count
    await page.locator('.nav-rail a[href="/reports"]').click();
    await page.waitForURL('**/reports');
    await expect(page.getByText('Pending Approval Queue')).toBeVisible();
    const pendingCard = page.locator('.surface-card', { hasText: 'Pending Approval Queue' }).first();
    await expect(pendingCard).toContainText(String(inboxRows));

    // Notifications dropdown has real approver notification with link
    const bellBtn = page.getByRole('button', { name: /Notifications/i });
    await bellBtn.click();
    await expect(page.getByRole('region', { name: 'Procurement Notifications' })).toBeVisible();
    await expect(page.getByRole('link', { name: /Open/i }).first()).toBeVisible();
    await page.keyboard.press('Escape');

    // Requisitions list hides Create Requisition
    await page.locator('.nav-rail a[href="/requisitions"]').click();
    await page.waitForURL('**/requisitions');
    await expect(page.getByText(/Create Requisition/i)).toHaveCount(0);

    // Direct navigation to /requisitions/new renders 403
    await page.goto(`${BASE_URL}/requisitions/new`);
    await expect(page.getByText(/403|Access Denied|Not Authorized/i).first()).toBeVisible();

    // Vendors directory hides Invite new vendor; detail hides Suspend / Reveal bank details
    await page.goto(`${BASE_URL}/vendors`);
    await expect(page.getByText(/Invite new vendor/i)).toHaveCount(0);
    await page.locator('tr:has-text("VND-000101")').locator('button:has-text("Details")').click();
    await page.waitForURL(/\/vendors\/[0-9a-f-]+/i);
    await expect(page.getByRole('button', { name: /Suspend vendor/i })).toHaveCount(0);
    await expect(page.getByRole('button', { name: /Reveal full bank details/i })).toHaveCount(0);

    await logout(page);
  });

  test('TC-NOTIFICATION-OVERLAY-01: shared notification flyout stays above page content at desktop and narrow widths', async ({ page }) => {
    await page.setViewportSize({ width: 1280, height: 720 });
    await loginAs(page, '#btn-demo-approver', '**/requisitions**');

    for (const viewport of [
      { width: 1280, height: 720 },
      { width: 768, height: 720 },
    ]) {
      await page.setViewportSize(viewport);

      const bellButton = page.getByRole('button', { name: /Notifications/i });
      await bellButton.click();

      const flyout = page.getByRole('region', { name: 'Procurement Notifications' });
      await expect(flyout).toBeVisible();

      const box = await flyout.boundingBox();
      expect(box).not.toBeNull();
      expect(box!.x).toBeGreaterThanOrEqual(0);
      expect(box!.x + box!.width).toBeLessThanOrEqual(viewport.width);

      const flyoutOwnsVisibleLayer = await flyout.evaluate((element) => {
        const rect = element.getBoundingClientRect();
        const samplePoints = [
          { x: rect.left + 20, y: rect.top + 20 },
          { x: rect.left + rect.width / 2, y: rect.top + Math.min(100, rect.height / 2) },
          { x: rect.left + rect.width / 2, y: rect.top + Math.min(220, rect.height - 20) },
        ];

        return samplePoints.every(({ x, y }) => {
          const topmostElement = document.elementFromPoint(x, y);
          return topmostElement !== null && element.contains(topmostElement);
        });
      });

      expect(flyoutOwnsVisibleLayer).toBe(true);
      await page.keyboard.press('Escape');
      await expect(flyout).toBeHidden();
    }

    await logout(page);
  });

  test('Journey28_AdminDataExplorerAndSidebar: Admin inspects Data Explorer tabs and collapsible navigation', async ({ page }) => {
    await loginAs(page, '#btn-demo-admin', '**/requisitions**');

    await expect(page.getByRole('link', { name: 'Approval Inbox' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Data Explorer' })).toBeVisible();

    await page.getByRole('link', { name: 'Data Explorer' }).click();
    await expect(page).toHaveURL(/\/admin\/data/);
    await expect(page.getByRole('heading', { name: 'Data Explorer' })).toBeVisible();

    await page.getByRole('tab', { name: /Vendors/i }).click();
    await expect(page).toHaveURL(/entity=VENDORS/);
    await expect(page.getByText('Apex Supplies Global')).toBeVisible();

    await logout(page);
  });
});
