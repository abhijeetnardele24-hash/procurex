package com.procurex.evaluation.domain;

import com.procurex.identity.domain.User;
import com.procurex.quotation.domain.Quotation;
import com.procurex.sourcing.domain.Rfq;
import com.procurex.vendor.domain.Vendor;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sourcing_awards")
public class SourcingAward {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rfq_id", nullable = false, unique = true)
    private Rfq rfq;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "quotation_id")
    private Quotation quotation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendor_id")
    private Vendor vendor;

    @Enumerated(EnumType.STRING)
    @Column(name = "award_type", nullable = false, length = 20)
    private AwardType awardType = AwardType.FULL_AWARD;

    @Column(name = "awarded_amount", precision = 15, scale = 4)
    private BigDecimal awardedAmount;

    @Column(nullable = false, length = 3)
    private String currency = "USD";

    @Column(name = "is_lowest_price", nullable = false)
    private boolean isLowestPrice = true;

    @Column(name = "non_lowest_justification", columnDefinition = "TEXT")
    private String nonLowestJustification;

    @Column(name = "exchange_rate", precision = 15, scale = 6)
    private BigDecimal exchangeRate;

    @Column(name = "exchange_rate_source", length = 100)
    private String exchangeRateSource;

    @Column(name = "exchange_rate_date")
    private java.time.LocalDate exchangeRateDate;

    @Column(name = "decision_rationale", nullable = false, columnDefinition = "TEXT")
    private String decisionRationale;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "authorized_by", nullable = false)
    private User authorizedBy;

    @Column(name = "authorized_at", nullable = false, updatable = false)
    private Instant authorizedAt = Instant.now();

    public SourcingAward() {}

    public SourcingAward(Rfq rfq, Quotation quotation, Vendor vendor, AwardType awardType, BigDecimal awardedAmount, String currency, String decisionRationale, User authorizedBy) {
        this.rfq = rfq;
        this.quotation = quotation;
        this.vendor = vendor;
        this.awardType = awardType;
        this.awardedAmount = awardedAmount;
        this.currency = currency != null ? currency : "USD";
        this.decisionRationale = decisionRationale;
        this.authorizedBy = authorizedBy;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public Rfq getRfq() { return rfq; }
    public void setRfq(Rfq rfq) { this.rfq = rfq; }

    public Quotation getQuotation() { return quotation; }
    public void setQuotation(Quotation quotation) { this.quotation = quotation; }

    public Vendor getVendor() { return vendor; }
    public void setVendor(Vendor vendor) { this.vendor = vendor; }

    public AwardType getAwardType() { return awardType; }
    public void setAwardType(AwardType awardType) { this.awardType = awardType; }

    public BigDecimal getAwardedAmount() { return awardedAmount; }
    public void setAwardedAmount(BigDecimal awardedAmount) { this.awardedAmount = awardedAmount; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public boolean isLowestPrice() { return isLowestPrice; }
    public void setLowestPrice(boolean lowestPrice) { isLowestPrice = lowestPrice; }

    public String getNonLowestJustification() { return nonLowestJustification; }
    public void setNonLowestJustification(String nonLowestJustification) { this.nonLowestJustification = nonLowestJustification; }

    public BigDecimal getExchangeRate() { return exchangeRate; }
    public void setExchangeRate(BigDecimal exchangeRate) { this.exchangeRate = exchangeRate; }

    public String getExchangeRateSource() { return exchangeRateSource; }
    public void setExchangeRateSource(String exchangeRateSource) { this.exchangeRateSource = exchangeRateSource; }

    public java.time.LocalDate getExchangeRateDate() { return exchangeRateDate; }
    public void setExchangeRateDate(java.time.LocalDate exchangeRateDate) { this.exchangeRateDate = exchangeRateDate; }

    public String getDecisionRationale() { return decisionRationale; }
    public void setDecisionRationale(String decisionRationale) { this.decisionRationale = decisionRationale; }

    public User getAuthorizedBy() { return authorizedBy; }
    public void setAuthorizedBy(User authorizedBy) { this.authorizedBy = authorizedBy; }

    public Instant getAuthorizedAt() { return authorizedAt; }
    public void setAuthorizedAt(Instant authorizedAt) { this.authorizedAt = authorizedAt; }
}
