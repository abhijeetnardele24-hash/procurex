-- Flyway Migration V11: Sourcing and Request for Quotation (RFQ)
-- Covers: FR-RFQ-001 through FR-RFQ-010

CREATE TABLE IF NOT EXISTS rfqs (
    id UUID PRIMARY KEY,
    org_id UUID NOT NULL REFERENCES organizations(id),
    requisition_id UUID REFERENCES requisitions(id),
    rfq_number VARCHAR(32) NOT NULL,
    title VARCHAR(255) NOT NULL,
    description TEXT,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    issue_date TIMESTAMPTZ,
    response_deadline TIMESTAMPTZ NOT NULL,
    delivery_requirements TEXT,
    commercial_terms TEXT,
    contact_name VARCHAR(100),
    contact_email VARCHAR(100),
    version INT NOT NULL DEFAULT 1,
    created_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_rfq_org_number UNIQUE(org_id, rfq_number),
    CONSTRAINT chk_rfq_status CHECK (status IN ('DRAFT', 'SCHEDULED', 'OPEN', 'CLOSED', 'CANCELLED', 'EVALUATING', 'AWARDED', 'NO_AWARD'))
);

CREATE TABLE IF NOT EXISTS rfq_lines (
    id UUID PRIMARY KEY,
    rfq_id UUID NOT NULL REFERENCES rfqs(id) ON DELETE CASCADE,
    line_number INT NOT NULL,
    category_id UUID REFERENCES categories(id),
    description VARCHAR(500) NOT NULL,
    quantity NUMERIC(15, 4) NOT NULL,
    unit_of_measure VARCHAR(20) NOT NULL,
    target_unit_price NUMERIC(15, 2),
    specifications TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS rfq_vendor_invitations (
    id UUID PRIMARY KEY,
    rfq_id UUID NOT NULL REFERENCES rfqs(id) ON DELETE CASCADE,
    vendor_id UUID NOT NULL REFERENCES vendors(id),
    invitation_token VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'INVITED',
    invited_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_rfq_vendor UNIQUE(rfq_id, vendor_id),
    CONSTRAINT chk_rfq_invitation_status CHECK (status IN ('INVITED', 'ACCEPTED', 'DECLINED'))
);

CREATE TABLE IF NOT EXISTS rfq_clarifications (
    id UUID PRIMARY KEY,
    rfq_id UUID NOT NULL REFERENCES rfqs(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES users(id),
    vendor_id UUID REFERENCES vendors(id),
    subject VARCHAR(255) NOT NULL,
    message TEXT NOT NULL,
    is_broadcast BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS rfq_deadline_extensions (
    id UUID PRIMARY KEY,
    rfq_id UUID NOT NULL REFERENCES rfqs(id) ON DELETE CASCADE,
    previous_deadline TIMESTAMPTZ NOT NULL,
    new_deadline TIMESTAMPTZ NOT NULL,
    reason VARCHAR(500) NOT NULL,
    actor_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_rfqs_org_status ON rfqs(org_id, status);
CREATE INDEX IF NOT EXISTS idx_rfq_invitations_vendor ON rfq_vendor_invitations(vendor_id);
