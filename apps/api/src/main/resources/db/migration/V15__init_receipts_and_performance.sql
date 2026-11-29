-- V15__init_receipts_and_performance.sql
-- Module: Receipts & Discrepancies (FR-REC-001..006) and Vendor Performance Reviews (FR-PERF-001..006)

CREATE TABLE IF NOT EXISTS receipts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    receipt_number VARCHAR(32) NOT NULL,
    po_id UUID NOT NULL REFERENCES purchase_orders(id) ON DELETE CASCADE,
    delivery_note_number VARCHAR(100),
    carrier_name VARCHAR(100),
    tracking_number VARCHAR(100),
    received_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    received_by UUID NOT NULL REFERENCES users(id),
    notes TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_receipt_org_number UNIQUE (org_id, receipt_number)
);

CREATE TABLE IF NOT EXISTS receipt_lines (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    receipt_id UUID NOT NULL REFERENCES receipts(id) ON DELETE CASCADE,
    po_line_id UUID NOT NULL REFERENCES purchase_order_lines(id) ON DELETE RESTRICT,
    accepted_quantity NUMERIC(15, 4) NOT NULL DEFAULT 0.0000,
    rejected_quantity NUMERIC(15, 4) NOT NULL DEFAULT 0.0000,
    notes TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS receipt_discrepancies (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    receipt_id UUID NOT NULL REFERENCES receipts(id) ON DELETE CASCADE,
    po_line_id UUID NOT NULL REFERENCES purchase_order_lines(id) ON DELETE RESTRICT,
    discrepancy_type VARCHAR(50) NOT NULL,
    discrepant_quantity NUMERIC(15, 4) NOT NULL,
    description TEXT NOT NULL,
    vendor_notified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS vendor_performance_reviews (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    vendor_id UUID NOT NULL REFERENCES vendors(id) ON DELETE CASCADE,
    review_period VARCHAR(50) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    timeliness_score NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    quality_score NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    commercial_score NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    support_score NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    compliance_score NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    overall_score NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    rating_tier VARCHAR(30) NOT NULL DEFAULT 'SATISFACTORY',
    internal_notes TEXT,
    vendor_feedback TEXT,
    published_at TIMESTAMP WITH TIME ZONE,
    reviewer_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_vendor_review_period UNIQUE (org_id, vendor_id, review_period)
);

CREATE INDEX IF NOT EXISTS idx_receipts_org_id ON receipts(org_id);
CREATE INDEX IF NOT EXISTS idx_receipts_po_id ON receipts(po_id);
CREATE INDEX IF NOT EXISTS idx_receipt_lines_receipt_id ON receipt_lines(receipt_id);
CREATE INDEX IF NOT EXISTS idx_receipt_discrepancies_receipt_id ON receipt_discrepancies(receipt_id);
CREATE INDEX IF NOT EXISTS idx_vendor_reviews_org_vendor ON vendor_performance_reviews(org_id, vendor_id);
