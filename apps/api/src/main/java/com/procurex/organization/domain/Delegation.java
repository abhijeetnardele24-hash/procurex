package com.procurex.organization.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "delegations")
public class Delegation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "delegator_user_id", nullable = false)
    private UUID delegatorUserId;

    @Column(name = "delegatee_user_id", nullable = false)
    private UUID delegateeUserId;

    @Column(name = "start_time", nullable = false)
    private Instant startTime;

    @Column(name = "end_time", nullable = false)
    private Instant endTime;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(nullable = false, length = 20)
    private String status = "ACTIVE"; // ACTIVE, REVOKED, EXPIRED

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "revoked_at")
    private Instant revokedAt;

    public Delegation() {}

    public Delegation(UUID organizationId, UUID delegatorUserId, UUID delegateeUserId, Instant startTime, Instant endTime, String reason) {
        this.organizationId = organizationId;
        this.delegatorUserId = delegatorUserId;
        this.delegateeUserId = delegateeUserId;
        this.startTime = startTime;
        this.endTime = endTime;
        this.reason = reason;
        this.status = "ACTIVE";
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }

    public UUID getDelegatorUserId() { return delegatorUserId; }
    public void setDelegatorUserId(UUID delegatorUserId) { this.delegatorUserId = delegatorUserId; }

    public UUID getDelegateeUserId() { return delegateeUserId; }
    public void setDelegateeUserId(UUID delegateeUserId) { this.delegateeUserId = delegateeUserId; }

    public Instant getStartTime() { return startTime; }
    public void setStartTime(Instant startTime) { this.startTime = startTime; }

    public Instant getEndTime() { return endTime; }
    public void setEndTime(Instant endTime) { this.endTime = endTime; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Instant getCreatedAt() { return createdAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public void setRevokedAt(Instant revokedAt) { this.revokedAt = revokedAt; }

    public boolean isCurrentlyActive(Instant now) {
        return "ACTIVE".equals(status) && !now.isBefore(startTime) && !now.isAfter(endTime);
    }
}
