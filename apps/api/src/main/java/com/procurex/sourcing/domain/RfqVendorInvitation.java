package com.procurex.sourcing.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rfq_vendor_invitations")
public class RfqVendorInvitation {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rfq_id", nullable = false)
    private Rfq rfq;

    @Column(name = "vendor_id", nullable = false)
    private UUID vendorId;

    @Column(name = "invitation_token", nullable = false, length = 64)
    private String invitationToken;

    @Column(nullable = false, length = 32)
    private String status = "INVITED";

    @Column(name = "invited_at", nullable = false, updatable = false)
    private Instant invitedAt = Instant.now();

    public RfqVendorInvitation() {}

    public RfqVendorInvitation(Rfq rfq, UUID vendorId, String invitationToken) {
        this.rfq = rfq;
        this.vendorId = vendorId;
        this.invitationToken = invitationToken;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public Rfq getRfq() { return rfq; }
    public void setRfq(Rfq rfq) { this.rfq = rfq; }

    public UUID getVendorId() { return vendorId; }
    public void setVendorId(UUID vendorId) { this.vendorId = vendorId; }

    public String getInvitationToken() { return invitationToken; }
    public void setInvitationToken(String invitationToken) { this.invitationToken = invitationToken; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Instant getInvitedAt() { return invitedAt; }
    public void setInvitedAt(Instant invitedAt) { this.invitedAt = invitedAt; }
}
