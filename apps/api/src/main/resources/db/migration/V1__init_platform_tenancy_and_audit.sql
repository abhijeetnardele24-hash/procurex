-- ==============================================================================
-- ProcureX Migration V1: Platform Foundation, Tenancy, Reference Data, and Audit
-- Authoritative SRS references: Section 4.4, 6.2, 6.16 (FR-ORG-001, FR-ORG-006, FR-AUD-001..005)
-- ==============================================================================

-- 1. Organizations (Logical Tenant Isolation Root)
CREATE TABLE organizations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    legal_name VARCHAR(255),
    tax_id VARCHAR(50),
    base_currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    currency_precision INT NOT NULL DEFAULT 2,
    fiscal_year_start_month INT NOT NULL DEFAULT 4,
    time_zone VARCHAR(50) NOT NULL DEFAULT 'Asia/Kolkata',
    enable_vendor_bank_details BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_organizations_code ON organizations(code);
CREATE INDEX idx_organizations_status ON organizations(status);

-- 2. Departments
CREATE TABLE departments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_dept_org_code UNIQUE (organization_id, code)
);

CREATE INDEX idx_departments_org ON departments(organization_id, status);

-- 3. Locations
CREATE TABLE locations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(255) NOT NULL,
    address_line1 VARCHAR(255),
    address_line2 VARCHAR(255),
    city VARCHAR(100),
    state VARCHAR(100),
    postal_code VARCHAR(20),
    country VARCHAR(100) DEFAULT 'India',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_loc_org_code UNIQUE (organization_id, code)
);

CREATE INDEX idx_locations_org ON locations(organization_id, status);

-- 4. Numbering Sequences (Atomic organization-scoped reference number generator)
CREATE TABLE numbering_sequences (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    sequence_type VARCHAR(50) NOT NULL, -- 'REQUISITION', 'VENDOR', 'PURCHASE_ORDER'
    prefix VARCHAR(20) NOT NULL,
    current_number BIGINT NOT NULL DEFAULT 0,
    padding_zeros INT NOT NULL DEFAULT 5,
    fiscal_year INT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_seq_org_type UNIQUE (organization_id, sequence_type)
);

-- 5. System Settings (Versioned Administrative Platform Configuration)
CREATE TABLE system_settings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    setting_key VARCHAR(100) NOT NULL,
    setting_value TEXT NOT NULL,
    description VARCHAR(255),
    version INT NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_settings_org_key UNIQUE (organization_id, setting_key)
);

-- 6. Append-Only Audit Trail (FR-AUD-001 through FR-AUD-005)
CREATE TABLE audit_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID REFERENCES organizations(id) ON DELETE RESTRICT,
    event_type VARCHAR(100) NOT NULL,
    actor_id UUID,
    actor_email VARCHAR(255),
    acting_role VARCHAR(50),
    on_behalf_of_user_id UUID, -- For delegated actions (FR-ORG-005)
    target_type VARCHAR(100) NOT NULL,
    target_id VARCHAR(100) NOT NULL,
    action VARCHAR(50) NOT NULL,
    outcome VARCHAR(20) NOT NULL, -- 'SUCCESS', 'FAILURE', 'DENIED'
    correlation_id VARCHAR(100),
    ip_address VARCHAR(50),
    user_agent VARCHAR(255),
    summary TEXT,
    change_payload JSONB,
    server_timestamp TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_audit_org_time ON audit_events(organization_id, server_timestamp DESC);
CREATE INDEX idx_audit_target ON audit_events(target_type, target_id);
CREATE INDEX idx_audit_actor ON audit_events(actor_id, server_timestamp DESC);
CREATE INDEX idx_audit_correlation ON audit_events(correlation_id);

-- 7. Idempotency Records
CREATE TABLE idempotency_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    idempotency_key VARCHAR(128) NOT NULL,
    request_path VARCHAR(255) NOT NULL,
    response_code INT NOT NULL,
    response_body TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_idempotency_org_key UNIQUE (organization_id, idempotency_key)
);

CREATE INDEX idx_idempotency_created ON idempotency_records(created_at);
