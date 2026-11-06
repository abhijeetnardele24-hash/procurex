-- V13__init_evaluations_and_awards.sql
-- Module: Controlled Evaluation, Scoring & Sourcing Award (FR-EVL-001 through FR-EVL-010)

CREATE TABLE IF NOT EXISTS currency_exchange_rates (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    from_currency VARCHAR(3) NOT NULL,
    to_currency VARCHAR(3) NOT NULL,
    rate NUMERIC(15, 6) NOT NULL,
    effective_date DATE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_currency_rate UNIQUE (organization_id, from_currency, to_currency, effective_date)
);

CREATE TABLE IF NOT EXISTS quotation_evaluations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rfq_id UUID NOT NULL REFERENCES rfqs(id) ON DELETE CASCADE,
    quotation_id UUID NOT NULL REFERENCES quotations(id) ON DELETE CASCADE,
    evaluator_id UUID NOT NULL REFERENCES users(id),
    technical_score NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    commercial_score NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    delivery_score NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    quality_score NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    composite_score NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    evaluator_comments TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_rfq_quote_evaluator UNIQUE (rfq_id, quotation_id, evaluator_id)
);

CREATE TABLE IF NOT EXISTS sourcing_awards (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rfq_id UUID NOT NULL REFERENCES rfqs(id) ON DELETE CASCADE,
    quotation_id UUID REFERENCES quotations(id) ON DELETE SET NULL,
    vendor_id UUID REFERENCES vendors(id) ON DELETE SET NULL,
    award_type VARCHAR(20) NOT NULL DEFAULT 'FULL_AWARD',
    awarded_amount NUMERIC(15, 4),
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    is_lowest_price BOOLEAN NOT NULL DEFAULT TRUE,
    non_lowest_justification TEXT,
    decision_rationale TEXT NOT NULL,
    authorized_by UUID NOT NULL REFERENCES users(id),
    authorized_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_sourcing_award_rfq UNIQUE (rfq_id)
);

CREATE INDEX IF NOT EXISTS idx_evaluations_rfq_id ON quotation_evaluations(rfq_id);
CREATE INDEX IF NOT EXISTS idx_evaluations_quotation_id ON quotation_evaluations(quotation_id);
CREATE INDEX IF NOT EXISTS idx_sourcing_awards_rfq_id ON sourcing_awards(rfq_id);
CREATE INDEX IF NOT EXISTS idx_currency_rates_org ON currency_exchange_rates(organization_id, from_currency, to_currency);
