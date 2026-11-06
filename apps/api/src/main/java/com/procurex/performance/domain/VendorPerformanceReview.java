package com.procurex.performance.domain;

import com.procurex.identity.domain.User;
import com.procurex.vendor.domain.Vendor;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "vendor_performance_reviews")
public class VendorPerformanceReview {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false)
    private Vendor vendor;

    @Column(name = "review_period", nullable = false, length = 50)
    private String reviewPeriod;

    @Column(nullable = false, length = 20)
    private String status = "DRAFT";

    @Column(name = "timeliness_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal timelinessScore = BigDecimal.ZERO;

    @Column(name = "quality_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal qualityScore = BigDecimal.ZERO;

    @Column(name = "commercial_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal commercialScore = BigDecimal.ZERO;

    @Column(name = "support_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal supportScore = BigDecimal.ZERO;

    @Column(name = "compliance_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal complianceScore = BigDecimal.ZERO;

    @Column(name = "overall_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal overallScore = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "rating_tier", nullable = false, length = 30)
    private RatingTier ratingTier = RatingTier.SATISFACTORY;

    @Column(name = "internal_notes", columnDefinition = "TEXT")
    private String internalNotes;

    @Column(name = "vendor_feedback", columnDefinition = "TEXT")
    private String vendorFeedback;

    @Column(name = "published_at")
    private Instant publishedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewer_id", nullable = false)
    private User reviewer;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public VendorPerformanceReview() {}

    public VendorPerformanceReview(UUID orgId, Vendor vendor, String reviewPeriod, User reviewer) {
        this.orgId = orgId;
        this.vendor = vendor;
        this.reviewPeriod = reviewPeriod;
        this.reviewer = reviewer;
    }

    public void recalculateOverallScore() {
        BigDecimal time = this.timelinessScore != null ? this.timelinessScore : BigDecimal.ZERO;
        BigDecimal qual = this.qualityScore != null ? this.qualityScore : BigDecimal.ZERO;
        BigDecimal comm = this.commercialScore != null ? this.commercialScore : BigDecimal.ZERO;
        BigDecimal supp = this.supportScore != null ? this.supportScore : BigDecimal.ZERO;
        BigDecimal comp = this.complianceScore != null ? this.complianceScore : BigDecimal.ZERO;

        BigDecimal weighted = time.multiply(new BigDecimal("0.25"))
                .add(qual.multiply(new BigDecimal("0.25")))
                .add(comm.multiply(new BigDecimal("0.20")))
                .add(supp.multiply(new BigDecimal("0.15")))
                .add(comp.multiply(new BigDecimal("0.15")));

        this.overallScore = weighted.setScale(2, RoundingMode.HALF_UP);

        if (this.overallScore.compareTo(new BigDecimal("90.00")) >= 0) {
            this.ratingTier = RatingTier.EXEMPLARY;
        } else if (this.overallScore.compareTo(new BigDecimal("80.00")) >= 0) {
            this.ratingTier = RatingTier.PREFERRED;
        } else if (this.overallScore.compareTo(new BigDecimal("70.00")) >= 0) {
            this.ratingTier = RatingTier.SATISFACTORY;
        } else if (this.overallScore.compareTo(new BigDecimal("60.00")) >= 0) {
            this.ratingTier = RatingTier.CONDITIONAL;
        } else {
            this.ratingTier = RatingTier.UNSATISFACTORY;
        }
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getOrgId() { return orgId; }
    public void setOrgId(UUID orgId) { this.orgId = orgId; }

    public Vendor getVendor() { return vendor; }
    public void setVendor(Vendor vendor) { this.vendor = vendor; }

    public String getReviewPeriod() { return reviewPeriod; }
    public void setReviewPeriod(String reviewPeriod) { this.reviewPeriod = reviewPeriod; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public BigDecimal getTimelinessScore() { return timelinessScore; }
    public void setTimelinessScore(BigDecimal timelinessScore) {
        this.timelinessScore = timelinessScore;
        recalculateOverallScore();
    }

    public BigDecimal getQualityScore() { return qualityScore; }
    public void setQualityScore(BigDecimal qualityScore) {
        this.qualityScore = qualityScore;
        recalculateOverallScore();
    }

    public BigDecimal getCommercialScore() { return commercialScore; }
    public void setCommercialScore(BigDecimal commercialScore) {
        this.commercialScore = commercialScore;
        recalculateOverallScore();
    }

    public BigDecimal getSupportScore() { return supportScore; }
    public void setSupportScore(BigDecimal supportScore) {
        this.supportScore = supportScore;
        recalculateOverallScore();
    }

    public BigDecimal getComplianceScore() { return complianceScore; }
    public void setComplianceScore(BigDecimal complianceScore) {
        this.complianceScore = complianceScore;
        recalculateOverallScore();
    }

    public BigDecimal getOverallScore() { return overallScore; }
    public void setOverallScore(BigDecimal overallScore) { this.overallScore = overallScore; }

    public RatingTier getRatingTier() { return ratingTier; }
    public void setRatingTier(RatingTier ratingTier) { this.ratingTier = ratingTier; }

    public String getInternalNotes() { return internalNotes; }
    public void setInternalNotes(String internalNotes) { this.internalNotes = internalNotes; }

    public String getVendorFeedback() { return vendorFeedback; }
    public void setVendorFeedback(String vendorFeedback) { this.vendorFeedback = vendorFeedback; }

    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }

    public User getReviewer() { return reviewer; }
    public void setReviewer(User reviewer) { this.reviewer = reviewer; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
