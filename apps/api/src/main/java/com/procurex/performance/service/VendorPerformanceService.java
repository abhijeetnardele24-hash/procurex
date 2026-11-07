package com.procurex.performance.service;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.performance.domain.RatingTier;
import com.procurex.performance.domain.VendorPerformanceReview;
import com.procurex.performance.dto.PerformanceDtos.*;
import com.procurex.performance.repository.VendorPerformanceReviewRepository;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.domain.VendorUser;
import com.procurex.vendor.repository.VendorRepository;
import com.procurex.vendor.repository.VendorUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class VendorPerformanceService {

    private final VendorPerformanceReviewRepository reviewRepository;
    private final VendorRepository vendorRepository;
    private final VendorUserRepository vendorUserRepository;
    private final AuditService auditService;

    public VendorPerformanceService(
            VendorPerformanceReviewRepository reviewRepository,
            VendorRepository vendorRepository,
            VendorUserRepository vendorUserRepository,
            AuditService auditService
    ) {
        this.reviewRepository = reviewRepository;
        this.vendorRepository = vendorRepository;
        this.vendorUserRepository = vendorUserRepository;
        this.auditService = auditService;
    }

    // FR-PERF-001, FR-PERF-002, FR-PERF-003: Create Performance Review
    @Transactional
    public VendorPerformanceReviewResponse createReview(UUID orgId, CreateReviewRequest req, User user) {
        enforceAdmin(user);

        Vendor vendor = vendorRepository.findByIdAndOrganizationId(req.vendorId(), orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor not found: " + req.vendorId()));

        if (reviewRepository.existsByOrgIdAndVendorIdAndReviewPeriod(orgId, vendor.getId(), req.reviewPeriod())) {
            throw new ApiException(HttpStatus.CONFLICT, "A performance review already exists for this vendor and period: " + req.reviewPeriod());
        }

        VendorPerformanceReview review = new VendorPerformanceReview(orgId, vendor, req.reviewPeriod(), user);
        review.setTimelinessScore(req.timelinessScore());
        review.setQualityScore(req.qualityScore());
        review.setCommercialScore(req.commercialScore());
        review.setSupportScore(req.supportScore());
        review.setComplianceScore(req.complianceScore());
        review.setInternalNotes(req.internalNotes());
        review.setVendorFeedback(req.vendorFeedback());
        review.recalculateOverallScore();

        VendorPerformanceReview saved = reviewRepository.save(review);

        auditService.recordEvent(
                orgId,
                "VENDOR_REVIEW_CREATED",
                user.getId(),
                user.getEmail(),
                "ADMINISTRATOR",
                "VENDOR_PERFORMANCE",
                saved.getId().toString(),
                "CREATE",
                "SUCCESS",
                "Performance review created for " + vendor.getLegalName() + " (" + req.reviewPeriod() + "): score " + saved.getOverallScore(),
                "{\"overallScore\":" + saved.getOverallScore() + ",\"ratingTier\":\"" + saved.getRatingTier() + "\"}"
        );

        return toDetailResponse(saved);
    }

    // FR-PERF-004: Publish Review & Enforce Immutability
    @Transactional
    public VendorPerformanceReviewResponse publishReview(UUID orgId, UUID reviewId, User user) {
        enforceAdmin(user);

        VendorPerformanceReview review = reviewRepository.findByIdAndOrgId(reviewId, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Review not found: " + reviewId));

        if ("PUBLISHED".equalsIgnoreCase(review.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Review is already published and immutable");
        }

        review.setStatus("PUBLISHED");
        review.setPublishedAt(Instant.now());
        VendorPerformanceReview saved = reviewRepository.save(review);

        auditService.recordEvent(
                orgId,
                "VENDOR_REVIEW_PUBLISHED",
                user.getId(),
                user.getEmail(),
                "ADMINISTRATOR",
                "VENDOR_PERFORMANCE",
                saved.getId().toString(),
                "PUBLISH",
                "SUCCESS",
                "Performance review published for " + saved.getVendor().getLegalName() + " (" + saved.getReviewPeriod() + ")",
                "{\"publishedAt\":\"" + saved.getPublishedAt() + "\"}"
        );

        return toDetailResponse(saved);
    }

    // FR-PERF-003: Pre-submission weighted score calculation
    public CalculateReviewScoreResponse calculateReviewScore(CalculateReviewScoreRequest req) {
        BigDecimal timeliness = req.timelinessScore() != null ? req.timelinessScore() : BigDecimal.ZERO;
        BigDecimal quality = req.qualityScore() != null ? req.qualityScore() : BigDecimal.ZERO;
        BigDecimal commercial = req.commercialScore() != null ? req.commercialScore() : BigDecimal.ZERO;
        BigDecimal support = req.supportScore() != null ? req.supportScore() : BigDecimal.ZERO;
        BigDecimal compliance = req.complianceScore() != null ? req.complianceScore() : BigDecimal.ZERO;

        BigDecimal overall = timeliness.multiply(new BigDecimal("0.25"))
                .add(quality.multiply(new BigDecimal("0.25")))
                .add(commercial.multiply(new BigDecimal("0.20")))
                .add(support.multiply(new BigDecimal("0.15")))
                .add(compliance.multiply(new BigDecimal("0.15")))
                .setScale(2, RoundingMode.HALF_UP);

        RatingTier tier;
        if (overall.compareTo(new BigDecimal("90.00")) >= 0) {
            tier = RatingTier.EXEMPLARY;
        } else if (overall.compareTo(new BigDecimal("80.00")) >= 0) {
            tier = RatingTier.PREFERRED;
        } else if (overall.compareTo(new BigDecimal("70.00")) >= 0) {
            tier = RatingTier.SATISFACTORY;
        } else if (overall.compareTo(new BigDecimal("60.00")) >= 0) {
            tier = RatingTier.CONDITIONAL;
        } else {
            tier = RatingTier.UNSATISFACTORY;
        }

        return new CalculateReviewScoreResponse(overall, tier);
    }

    // FR-PERF-005: Vendor Performance Trends Aggregation
    @Transactional(readOnly = true)
    public VendorTrendsResponse getVendorTrends(UUID orgId, UUID vendorId, User user) {
        if (user.getRoles().contains(Role.VENDOR_USER)) {
            UUID myVendorId = vendorUserRepository.findFirstByUserId(user.getId())
                    .map(VendorUser::getVendorId)
                    .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "User is not associated with any vendor"));
            if (!myVendorId.equals(vendorId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: Vendors may not view peer vendor performance trends");
            }
        }

        Vendor vendor = vendorRepository.findByIdAndOrganizationId(vendorId, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor not found: " + vendorId));

        List<VendorPerformanceReview> reviews = reviewRepository.findByOrgIdAndVendorIdOrderByCreatedAtDesc(orgId, vendorId);

        BigDecimal avg = BigDecimal.ZERO;
        RatingTier currentTier = RatingTier.SATISFACTORY;

        if (!reviews.isEmpty()) {
            BigDecimal sum = reviews.stream()
                    .map(VendorPerformanceReview::getOverallScore)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            avg = sum.divide(BigDecimal.valueOf(reviews.size()), 2, RoundingMode.HALF_UP);
            currentTier = reviews.get(0).getRatingTier();
        }

        List<VendorScorecardResponse> scorecards = reviews.stream()
                .filter(r -> "PUBLISHED".equalsIgnoreCase(r.getStatus()) || !user.getRoles().contains(Role.VENDOR_USER))
                .map(this::toScorecardResponse)
                .toList();

        return new VendorTrendsResponse(
                vendor.getId(),
                vendor.getLegalName(),
                avg,
                currentTier,
                reviews.size(),
                scorecards
        );
    }

    // FR-PERF-006: Vendor Self-Service Scorecard (Sanitized)
    @Transactional(readOnly = true)
    public List<VendorScorecardResponse> getMyScorecards(User user) {
        if (!user.getRoles().contains(Role.VENDOR_USER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only vendor users can access this endpoint");
        }

        UUID vendorId = vendorUserRepository.findFirstByUserId(user.getId())
                .map(VendorUser::getVendorId)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "User is not associated with any vendor"));

        return reviewRepository.findByVendorIdAndStatusOrderByPublishedAtDesc(vendorId, "PUBLISHED").stream()
                .map(this::toScorecardResponse)
                .toList();
    }

    // List reviews for a vendor (Internal Staff)
    @Transactional(readOnly = true)
    public List<VendorPerformanceReviewResponse> listReviews(UUID orgId, UUID vendorId, User user) {
        enforceInternalStaff(user);
        return reviewRepository.findByOrgIdAndVendorIdOrderByCreatedAtDesc(orgId, vendorId).stream()
                .map(this::toDetailResponse)
                .toList();
    }

    private void enforceAdmin(User user) {
        if (!user.getRoles().contains(Role.ADMINISTRATOR)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only administrators can perform this action");
        }
    }

    private void enforceInternalStaff(User user) {
        if (user.getRoles().contains(Role.VENDOR_USER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Vendor users cannot view internal review records");
        }
    }

    private VendorPerformanceReviewResponse toDetailResponse(VendorPerformanceReview r) {
        return new VendorPerformanceReviewResponse(
                r.getId(),
                r.getOrgId(),
                r.getVendor().getId(),
                r.getVendor().getLegalName(),
                r.getReviewPeriod(),
                r.getStatus(),
                r.getTimelinessScore(),
                r.getQualityScore(),
                r.getCommercialScore(),
                r.getSupportScore(),
                r.getComplianceScore(),
                r.getOverallScore(),
                r.getRatingTier(),
                r.getInternalNotes(),
                r.getVendorFeedback(),
                r.getPublishedAt(),
                r.getReviewer().getFirstName() + " " + r.getReviewer().getLastName(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }

    private VendorScorecardResponse toScorecardResponse(VendorPerformanceReview r) {
        return new VendorScorecardResponse(
                r.getId(),
                r.getVendor().getId(),
                r.getVendor().getLegalName(),
                r.getReviewPeriod(),
                r.getTimelinessScore(),
                r.getQualityScore(),
                r.getCommercialScore(),
                r.getSupportScore(),
                r.getComplianceScore(),
                r.getOverallScore(),
                r.getRatingTier(),
                r.getVendorFeedback(),
                r.getPublishedAt()
        );
    }
}
