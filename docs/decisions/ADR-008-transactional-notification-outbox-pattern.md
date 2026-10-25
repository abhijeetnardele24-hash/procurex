# ADR-008: Transactional Notification Outbox Pattern

## Status
Accepted

## Context
Transactional notifications (user invitations, password reset links, vendor onboarding approvals) must be reliable without endangering database transaction integrity. Third-party network failures (e.g. Resend API timeout) must never cause a committed procurement transaction to roll back (README Principle 5, FR-AUTH-004, FR-VEN-001).

## Decision
1. **Transactional Outbox Pattern**:
   - Notifications are persisted as `notification_outbox` records in the primary PostgreSQL database within the same ACID transaction as the triggering business event.
   - Outbox table captures: `id (UUID)`, `organization_id`, `channel ('EMAIL' | 'IN_APP')`, `recipient_email`, `template_name`, `template_data (JSONB)`, `status ('PENDING' | 'SENT' | 'FAILED')`, `retry_count`, `last_attempt_at`, `error_message`, `created_at`.
2. **Delivery Providers**:
   - Production: **Resend HTTP API** (`https://api.resend.com/emails`) using an API key and verified sending domain.
   - Local Development: Local SMTP or direct logging / **Mailpit** adapter.
3. **Safe Content**:
   - Transactional emails contain non-sensitive reference numbers, action buttons, and expiring tokens. Confidential quotation amounts and financial secrets are never included in email payloads (`FR-NOT-003`).

## Consequences
- **Positive**: Guaranteed delivery retry without duplicating business actions, decoupled external network calls.
- **Negative**: Requires a scheduled background worker (`@Scheduled`) to poll and drain pending outbox records.
