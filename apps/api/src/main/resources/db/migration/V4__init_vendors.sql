-- V4__init_vendors.sql

-- 1. Vendors Master Table
CREATE TABLE vendors (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    vendor_code VARCHAR(50) NOT NULL,
    name VARCHAR(255) NOT NULL,
    normalized_name VARCHAR(255) NOT NULL,
    legal_name VARCHAR(255) NOT NULL,
    tax_id VARCHAR(50) NOT NULL,
    normalized_tax_id VARCHAR(50) NOT NULL,
    registration_number VARCHAR(100),
    business_type VARCHAR(50) NOT NULL DEFAULT 'CORPORATION',
    primary_contact_name VARCHAR(150) NOT NULL,
    primary_contact_email VARCHAR(255) NOT NULL,
    primary_contact_phone VARCHAR(50),
    address_line1 VARCHAR(255),
    address_line2 VARCHAR(255),
    city VARCHAR(100),
    state VARCHAR(100),
    postal_code VARCHAR(20),
    country VARCHAR(100) DEFAULT 'India',
    payment_terms_days INT NOT NULL DEFAULT 30,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    status_reason VARCHAR(1000),
    reviewed_by_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_vendor_org_tax UNIQUE (organization_id, normalized_tax_id),
    CONSTRAINT uq_vendor_org_code UNIQUE (organization_id, vendor_code)
);

CREATE INDEX idx_vendors_org_status ON vendors(organization_id, status);
CREATE INDEX idx_vendors_org_norm_name ON vendors(organization_id, normalized_name);

-- 2. Vendor Invitations
CREATE TABLE vendor_invitations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    email VARCHAR(255) NOT NULL,
    company_name VARCHAR(255) NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    expires_at TIMESTAMPTZ NOT NULL,
    invited_by_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    accepted_at TIMESTAMPTZ
);

CREATE INDEX idx_vendor_invitations_org ON vendor_invitations(organization_id, status);
CREATE INDEX idx_vendor_invitations_token ON vendor_invitations(token_hash);

-- 3. Vendor User Mapping (Tenant isolation)
CREATE TABLE vendor_users (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    vendor_id UUID NOT NULL REFERENCES vendors(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, vendor_id)
);

CREATE INDEX idx_vendor_users_user ON vendor_users(user_id);
CREATE INDEX idx_vendor_users_vendor ON vendor_users(vendor_id);

-- 4. Vendor Compliance Documents
CREATE TABLE vendor_documents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vendor_id UUID NOT NULL REFERENCES vendors(id) ON DELETE CASCADE,
    document_type VARCHAR(50) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    file_path VARCHAR(500) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    checksum_sha256 VARCHAR(64) NOT NULL,
    issue_date DATE,
    expiration_date DATE,
    verification_status VARCHAR(30) NOT NULL DEFAULT 'PENDING_VERIFICATION',
    verification_comments VARCHAR(500),
    verified_by_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_vendor_documents_vendor ON vendor_documents(vendor_id, verification_status);
CREATE INDEX idx_vendor_documents_exp ON vendor_documents(expiration_date);

-- 5. Vendor Bank Details (Encrypted AES-256-GCM)
CREATE TABLE vendor_bank_details (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vendor_id UUID NOT NULL UNIQUE REFERENCES vendors(id) ON DELETE CASCADE,
    bank_name VARCHAR(150) NOT NULL,
    encrypted_account_number VARCHAR(500) NOT NULL,
    account_number_mask VARCHAR(20) NOT NULL,
    routing_code VARCHAR(50) NOT NULL,
    branch_name VARCHAR(150),
    account_type VARCHAR(30) NOT NULL DEFAULT 'CURRENT',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
