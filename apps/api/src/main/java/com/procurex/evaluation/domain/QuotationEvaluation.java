package com.procurex.evaluation.domain;

import com.procurex.identity.domain.User;
import com.procurex.quotation.domain.Quotation;
import com.procurex.sourcing.domain.Rfq;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "quotation_evaluations")
public class QuotationEvaluation {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rfq_id", nullable = false)
    private Rfq rfq;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quotation_id", nullable = false)
    private Quotation quotation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evaluator_id", nullable = false)
    private User evaluator;

    @Column(name = "technical_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal technicalScore = BigDecimal.ZERO;

    @Column(name = "commercial_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal commercialScore = BigDecimal.ZERO;

    @Column(name = "delivery_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal deliveryScore = BigDecimal.ZERO;

    @Column(name = "quality_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal qualityScore = BigDecimal.ZERO;

    @Column(name = "composite_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal compositeScore = BigDecimal.ZERO;

    @Column(name = "evaluator_comments", columnDefinition = "TEXT")
    private String evaluatorComments;

    @Column(name = "exchange_rate", precision = 15, scale = 6)
    private BigDecimal exchangeRate;

    @Column(name = "exchange_rate_source", length = 100)
    private String exchangeRateSource;

    @Column(name = "exchange_rate_date")
    private java.time.LocalDate exchangeRateDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public QuotationEvaluation() {}

    public QuotationEvaluation(Rfq rfq, Quotation quotation, User evaluator) {
        this.rfq = rfq;
        this.quotation = quotation;
        this.evaluator = evaluator;
    }

    public void calculateCompositeScore() {
        // Formula: Commercial 40%, Technical 30%, Delivery 20%, Quality 10%
        BigDecimal comm = this.commercialScore != null ? this.commercialScore : BigDecimal.ZERO;
        BigDecimal tech = this.technicalScore != null ? this.technicalScore : BigDecimal.ZERO;
        BigDecimal del = this.deliveryScore != null ? this.deliveryScore : BigDecimal.ZERO;
        BigDecimal qual = this.qualityScore != null ? this.qualityScore : BigDecimal.ZERO;

        BigDecimal weighted = comm.multiply(new BigDecimal("0.40"))
                .add(tech.multiply(new BigDecimal("0.30")))
                .add(del.multiply(new BigDecimal("0.20")))
                .add(qual.multiply(new BigDecimal("0.10")));

        this.compositeScore = weighted.setScale(2, RoundingMode.HALF_UP);
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public Rfq getRfq() { return rfq; }
    public void setRfq(Rfq rfq) { this.rfq = rfq; }

    public Quotation getQuotation() { return quotation; }
    public void setQuotation(Quotation quotation) { this.quotation = quotation; }

    public User getEvaluator() { return evaluator; }
    public void setEvaluator(User evaluator) { this.evaluator = evaluator; }

    public BigDecimal getTechnicalScore() { return technicalScore; }
    public void setTechnicalScore(BigDecimal technicalScore) {
        this.technicalScore = technicalScore;
        calculateCompositeScore();
    }

    public BigDecimal getCommercialScore() { return commercialScore; }
    public void setCommercialScore(BigDecimal commercialScore) {
        this.commercialScore = commercialScore;
        calculateCompositeScore();
    }

    public BigDecimal getDeliveryScore() { return deliveryScore; }
    public void setDeliveryScore(BigDecimal deliveryScore) {
        this.deliveryScore = deliveryScore;
        calculateCompositeScore();
    }

    public BigDecimal getQualityScore() { return qualityScore; }
    public void setQualityScore(BigDecimal qualityScore) {
        this.qualityScore = qualityScore;
        calculateCompositeScore();
    }

    public BigDecimal getCompositeScore() { return compositeScore; }
    public void setCompositeScore(BigDecimal compositeScore) { this.compositeScore = compositeScore; }

    public String getEvaluatorComments() { return evaluatorComments; }
    public void setEvaluatorComments(String evaluatorComments) { this.evaluatorComments = evaluatorComments; }

    public BigDecimal getExchangeRate() { return exchangeRate; }
    public void setExchangeRate(BigDecimal exchangeRate) { this.exchangeRate = exchangeRate; }

    public String getExchangeRateSource() { return exchangeRateSource; }
    public void setExchangeRateSource(String exchangeRateSource) { this.exchangeRateSource = exchangeRateSource; }

    public java.time.LocalDate getExchangeRateDate() { return exchangeRateDate; }
    public void setExchangeRateDate(java.time.LocalDate exchangeRateDate) { this.exchangeRateDate = exchangeRateDate; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
