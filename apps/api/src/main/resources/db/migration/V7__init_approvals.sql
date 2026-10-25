-- Migration V7: Approval Rules, Instances, Steps, and Decisions
-- Fulfills FR-APR-001 through FR-APR-010

-- 1. Approval Rules (Rule Matrix)
CREATE TABLE approval_rules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(255),
    department_id UUID REFERENCES departments(id) ON DELETE CASCADE,
    category_id UUID REFERENCES categories(id) ON DELETE CASCADE,
    min_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    max_amount NUMERIC(15, 2),
    step_order INT NOT NULL,
    approver_role VARCHAR(50) NOT NULL,
    approver_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    due_days INT NOT NULL DEFAULT 3,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_approval_rules_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_approval_rules_org ON approval_rules(org_id, status);
CREATE INDEX idx_approval_rules_matrix ON approval_rules(org_id, department_id, min_amount);

-- 2. Approval Instances (One per Requisition Version)
CREATE TABLE approval_instances (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    org_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    requisition_id UUID NOT NULL REFERENCES requisitions(id) ON DELETE CASCADE,
    version INT NOT NULL DEFAULT 1,
    current_step_order INT NOT NULL DEFAULT 1,
    total_steps INT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    started_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT ck_approval_instance_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'RETURNED', 'INVALIDATED'))
);

CREATE INDEX idx_approval_instances_req ON approval_instances(requisition_id, version);
CREATE INDEX idx_approval_instances_org_status ON approval_instances(org_id, status);

-- 3. Approval Steps (Sequential workflow stages)
CREATE TABLE approval_steps (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    instance_id UUID NOT NULL REFERENCES approval_instances(id) ON DELETE CASCADE,
    step_order INT NOT NULL,
    step_name VARCHAR(150) NOT NULL,
    approver_role VARCHAR(50) NOT NULL,
    assigned_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    financial_limit NUMERIC(15, 2),
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    due_date TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_approval_step_order UNIQUE (instance_id, step_order),
    CONSTRAINT ck_approval_step_status CHECK (status IN ('PENDING', 'IN_PROGRESS', 'APPROVED', 'REJECTED', 'RETURNED', 'SKIPPED'))
);

CREATE INDEX idx_approval_steps_instance ON approval_steps(instance_id, step_order);
CREATE INDEX idx_approval_steps_status_due ON approval_steps(status, due_date);

-- 4. Approval Decisions (Historical immutable snapshots)
CREATE TABLE approval_decisions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    step_id UUID NOT NULL REFERENCES approval_steps(id) ON DELETE CASCADE,
    actor_id UUID NOT NULL REFERENCES users(id),
    acting_role VARCHAR(50) NOT NULL,
    on_behalf_of_id UUID REFERENCES users(id),
    decision VARCHAR(20) NOT NULL,
    comment TEXT,
    requisition_version INT NOT NULL,
    data_snapshot JSONB NOT NULL,
    decided_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_decision_action CHECK (decision IN ('APPROVE', 'REJECT', 'RETURN'))
);

CREATE INDEX idx_approval_decisions_step ON approval_decisions(step_id);
CREATE INDEX idx_approval_decisions_actor ON approval_decisions(actor_id);
