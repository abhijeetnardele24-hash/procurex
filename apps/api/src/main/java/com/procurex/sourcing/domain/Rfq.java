package com.procurex.sourcing.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "rfqs")
public class Rfq {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(name = "requisition_id")
    private UUID requisitionId;

    @Column(name = "rfq_number", nullable = false, length = 32)
    private String rfqNumber;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 3)
    private String currency = "USD";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private RfqStatus status = RfqStatus.DRAFT;

    @Column(name = "issue_date")
    private Instant issueDate;

    @Column(name = "response_deadline", nullable = false)
    private Instant responseDeadline;

    @Column(name = "delivery_requirements", columnDefinition = "TEXT")
    private String deliveryRequirements;

    @Column(name = "commercial_terms", columnDefinition = "TEXT")
    private String commercialTerms;

    @Column(name = "contact_name", length = 100)
    private String contactName;

    @Column(name = "contact_email", length = 100)
    private String contactEmail;

    @Column(nullable = false)
    private int version = 1;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "bids_unsealed_at")
    private Instant bidsUnsealedAt;

    @Column(name = "bids_unsealed_by")
    private UUID bidsUnsealedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @OneToMany(mappedBy = "rfq", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("lineNumber ASC")
    private List<RfqLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "rfq", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<RfqVendorInvitation> invitations = new ArrayList<>();

    public Rfq() {}

    public Rfq(UUID orgId, String rfqNumber, String title, Instant responseDeadline, UUID createdBy) {
        this.orgId = orgId;
        this.rfqNumber = rfqNumber;
        this.title = title;
        this.responseDeadline = responseDeadline;
        this.createdBy = createdBy;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getOrgId() { return orgId; }
    public void setOrgId(UUID orgId) { this.orgId = orgId; }

    public UUID getRequisitionId() { return requisitionId; }
    public void setRequisitionId(UUID requisitionId) { this.requisitionId = requisitionId; }

    public String getRfqNumber() { return rfqNumber; }
    public void setRfqNumber(String rfqNumber) { this.rfqNumber = rfqNumber; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public RfqStatus getStatus() { return status; }
    public void setStatus(RfqStatus status) { this.status = status; }

    public Instant getIssueDate() { return issueDate; }
    public void setIssueDate(Instant issueDate) { this.issueDate = issueDate; }

    public Instant getResponseDeadline() { return responseDeadline; }
    public void setResponseDeadline(Instant responseDeadline) { this.responseDeadline = responseDeadline; }

    public String getDeliveryRequirements() { return deliveryRequirements; }
    public void setDeliveryRequirements(String deliveryRequirements) { this.deliveryRequirements = deliveryRequirements; }

    public String getCommercialTerms() { return commercialTerms; }
    public void setCommercialTerms(String commercialTerms) { this.commercialTerms = commercialTerms; }

    public String getContactName() { return contactName; }
    public void setContactName(String contactName) { this.contactName = contactName; }

    public String getContactEmail() { return contactEmail; }
    public void setContactEmail(String contactEmail) { this.contactEmail = contactEmail; }

    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }

    public UUID getCreatedBy() { return createdBy; }
    public void setCreatedBy(UUID createdBy) { this.createdBy = createdBy; }

    public Instant getBidsUnsealedAt() { return bidsUnsealedAt; }
    public void setBidsUnsealedAt(Instant bidsUnsealedAt) { this.bidsUnsealedAt = bidsUnsealedAt; }

    public UUID getBidsUnsealedBy() { return bidsUnsealedBy; }
    public void setBidsUnsealedBy(UUID bidsUnsealedBy) { this.bidsUnsealedBy = bidsUnsealedBy; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public List<RfqLine> getLines() { return lines; }
    public void setLines(List<RfqLine> lines) { this.lines = lines; }

    public List<RfqVendorInvitation> getInvitations() { return invitations; }
    public void setInvitations(List<RfqVendorInvitation> invitations) { this.invitations = invitations; }

    public void addLine(RfqLine line) {
        lines.add(line);
        line.setRfq(this);
    }

    public void addInvitation(RfqVendorInvitation invitation) {
        invitations.add(invitation);
        invitation.setRfq(this);
    }
}
