-- ==============================================================================
-- ProcureX Migration V19: Harden MFA Seed Encryption at Rest and Replay Protection
-- Expands mfa_secret capacity for versioned AES-256-GCM ciphertext envelopes,
-- adds mfa_pending_secret to hold unconfirmed enrollment secrets,
-- and adds mfa_last_totp_step to atomically prevent TOTP replay.
-- ==============================================================================

ALTER TABLE users ALTER COLUMN mfa_secret TYPE VARCHAR(512);
ALTER TABLE users ADD COLUMN IF NOT EXISTS mfa_pending_secret VARCHAR(512);
ALTER TABLE users ADD COLUMN IF NOT EXISTS mfa_last_totp_step BIGINT;

CREATE INDEX IF NOT EXISTS idx_users_mfa_enabled ON users(organization_id, mfa_enabled);
