-- ==============================================================================
-- ProcureX Migration V21: Notification Outbox Worker Leases and Idempotency
-- ==============================================================================

ALTER TABLE notification_outbox ADD COLUMN IF NOT EXISTS lease_worker_id VARCHAR(64);
ALTER TABLE notification_outbox ADD COLUMN IF NOT EXISTS lease_expires_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE notification_outbox ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(128);

CREATE INDEX IF NOT EXISTS idx_outbox_claim ON notification_outbox(status, next_retry_at, lease_expires_at);
