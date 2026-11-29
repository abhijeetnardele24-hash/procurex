const fs = require('fs');
const path = require('path');
const { chromium } = require(path.join(__dirname, '../apps/web/node_modules/@playwright/test'));

const htmlContent = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <title>ProcureX Simple Architecture</title>
  <link rel="preconnect" href="https://fonts.googleapis.com">
  <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
  <link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700;800&display=swap" rel="stylesheet">
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body {
      background: #F4EFE6; /* Elegant Warm Cream Beige */
      display: flex;
      justify-content: center;
      align-items: center;
      width: 1600px;
      height: 900px;
      overflow: hidden;
      font-family: 'Inter', -apple-system, BlinkMacSystemFont, sans-serif;
      color: #292524;
      -webkit-font-smoothing: antialiased;
    }

    .card-wrapper {
      width: 1500px;
      height: 820px;
      background: #FAF7F0; /* Soft warm paper */
      border: 1.5px solid #D6CEBF;
      border-radius: 20px;
      padding: 38px 46px;
      display: flex;
      flex-direction: column;
      justify-content: space-between;
      box-shadow: 0 10px 30px rgba(41, 37, 36, 0.05);
    }

    /* HEADER */
    .header {
      display: flex;
      justify-content: space-between;
      align-items: flex-end;
      padding-bottom: 18px;
      border-bottom: 1px solid #D6CEBF;
    }
    .header-main h1 {
      font-size: 26px;
      font-weight: 800;
      color: #1C1917;
      letter-spacing: -0.5px;
    }
    .header-main p {
      font-size: 14px;
      color: #78716C;
      font-weight: 500;
      margin-top: 4px;
    }
    .badge-status {
      font-size: 12px;
      font-weight: 700;
      color: #292524;
      background: #EAE3D2;
      border: 1px solid #CFC5B2;
      padding: 6px 14px;
      border-radius: 8px;
      letter-spacing: 0.2px;
    }

    /* ROLES BAR */
    .roles-section {
      display: flex;
      flex-direction: column;
      gap: 8px;
    }
    .label {
      font-size: 11px;
      font-weight: 700;
      text-transform: uppercase;
      letter-spacing: 1px;
      color: #8C827A;
    }
    .roles-grid {
      display: grid;
      grid-template-columns: repeat(4, 1fr);
      gap: 14px;
    }
    .role-item {
      background: #FFFDF9;
      border: 1px solid #DBD3C5;
      border-radius: 10px;
      padding: 10px 14px;
    }
    .role-name {
      font-size: 13px;
      font-weight: 700;
      color: #1C1917;
      margin-bottom: 2px;
    }
    .role-desc {
      font-size: 11.5px;
      color: #78716C;
      line-height: 1.35;
    }

    /* PIPELINE SECTION */
    .pipeline-section {
      display: flex;
      flex-direction: column;
      gap: 10px;
    }
    .pipeline-row {
      display: grid;
      grid-template-columns: repeat(5, 1fr);
      gap: 20px;
      position: relative;
    }
    .step-card {
      background: #FFFDF9;
      border: 1.5px solid #D1C7B7;
      border-radius: 12px;
      padding: 18px 16px;
      display: flex;
      flex-direction: column;
      justify-content: space-between;
      height: 250px;
      position: relative;
    }
    .step-header {
      display: flex;
      justify-content: space-between;
      align-items: baseline;
      margin-bottom: 8px;
    }
    .step-number {
      font-size: 11px;
      font-weight: 800;
      color: #8C827A;
      letter-spacing: 0.5px;
    }
    .step-role {
      font-size: 10.5px;
      font-weight: 600;
      color: #78716C;
      background: #F2ECE1;
      padding: 2px 6px;
      border-radius: 4px;
    }
    .step-title {
      font-size: 16px;
      font-weight: 750;
      color: #1C1917;
      margin-bottom: 12px;
      letter-spacing: -0.2px;
    }
    .step-points {
      list-style: none;
      display: flex;
      flex-direction: column;
      gap: 6px;
    }
    .step-points li {
      font-size: 12px;
      color: #57534E;
      line-height: 1.4;
      padding-left: 12px;
      position: relative;
    }
    .step-points li::before {
      content: "—";
      position: absolute;
      left: 0;
      color: #A8A29E;
      font-weight: bold;
    }
    .step-status {
      margin-top: 10px;
      background: #F4EFE6;
      border: 1px solid #DCD4C7;
      border-radius: 6px;
      padding: 5px 8px;
      font-size: 10.5px;
      font-weight: 700;
      color: #44403C;
      text-align: center;
    }
    .arrow {
      position: absolute;
      top: 50%;
      right: -15px;
      transform: translateY(-50%);
      font-size: 16px;
      color: #8C827A;
      font-weight: 800;
      z-index: 5;
    }

    /* TECH STACK */
    .stack-section {
      display: flex;
      flex-direction: column;
      gap: 8px;
    }
    .stack-grid {
      display: grid;
      grid-template-columns: repeat(4, 1fr);
      gap: 14px;
    }
    .stack-box {
      background: #FFFDF9;
      border: 1px solid #DBD3C5;
      border-radius: 10px;
      padding: 12px 16px;
    }
    .stack-box h4 {
      font-size: 12.5px;
      font-weight: 750;
      color: #1C1917;
      margin-bottom: 2px;
    }
    .stack-box p {
      font-size: 11.5px;
      color: #78716C;
      line-height: 1.4;
    }

    /* FOOTER */
    .footer {
      display: flex;
      justify-content: space-between;
      align-items: center;
      padding-top: 14px;
      border-top: 1px solid #D6CEBF;
      font-size: 11.5px;
      color: #78716C;
      font-weight: 500;
    }
    .footer-left strong {
      color: #292524;
    }
  </style>
</head>
<body>
  <div class="card-wrapper">
    <!-- HEADER -->
    <div class="header">
      <div class="header-main">
        <h1>ProcureX — Architecture & Procurement Lifecycle</h1>
        <p>Simple, automated enterprise sourcing: from purchase requisition to three-way invoice matching.</p>
      </div>
      <div class="badge-status">
        Production Ready • 100% Verified
      </div>
    </div>

    <!-- 1. ROLES -->
    <div class="roles-section">
      <div class="label">1. Access Control: Four Dedicated Roles</div>
      <div class="roles-grid">
        <div class="role-item">
          <div class="role-name">Requester</div>
          <div class="role-desc">Catalog selection, line-item drafting, real-time budget pre-checks, and delivery inspection.</div>
        </div>
        <div class="role-item">
          <div class="role-name">Approver</div>
          <div class="role-desc">Threshold-based review ($1K, $10K+), strict anti-self-approval rule, and RFQ scoring.</div>
        </div>
        <div class="role-item">
          <div class="role-name">Supplier / Vendor</div>
          <div class="role-desc">Isolated vendor portal (/vendors/my-scorecard), sealed bid submissions, and PO confirmations.</div>
        </div>
        <div class="role-item">
          <div class="role-name">Administrator</div>
          <div class="role-desc">Organization policies, numbering sequences, vendor vetting, and tamper-evident audit logs.</div>
        </div>
      </div>
    </div>

    <!-- 2. PIPELINE -->
    <div class="pipeline-section">
      <div class="label">2. Core Lifecycle Flow</div>
      <div class="pipeline-row">
        <!-- Stage 1 -->
        <div class="step-card">
          <div>
            <div class="step-header">
              <span class="step-number">STEP 01</span>
              <span class="step-role">Requester</span>
            </div>
            <div class="step-title">e-Requisitioning</div>
            <ul class="step-points">
              <li>Item selection & specifications</li>
              <li>Live department budget pre-check</li>
              <li>Auto sequence (REQ-XXXX)</li>
            </ul>
          </div>
          <div class="step-status">Draft ➔ Submitted</div>
          <span class="arrow">➔</span>
        </div>

        <!-- Stage 2 -->
        <div class="step-card">
          <div>
            <div class="step-header">
              <span class="step-number">STEP 02</span>
              <span class="step-role">Approver</span>
            </div>
            <div class="step-title">Approval Engine</div>
            <ul class="step-points">
              <li>Tiered spend rules (&lt;$1K, $10K+)</li>
              <li>Strict anti-self-approval rule</li>
              <li>Delegation & return for edit</li>
            </ul>
          </div>
          <div class="step-status">Pending ➔ Approved</div>
          <span class="arrow">➔</span>
        </div>

        <!-- Stage 3 -->
        <div class="step-card">
          <div>
            <div class="step-header">
              <span class="step-number">STEP 03</span>
              <span class="step-role">Admin + Vendors</span>
            </div>
            <div class="step-title">Sealed Sourcing</div>
            <ul class="step-points">
              <li>Encrypted blind vendor bidding</li>
              <li>Auto-lock deadline (blocks late bids)</li>
              <li>Controlled opening ceremony</li>
            </ul>
          </div>
          <div class="step-status">Sealed ➔ Evaluated</div>
          <span class="arrow">➔</span>
        </div>

        <!-- Stage 4 -->
        <div class="step-card">
          <div>
            <div class="step-header">
              <span class="step-number">STEP 04</span>
              <span class="step-role">Admin + Vendor</span>
            </div>
            <div class="step-title">Purchase Order</div>
            <ul class="step-points">
              <li>Auto-generated from award</li>
              <li>Material change revision reset</li>
              <li>Supplier order acknowledgement</li>
            </ul>
          </div>
          <div class="step-status">Issued ➔ Confirmed</div>
          <span class="arrow">➔</span>
        </div>

        <!-- Stage 5 -->
        <div class="step-card">
          <div>
            <div class="step-header">
              <span class="step-number">STEP 05</span>
              <span class="step-role">Requester</span>
            </div>
            <div class="step-title">3-Way Match</div>
            <ul class="step-points">
              <li>Warehouse goods receipt entry</li>
              <li>Discrepancy (Damage/Shortage)</li>
              <li>3-Way Match: REQ ↔ PO ↔ Receipt</li>
            </ul>
          </div>
          <div class="step-status">Received ➔ Settled</div>
        </div>
      </div>
    </div>

    <!-- 3. TECH STACK -->
    <div class="stack-section">
      <div class="label">3. Technology & Architecture Foundation</div>
      <div class="stack-grid">
        <div class="stack-box">
          <h4>Frontend Client</h4>
          <p>React 18, Vite, TypeScript. Strict 4-role route guards, 232 kB code-split bundle, WCAG AA compliant.</p>
        </div>
        <div class="stack-box">
          <h4>Backend Core</h4>
          <p>Spring Boot 3.3, Java 21 LTS. Hexagonal domain ports, pessimistic row locking, tenant isolation.</p>
        </div>
        <div class="stack-box">
          <h4>Security & Adapters</h4>
          <p>ClamAV TCP socket scanner, real SMTP notification outbox, formula injection defense.</p>
        </div>
        <div class="stack-box">
          <h4>Database & Governance</h4>
          <p>PostgreSQL 18, 17 Flyway migrations, Argon2id passwords, and immutable forensic audit logs.</p>
        </div>
      </div>
    </div>

    <!-- FOOTER -->
    <div class="footer">
      <div class="footer-left">
        <strong>ProcureX</strong> — Production procurement architecture.
      </div>
      <div>
        134/134 verified requirements • Playwright E2E passed • Ready for client deployment
      </div>
    </div>
  </div>
</body>
</html>
`;

fs.writeFileSync(path.join(__dirname, 'diagram_cream.html'), htmlContent);

async function generate() {
  console.log('Rendering cream-beige minimal architecture diagram...');
  const browser = await chromium.launch({ headless: true });
  const page = await browser.newPage({
    viewport: { width: 1600, height: 900 },
    deviceScaleFactor: 2
  });

  const fileUrl = 'file://' + path.join(__dirname, 'diagram_cream.html').replace(/\\\\/g, '/');
  console.log('Loading cream diagram: ' + fileUrl);
  await page.goto(fileUrl);
  await page.waitForTimeout(400);

  const outputPath = path.join(__dirname, '../procurex-architecture-pipeline.png');
  console.log('Saving cream PNG to: ' + outputPath);
  await page.screenshot({ path: outputPath, fullPage: false });

  await browser.close();
  console.log('SUCCESS! Cream beige diagram generated at ' + outputPath);
}

generate().catch(err => {
  console.error(err);
  process.exit(1);
});
