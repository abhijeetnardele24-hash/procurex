package com.procurex.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "notification_outbox")
public class NotificationOutbox {

    @Id
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(name = "recipient_email", nullable = false)
    private String recipientEmail;

    @Column(name = "recipient_user_id")
    private UUID recipientUserId;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(name = "subject", nullable = false)
    private String subject;

    @Column(name = "body_text", nullable = false)
    private String bodyText;

    @Column(name = "channel", nullable = false, length = 32)
    private String channel = "EMAIL";

    @Column(name = "status", nullable = false, length = 32)
    private String status = "PENDING";

    @Column(name = "attempts", nullable = false)
    private int attempts = 0;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts = 5;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "next_retry_at", nullable = false)
    private Instant nextRetryAt = Instant.now();

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "lease_worker_id", length = 64)
    private String leaseWorkerId;

    @Column(name = "lease_expires_at")
    private Instant leaseExpiresAt;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "metadata_json")
    private String metadataJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected NotificationOutbox() {}

    public NotificationOutbox(UUID orgId, String recipientEmail, UUID recipientUserId,
                              String eventType, String subject, String bodyText, String metadataJson) {
        this.id = UUID.randomUUID();
        this.orgId = orgId;
        this.recipientEmail = recipientEmail;
        this.recipientUserId = recipientUserId;
        this.eventType = eventType;
        this.subject = subject;
        this.bodyText = bodyText;
        this.metadataJson = metadataJson;
        this.channel = "EMAIL";
        this.status = "PENDING";
        this.attempts = 0;
        this.maxAttempts = 5;
        this.nextRetryAt = Instant.now();
        this.idempotencyKey = "outbox-" + this.id;
        this.createdAt = Instant.now();
    }

    public void claimLease(String workerId, java.time.Duration leaseDuration) {
        this.status = "PROCESSING";
        this.leaseWorkerId = workerId;
        this.lastAttemptAt = Instant.now();
        this.leaseExpiresAt = Instant.now().plus(leaseDuration != null ? leaseDuration : java.time.Duration.ofMinutes(2));
    }

    public void recordSuccess() {
        this.status = "SENT";
        this.sentAt = Instant.now();
        this.lastAttemptAt = Instant.now();
        this.leaseWorkerId = null;
        this.leaseExpiresAt = null;
        this.attempts++;
        this.lastError = null;
    }

    public void claimForProcessing() {
        claimLease("default-worker", java.time.Duration.ofMinutes(2));
    }

    public void recordFailure(String errorMessage) {
        this.attempts++;
        this.lastAttemptAt = Instant.now();
        this.leaseWorkerId = null;
        this.leaseExpiresAt = null;
        this.lastError = errorMessage;
        if (this.attempts >= this.maxAttempts) {
            this.status = "FAILED_PERMANENT";
        } else {
            this.status = "RETRYING";
            // Exponential backoff: 2^(attempts-1) minutes
            long backoffMinutes = (long) Math.pow(2, Math.min(this.attempts - 1, 6));
            this.nextRetryAt = Instant.now().plus(backoffMinutes, ChronoUnit.MINUTES);
        }
    }

    public void resetForManualRetry() {
        this.status = "PENDING";
        this.attempts = 0;
        this.nextRetryAt = Instant.now();
        this.lastError = null;
        this.leaseWorkerId = null;
        this.leaseExpiresAt = null;
    }

    public UUID getId() { return id; }
    public UUID getOrgId() { return orgId; }
    public String getRecipientEmail() { return recipientEmail; }
    public UUID getRecipientUserId() { return recipientUserId; }
    public String getEventType() { return eventType; }
    public String getSubject() { return subject; }
    public String getBodyText() { return bodyText; }
    public String getChannel() { return channel; }
    public String getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public int getMaxAttempts() { return maxAttempts; }
    public Instant getLastAttemptAt() { return lastAttemptAt; }
    public Instant getNextRetryAt() { return nextRetryAt; }
    public String getLastError() { return lastError; }
    public Instant getSentAt() { return sentAt; }
    public String getLeaseWorkerId() { return leaseWorkerId; }
    public Instant getLeaseExpiresAt() { return leaseExpiresAt; }
    public String getIdempotencyKey() { return idempotencyKey != null ? idempotencyKey : "outbox-" + id; }
    public String getMetadataJson() { return metadataJson; }
    public Instant getCreatedAt() { return createdAt; }
}
