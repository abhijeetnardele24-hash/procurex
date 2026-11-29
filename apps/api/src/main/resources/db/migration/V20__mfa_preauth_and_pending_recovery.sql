-- ==============================================================================
-- ProcureX Migration V20: MFA Pre-Authentication Challenge and Pending Recovery Codes
-- ==============================================================================

CREATE TABLE IF NOT EXISTS mfa_preauth_challenges (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    challenge_hash VARCHAR(64) NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    failed_attempts INT NOT NULL DEFAULT 0,
    consumed_at TIMESTAMP WITH TIME ZONE,
    ip_address VARCHAR(128),
    purpose VARCHAR(32) NOT NULL DEFAULT 'MFA_LOGIN'
);

CREATE INDEX IF NOT EXISTS idx_mfa_preauth_lookup ON mfa_preauth_challenges(challenge_hash);
CREATE INDEX IF NOT EXISTS idx_mfa_preauth_user ON mfa_preauth_challenges(user_id, expires_at);

ALTER TABLE users ADD COLUMN IF NOT EXISTS mfa_pending_recovery_codes jsonb;
