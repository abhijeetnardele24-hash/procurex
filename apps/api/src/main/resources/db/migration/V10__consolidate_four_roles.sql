-- Flyway Migration V10: Consolidate ProcureX into Exactly Four Permanent Roles
-- 1. ADMINISTRATOR (Procurement Administrator)
-- 2. REQUESTER
-- 3. APPROVER
-- 4. VENDOR_USER
--
-- Permanently eliminates PROCUREMENT_MANAGER and merges all responsibilities into ADMINISTRATOR.

-- Step 1: Revoke all active sessions for users holding PROCUREMENT_MANAGER role to force reauthentication
DELETE FROM user_sessions
WHERE user_id IN (
    SELECT ur.user_id FROM user_roles ur WHERE ur.role = 'PROCUREMENT_MANAGER'
);

-- Step 2: Remove duplicate role assignment if a user already has ADMINISTRATOR before updating
DELETE FROM user_roles
WHERE role = 'PROCUREMENT_MANAGER'
  AND user_id IN (
      SELECT ur2.user_id FROM user_roles ur2 WHERE ur2.role = 'ADMINISTRATOR'
  );

-- Step 3: Migrate all remaining PROCUREMENT_MANAGER role assignments to ADMINISTRATOR
UPDATE user_roles
SET role = 'ADMINISTRATOR'
WHERE role = 'PROCUREMENT_MANAGER';

-- Step 4: Clean up invitation roles
DELETE FROM user_invitation_roles
WHERE role = 'PROCUREMENT_MANAGER'
  AND invitation_id IN (
      SELECT uir2.invitation_id FROM user_invitation_roles uir2 WHERE uir2.role = 'ADMINISTRATOR'
  );

UPDATE user_invitation_roles
SET role = 'ADMINISTRATOR'
WHERE role = 'PROCUREMENT_MANAGER';

-- Step 5: Update any approval rules referencing PROCUREMENT_MANAGER
UPDATE approval_rules
SET approver_role = 'ADMINISTRATOR'
WHERE approver_role = 'PROCUREMENT_MANAGER';

-- Step 6: Retire legacy manager demo user if present by deactivating
UPDATE users
SET status = 'DEACTIVATED'
WHERE email = 'manager@procurex.io';
