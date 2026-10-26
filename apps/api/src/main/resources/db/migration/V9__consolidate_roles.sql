-- Migration V9: Consolidate ProcureX Roles into 5 Permanent Personas
-- Authoritative Model:
-- 1. ADMINISTRATOR (merging SYSTEM_ADMIN, ORG_ADMIN, AUDITOR)
-- 2. REQUESTER
-- 3. APPROVER (merging APPROVER, DEPARTMENT_HEAD, FINANCE_REVIEWER, FINANCE_MANAGER)
-- 4. PROCUREMENT_MANAGER (merging PROCUREMENT_MANAGER, PROCUREMENT_OFFICER, BUYER)
-- 5. VENDOR_USER

-- Step 1: Normalize user_roles safely avoiding uq_user_role duplicate violations
-- 1a. ADMINISTRATOR
DELETE FROM user_roles
WHERE role IN ('ORG_ADMIN', 'SYSTEM_ADMIN', 'AUDITOR')
  AND user_id IN (SELECT ur.user_id FROM user_roles ur WHERE ur.role = 'ADMINISTRATOR');

DELETE FROM user_roles a
USING user_roles b
WHERE a.user_id = b.user_id
  AND a.role IN ('ORG_ADMIN', 'SYSTEM_ADMIN', 'AUDITOR')
  AND b.role IN ('ORG_ADMIN', 'SYSTEM_ADMIN', 'AUDITOR')
  AND a.ctid < b.ctid;

UPDATE user_roles
SET role = 'ADMINISTRATOR'
WHERE role IN ('ORG_ADMIN', 'SYSTEM_ADMIN', 'AUDITOR');

-- 1b. APPROVER
DELETE FROM user_roles
WHERE role IN ('DEPARTMENT_HEAD', 'FINANCE_REVIEWER', 'FINANCE_MANAGER')
  AND user_id IN (SELECT ur.user_id FROM user_roles ur WHERE ur.role = 'APPROVER');

DELETE FROM user_roles a
USING user_roles b
WHERE a.user_id = b.user_id
  AND a.role IN ('DEPARTMENT_HEAD', 'FINANCE_REVIEWER', 'FINANCE_MANAGER')
  AND b.role IN ('DEPARTMENT_HEAD', 'FINANCE_REVIEWER', 'FINANCE_MANAGER')
  AND a.ctid < b.ctid;

UPDATE user_roles
SET role = 'APPROVER'
WHERE role IN ('DEPARTMENT_HEAD', 'FINANCE_REVIEWER', 'FINANCE_MANAGER');

-- 1c. PROCUREMENT_MANAGER
DELETE FROM user_roles
WHERE role IN ('PROCUREMENT_OFFICER', 'BUYER')
  AND user_id IN (SELECT ur.user_id FROM user_roles ur WHERE ur.role = 'PROCUREMENT_MANAGER');

DELETE FROM user_roles a
USING user_roles b
WHERE a.user_id = b.user_id
  AND a.role IN ('PROCUREMENT_OFFICER', 'BUYER')
  AND b.role IN ('PROCUREMENT_OFFICER', 'BUYER')
  AND a.ctid < b.ctid;

UPDATE user_roles
SET role = 'PROCUREMENT_MANAGER'
WHERE role IN ('PROCUREMENT_OFFICER', 'BUYER');

-- Step 2: Normalize user_invitation_roles safely
-- 2a. ADMINISTRATOR
DELETE FROM user_invitation_roles
WHERE role IN ('ORG_ADMIN', 'SYSTEM_ADMIN', 'AUDITOR')
  AND invitation_id IN (SELECT uir.invitation_id FROM user_invitation_roles uir WHERE uir.role = 'ADMINISTRATOR');

DELETE FROM user_invitation_roles a
USING user_invitation_roles b
WHERE a.invitation_id = b.invitation_id
  AND a.role IN ('ORG_ADMIN', 'SYSTEM_ADMIN', 'AUDITOR')
  AND b.role IN ('ORG_ADMIN', 'SYSTEM_ADMIN', 'AUDITOR')
  AND a.ctid < b.ctid;

UPDATE user_invitation_roles
SET role = 'ADMINISTRATOR'
WHERE role IN ('ORG_ADMIN', 'SYSTEM_ADMIN', 'AUDITOR');

-- 2b. APPROVER
DELETE FROM user_invitation_roles
WHERE role IN ('DEPARTMENT_HEAD', 'FINANCE_REVIEWER', 'FINANCE_MANAGER')
  AND invitation_id IN (SELECT uir.invitation_id FROM user_invitation_roles uir WHERE uir.role = 'APPROVER');

DELETE FROM user_invitation_roles a
USING user_invitation_roles b
WHERE a.invitation_id = b.invitation_id
  AND a.role IN ('DEPARTMENT_HEAD', 'FINANCE_REVIEWER', 'FINANCE_MANAGER')
  AND b.role IN ('DEPARTMENT_HEAD', 'FINANCE_REVIEWER', 'FINANCE_MANAGER')
  AND a.ctid < b.ctid;

UPDATE user_invitation_roles
SET role = 'APPROVER'
WHERE role IN ('DEPARTMENT_HEAD', 'FINANCE_REVIEWER', 'FINANCE_MANAGER');

-- 2c. PROCUREMENT_MANAGER
DELETE FROM user_invitation_roles
WHERE role IN ('PROCUREMENT_OFFICER', 'BUYER')
  AND invitation_id IN (SELECT uir.invitation_id FROM user_invitation_roles uir WHERE uir.role = 'PROCUREMENT_MANAGER');

DELETE FROM user_invitation_roles a
USING user_invitation_roles b
WHERE a.invitation_id = b.invitation_id
  AND a.role IN ('PROCUREMENT_OFFICER', 'BUYER')
  AND b.role IN ('PROCUREMENT_OFFICER', 'BUYER')
  AND a.ctid < b.ctid;

UPDATE user_invitation_roles
SET role = 'PROCUREMENT_MANAGER'
WHERE role IN ('PROCUREMENT_OFFICER', 'BUYER');

-- Step 3: Normalize approval_rules approver_role
UPDATE approval_rules
SET approver_role = 'APPROVER'
WHERE approver_role IN ('DEPARTMENT_HEAD', 'FINANCE_REVIEWER', 'FINANCE_MANAGER');

UPDATE approval_rules
SET approver_role = 'PROCUREMENT_MANAGER'
WHERE approver_role IN ('PROCUREMENT_OFFICER', 'BUYER');

-- Step 4: Normalize approval_steps approver_role
UPDATE approval_steps
SET approver_role = 'APPROVER'
WHERE approver_role IN ('DEPARTMENT_HEAD', 'FINANCE_REVIEWER', 'FINANCE_MANAGER');

UPDATE approval_steps
SET approver_role = 'PROCUREMENT_MANAGER'
WHERE approver_role IN ('PROCUREMENT_OFFICER', 'BUYER');

-- Step 5: Active Demo Task Reassignment
DO $$
DECLARE
    v_approver_id UUID;
    v_manager_id UUID;
    v_finance_id UUID;
    v_officer_id UUID;
BEGIN
    SELECT id INTO v_approver_id FROM users WHERE normalized_email = 'approver@procurex.io' LIMIT 1;
    SELECT id INTO v_manager_id FROM users WHERE normalized_email = 'manager@procurex.io' LIMIT 1;
    SELECT id INTO v_finance_id FROM users WHERE normalized_email = 'finance@procurex.io' LIMIT 1;
    SELECT id INTO v_officer_id FROM users WHERE normalized_email = 'officer@procurex.io' LIMIT 1;

    IF v_approver_id IS NOT NULL AND v_finance_id IS NOT NULL THEN
        UPDATE approval_steps
        SET assigned_user_id = v_approver_id
        WHERE assigned_user_id = v_finance_id AND status = 'IN_PROGRESS';

        UPDATE approval_rules
        SET approver_user_id = v_approver_id
        WHERE approver_user_id = v_finance_id;
    END IF;

    IF v_manager_id IS NOT NULL AND v_officer_id IS NOT NULL THEN
        UPDATE approval_steps
        SET assigned_user_id = v_manager_id
        WHERE assigned_user_id = v_officer_id AND status = 'IN_PROGRESS';

        UPDATE approval_rules
        SET approver_user_id = v_manager_id
        WHERE approver_user_id = v_officer_id;
    END IF;
END $$;
