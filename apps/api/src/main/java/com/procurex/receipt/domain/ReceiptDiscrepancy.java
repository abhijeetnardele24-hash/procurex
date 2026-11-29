package com.procurex.receipt.domain;

import com.procurex.order.domain.PurchaseOrderLine;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "receipt_discrepancies")
public class ReceiptDiscrepancy {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "receipt_id", nullable = false)
    private Receipt receipt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "po_line_id", nullable = false)
    private PurchaseOrderLine poLine;

    @Enumerated(EnumType.STRING)
    @Column(name = "discrepancy_type", nullable = false, length = 50)
    private DiscrepancyType discrepancyType;

    @Column(name = "discrepant_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal discrepantQuantity;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "vendor_notified", nullable = false)
    private boolean vendorNotified = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public ReceiptDiscrepancy() {}

    public ReceiptDiscrepancy(Receipt receipt, PurchaseOrderLine poLine, DiscrepancyType discrepancyType, BigDecimal discrepantQuantity, String description) {
        this.receipt = receipt;
        this.poLine = poLine;
        this.discrepancyType = discrepancyType;
        this.discrepantQuantity = discrepantQuantity;
        this.description = description;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public Receipt getReceipt() { return receipt; }
    public void setReceipt(Receipt receipt) { this.receipt = receipt; }

    public PurchaseOrderLine getPoLine() { return poLine; }
    public void setPoLine(PurchaseOrderLine poLine) { this.poLine = poLine; }

    public DiscrepancyType getDiscrepancyType() { return discrepancyType; }
    public void setDiscrepancyType(DiscrepancyType discrepancyType) { this.discrepancyType = discrepancyType; }

    public BigDecimal getDiscrepantQuantity() { return discrepantQuantity; }
    public void setDiscrepantQuantity(BigDecimal discrepantQuantity) { this.discrepantQuantity = discrepantQuantity; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public boolean isVendorNotified() { return vendorNotified; }
    public void setVendorNotified(boolean vendorNotified) { this.vendorNotified = vendorNotified; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
