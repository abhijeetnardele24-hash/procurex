-- Migration V6: Purchase Requisitions, Lines, Attachments, and Versions
-- Fulfills FR-REQ-001 through FR-REQ-012

-- 1. Requisitions Table
CREATE TABLE requisitions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    requisition_number VARCHAR(50) NOT NULL,
    title VARCHAR(255) NOT NULL,
    requester_id UUID NOT NULL REFERENCES users(id),
    department_id UUID NOT NULL REFERENCES departments(id),
    location_id UUID REFERENCES locations(id),
    required_by_date DATE NOT NULL,
    justification TEXT NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    total_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    version INT NOT NULL DEFAULT 1,
    submission_date TIMESTAMP WITH TIME ZONE,
    approved_date TIMESTAMP WITH TIME ZONE,
    cancelled_date TIMESTAMP WITH TIME ZONE,
    cancellation_reason TEXT,
    return_comment TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_requisitions_org_num UNIQUE (org_id, requisition_number),
    CONSTRAINT ck_requisitions_status CHECK (status IN (
        'DRAFT', 'SUBMITTED', 'UNDER_APPROVAL', 'APPROVED', 'REJECTED', 'RETURNED_FOR_CORRECTION', 'CANCELLED'
    ))
);

CREATE INDEX idx_requisitions_org_status ON requisitions(org_id, status);
CREATE INDEX idx_requisitions_org_requester ON requisitions(org_id, requester_id);
CREATE INDEX idx_requisitions_org_dept ON requisitions(org_id, department_id);
CREATE INDEX idx_requisitions_org_num ON requisitions(org_id, requisition_number);

-- 2. Requisition Line Items Table
CREATE TABLE requisition_lines (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    requisition_id UUID NOT NULL REFERENCES requisitions(id) ON DELETE CASCADE,
    line_number INT NOT NULL,
    category_id UUID NOT NULL REFERENCES categories(id),
    catalog_item_id UUID REFERENCES catalog_items(id),
    description TEXT NOT NULL,
    quantity NUMERIC(15, 4) NOT NULL,
    uom_id UUID NOT NULL REFERENCES units_of_measure(id),
    estimated_unit_price NUMERIC(15, 2) NOT NULL,
    line_total NUMERIC(15, 2) NOT NULL,
    specifications JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_req_line_number UNIQUE (requisition_id, line_number)
);

CREATE INDEX idx_requisition_lines_req ON requisition_lines(requisition_id);
CREATE INDEX idx_requisition_lines_cat ON requisition_lines(category_id);

-- 3. Requisition Supporting Attachments Table
CREATE TABLE requisition_attachments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    requisition_id UUID NOT NULL REFERENCES requisitions(id) ON DELETE CASCADE,
    file_name VARCHAR(255) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    mime_type VARCHAR(100) NOT NULL,
    storage_path VARCHAR(500) NOT NULL,
    checksum_sha256 VARCHAR(64) NOT NULL,
    uploaded_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_requisition_attachments_req ON requisition_attachments(requisition_id);

-- 4. Requisition Versions Table (Immutable Snapshots on Submission / Revision)
CREATE TABLE requisition_versions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    requisition_id UUID NOT NULL REFERENCES requisitions(id) ON DELETE CASCADE,
    version_number INT NOT NULL,
    snapshot_data JSONB NOT NULL,
    created_by UUID NOT NULL REFERENCES users(id),
    change_summary TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_requisition_version UNIQUE (requisition_id, version_number)
);

CREATE INDEX idx_requisition_versions_req ON requisition_versions(requisition_id);
