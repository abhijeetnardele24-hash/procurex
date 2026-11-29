package com.procurex.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "mfa_preauth_challenges")
public class MfaPreauthChallenge {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "challenge_hash", nullable = false, unique = true, length = 64)
    private String challengeHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts = 0;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "ip_address", length = 128)
    private String ipAddress;

    @Column(name = "purpose", nullable = false, length = 32)
    private String purpose = "MFA_LOGIN";

    protected MfaPreauthChallenge() {}

    public MfaPreauthChallenge(UUID userId, String challengeHash, Instant expiresAt, String ipAddress, String purpose) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.challengeHash = challengeHash;
        this.createdAt = Instant.now();
        this.expiresAt = expiresAt;
        this.failedAttempts = 0;
        this.ipAddress = ipAddress;
        this.purpose = purpose != null ? purpose : "MFA_LOGIN";
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getChallengeHash() { return challengeHash; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public int getFailedAttempts() { return failedAttempts; }
    public Instant getConsumedAt() { return consumedAt; }
    public String getIpAddress() { return ipAddress; }
    public String getPurpose() { return purpose; }

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }

    public boolean isConsumed() {
        return consumedAt != null;
    }

    public void recordFailedAttempt() {
        this.failedAttempts++;
    }

    public void markConsumed() {
        this.consumedAt = Instant.now();
    }
}
