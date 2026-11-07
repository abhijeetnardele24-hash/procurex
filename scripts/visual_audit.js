const path = require('path');
const { chromium } = require(path.join(__dirname, '../apps/web/node_modules/@playwright/test'));
const fs = require('fs');

const outDir = path.join(__dirname, '../docs/screenshots');
if (!fs.existsSync(outDir)) {
  fs.mkdirSync(outDir, { recursive: true });
}

const viewports = [
  { name: 'desktop_1440', width: 1440, height: 900 },
  { name: 'laptop_1280', width: 1280, height: 800 },
  { name: 'tablet_1024', width: 1024, height: 768 },
  { name: 'portrait_768', width: 768, height: 1024 },
  { name: 'mobile_390', width: 390, height: 844 },
  { name: 'mobile_360', width: 360, height: 800 }
];

const roles = [
  { role: 'admin', email: 'admin@procurex.io', path: '/audit-events' },
  { role: 'requester', email: 'requester@procurex.io', path: '/requisitions' },
  { role: 'approver', email: 'approver@procurex.io', path: '/approvals' },
  { role: 'vendor', email: 'vendor@acme.com', path: '/rfqs' }
];

async function runVisualAudit() {
  console.log('Starting Visual & Responsive Audit across 4 roles and 6 viewports...');
  const browser = await chromium.launch({ headless: true });

  for (const r of roles) {
    const context = await browser.newContext({ viewport: viewports[0] });
    const page = await context.newPage();

    console.log(`Logging in as ${r.role} (${r.email})...`);
    await page.goto('http://localhost:5173/login');
    await page.fill('input[type="email"]', r.email);
    await page.fill('input[type="password"]', 'Demo@ProcureX2026!');
    await page.click('button[type="submit"]');

    // Wait for navigation
    await page.waitForTimeout(1000);
    await page.goto(`http://localhost:5173${r.path}`);
    await page.waitForTimeout(600);

    for (const vp of viewports) {
      await page.setViewportSize({ width: vp.width, height: vp.height });
      await page.waitForTimeout(300);
      const filename = path.join(outDir, `${r.role}_${vp.name}.png`);
      await page.screenshot({ path: filename, fullPage: false });
      console.log(`Saved screenshot: ${filename}`);
    }

    await context.close();
  }

  await browser.close();
  console.log('Visual audit complete. All screenshots captured.');
}

runVisualAudit().catch(err => {
  console.error('Audit failed:', err);
  process.exit(1);
});
