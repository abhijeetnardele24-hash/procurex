package com.procurex.sourcing.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rfq_deadline_extensions")
public class RfqDeadlineExtension {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rfq_id", nullable = false)
    private Rfq rfq;

    @Column(name = "previous_deadline", nullable = false)
    private Instant previousDeadline;

    @Column(name = "new_deadline", nullable = false)
    private Instant newDeadline;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "actor_id", nullable = false)
    private UUID actorId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public RfqDeadlineExtension() {}

    public RfqDeadlineExtension(Rfq rfq, Instant previousDeadline, Instant newDeadline, String reason, UUID actorId) {
        this.rfq = rfq;
        this.previousDeadline = previousDeadline;
        this.newDeadline = newDeadline;
        this.reason = reason;
        this.actorId = actorId;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public Rfq getRfq() { return rfq; }
    public void setRfq(Rfq rfq) { this.rfq = rfq; }

    public Instant getPreviousDeadline() { return previousDeadline; }
    public void setPreviousDeadline(Instant previousDeadline) { this.previousDeadline = previousDeadline; }

    public Instant getNewDeadline() { return newDeadline; }
    public void setNewDeadline(Instant newDeadline) { this.newDeadline = newDeadline; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public UUID getActorId() { return actorId; }
    public void setActorId(UUID actorId) { this.actorId = actorId; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
