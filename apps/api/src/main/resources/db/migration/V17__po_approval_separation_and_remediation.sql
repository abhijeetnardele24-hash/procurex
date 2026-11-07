-- Flyway Migration V17: Purchase Order Approval Separation, Controlled Bid Opening, and Rate Snapshotting
-- Covers: FR-PO-005, FR-QUO-006, FR-EVL-003, FR-EVL-008

-- 1. PO Approver Separation
ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS assigned_approver_id UUID REFERENCES users(id);
ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS approved_by UUID REFERENCES users(id);
ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS approval_comment TEXT;

-- 2. Controlled Bid Opening Timestamps and Actor Audit
ALTER TABLE rfqs ADD COLUMN IF NOT EXISTS bids_unsealed_at TIMESTAMPTZ;
ALTER TABLE rfqs ADD COLUMN IF NOT EXISTS bids_unsealed_by UUID REFERENCES users(id);

-- 3. Snapshotted Exchange Rate for Evaluations and Awards
ALTER TABLE quotation_evaluations ADD COLUMN IF NOT EXISTS exchange_rate NUMERIC(15, 6);
ALTER TABLE quotation_evaluations ADD COLUMN IF NOT EXISTS exchange_rate_source VARCHAR(100);
ALTER TABLE quotation_evaluations ADD COLUMN IF NOT EXISTS exchange_rate_date DATE;

ALTER TABLE sourcing_awards ADD COLUMN IF NOT EXISTS exchange_rate NUMERIC(15, 6);
ALTER TABLE sourcing_awards ADD COLUMN IF NOT EXISTS exchange_rate_source VARCHAR(100);
ALTER TABLE sourcing_awards ADD COLUMN IF NOT EXISTS exchange_rate_date DATE;

