package com.procurex.performance.dto;

import com.procurex.performance.domain.RatingTier;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class PerformanceDtos {

    public record CreateReviewRequest(
            @NotNull(message = "Vendor ID is required")
            UUID vendorId,

            @NotBlank(message = "Review period is required")
            String reviewPeriod,

            @NotNull(message = "Timeliness score is required")
            @DecimalMin(value = "0.0", inclusive = true)
            @DecimalMax(value = "100.0", inclusive = true)
            BigDecimal timelinessScore,

            @NotNull(message = "Quality score is required")
            @DecimalMin(value = "0.0", inclusive = true)
            @DecimalMax(value = "100.0", inclusive = true)
            BigDecimal qualityScore,

            @NotNull(message = "Commercial score is required")
            @DecimalMin(value = "0.0", inclusive = true)
            @DecimalMax(value = "100.0", inclusive = true)
            BigDecimal commercialScore,

            @NotNull(message = "Support score is required")
            @DecimalMin(value = "0.0", inclusive = true)
            @DecimalMax(value = "100.0", inclusive = true)
            BigDecimal supportScore,

            @NotNull(message = "Compliance score is required")
            @DecimalMin(value = "0.0", inclusive = true)
            @DecimalMax(value = "100.0", inclusive = true)
            BigDecimal complianceScore,

            String internalNotes,
            String vendorFeedback
    ) {}

    public record UpdateReviewRequest(
            @NotNull(message = "Timeliness score is required")
            @DecimalMin(value = "0.0", inclusive = true)
            @DecimalMax(value = "100.0", inclusive = true)
            BigDecimal timelinessScore,

            @NotNull(message = "Quality score is required")
            @DecimalMin(value = "0.0", inclusive = true)
            @DecimalMax(value = "100.0", inclusive = true)
            BigDecimal qualityScore,

            @NotNull(message = "Commercial score is required")
            @DecimalMin(value = "0.0", inclusive = true)
            @DecimalMax(value = "100.0", inclusive = true)
            BigDecimal commercialScore,

            @NotNull(message = "Support score is required")
            @DecimalMin(value = "0.0", inclusive = true)
            @DecimalMax(value = "100.0", inclusive = true)
            BigDecimal supportScore,

            @NotNull(message = "Compliance score is required")
            @DecimalMin(value = "0.0", inclusive = true)
            @DecimalMax(value = "100.0", inclusive = true)
            BigDecimal complianceScore,

            String internalNotes,
            String vendorFeedback
    ) {}

    public record VendorPerformanceReviewResponse(
            UUID id,
            UUID orgId,
            UUID vendorId,
            String vendorName,
            String reviewPeriod,
            String status,
            BigDecimal timelinessScore,
            BigDecimal qualityScore,
            BigDecimal commercialScore,
            BigDecimal supportScore,
            BigDecimal complianceScore,
            BigDecimal overallScore,
            RatingTier ratingTier,
            String internalNotes,
            String vendorFeedback,
            Instant publishedAt,
            String reviewerName,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record VendorScorecardResponse(
            UUID id,
            UUID vendorId,
            String vendorName,
            String reviewPeriod,
            BigDecimal timelinessScore,
            BigDecimal qualityScore,
            BigDecimal commercialScore,
            BigDecimal supportScore,
            BigDecimal complianceScore,
            BigDecimal overallScore,
            RatingTier ratingTier,
            String vendorFeedback,
            Instant publishedAt
    ) {}

    public record VendorTrendsResponse(
            UUID vendorId,
            String vendorName,
            BigDecimal averageOverallScore,
            RatingTier currentRatingTier,
            int totalReviewsCount,
            List<VendorScorecardResponse> historicalReviews
    ) {}

    public record CalculateReviewScoreRequest(
            @NotNull BigDecimal timelinessScore,
            @NotNull BigDecimal qualityScore,
            @NotNull BigDecimal commercialScore,
            @NotNull BigDecimal supportScore,
            @NotNull BigDecimal complianceScore
    ) {}

    public record CalculateReviewScoreResponse(
            BigDecimal overallScore,
            RatingTier ratingTier
    ) {}
}
