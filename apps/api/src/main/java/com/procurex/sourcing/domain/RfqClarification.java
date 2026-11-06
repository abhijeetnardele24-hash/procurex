package com.procurex.sourcing.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rfq_clarifications")
public class RfqClarification {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rfq_id", nullable = false)
    private Rfq rfq;

    @Column(name = "sender_id", nullable = false)
    private UUID senderId;

    @Column(name = "vendor_id")
    private UUID vendorId;

    @Column(nullable = false, length = 255)
    private String subject;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "is_broadcast", nullable = false)
    private boolean isBroadcast = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public RfqClarification() {}

    public RfqClarification(Rfq rfq, UUID senderId, UUID vendorId, String subject, String message, boolean isBroadcast) {
        this.rfq = rfq;
        this.senderId = senderId;
        this.vendorId = vendorId;
        this.subject = subject;
        this.message = message;
        this.isBroadcast = isBroadcast;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public Rfq getRfq() { return rfq; }
    public void setRfq(Rfq rfq) { this.rfq = rfq; }

    public UUID getSenderId() { return senderId; }
    public void setSenderId(UUID senderId) { this.senderId = senderId; }

    public UUID getVendorId() { return vendorId; }
    public void setVendorId(UUID vendorId) { this.vendorId = vendorId; }

    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public boolean isBroadcast() { return isBroadcast; }
    public void setBroadcast(boolean broadcast) { isBroadcast = broadcast; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
