package com.procurex.organization.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "numbering_sequences", uniqueConstraints = {
    @UniqueConstraint(name = "uq_seq_org_type", columnNames = {"organization_id", "sequence_type"})
})
public class NumberingSequence {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "sequence_type", nullable = false, length = 50)
    private String sequenceType; // 'REQUISITION', 'VENDOR', 'PURCHASE_ORDER'

    @Column(nullable = false, length = 20)
    private String prefix;

    @Column(name = "current_number", nullable = false)
    private long currentNumber = 0;

    @Column(name = "padding_zeros", nullable = false)
    private int paddingZeros = 5;

    @Column(name = "fiscal_year")
    private Integer fiscalYear;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public NumberingSequence() {}

    public NumberingSequence(UUID organizationId, String sequenceType, String prefix) {
        this.organizationId = organizationId;
        this.sequenceType = sequenceType;
        this.prefix = prefix;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }

    public String getSequenceType() { return sequenceType; }
    public void setSequenceType(String sequenceType) { this.sequenceType = sequenceType; }

    public String getPrefix() { return prefix; }
    public void setPrefix(String prefix) { this.prefix = prefix; }

    public long getCurrentNumber() { return currentNumber; }
    public void setCurrentNumber(long currentNumber) { this.currentNumber = currentNumber; }

    public int getPaddingZeros() { return paddingZeros; }
    public void setPaddingZeros(int paddingZeros) { this.paddingZeros = paddingZeros; }

    public Integer getFiscalYear() { return fiscalYear; }
    public void setFiscalYear(Integer fiscalYear) { this.fiscalYear = fiscalYear; }

    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public String formatPreview() {
        int currentYear = java.time.Year.now().getValue();
        String formatPattern = "%0" + paddingZeros + "d";
        String paddedNum = String.format(formatPattern, currentNumber + 1);
        if ("REQUISITION".equalsIgnoreCase(sequenceType) || "PURCHASE_ORDER".equalsIgnoreCase(sequenceType)) {
            return prefix + currentYear + "-" + paddedNum;
        } else {
            return prefix + paddedNum;
        }
    }
}
