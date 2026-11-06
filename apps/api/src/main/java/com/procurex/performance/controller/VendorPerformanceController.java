package com.procurex.performance.controller;

import com.procurex.identity.domain.User;
import com.procurex.performance.dto.PerformanceDtos.*;
import com.procurex.performance.service.VendorPerformanceService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
public class VendorPerformanceController {

    private final VendorPerformanceService performanceService;

    public VendorPerformanceController(VendorPerformanceService performanceService) {
        this.performanceService = performanceService;
    }

    // FR-PERF-001..003: Create Performance Review
    @PostMapping("/api/v1/vendors/{vendorId}/reviews")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<VendorPerformanceReviewResponse> createReview(
            @PathVariable UUID vendorId,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody CreateReviewRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(performanceService.createReview(user.getOrganizationId(), req, user));
    }

    // FR-PERF-004: Publish Review
    @PostMapping("/api/v1/vendors/{vendorId}/reviews/{reviewId}/publish")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<VendorPerformanceReviewResponse> publishReview(
            @PathVariable UUID vendorId,
            @PathVariable UUID reviewId,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(performanceService.publishReview(user.getOrganizationId(), reviewId, user));
    }

    // FR-PERF-005: Vendor Trends Aggregation
    @GetMapping("/api/v1/vendors/{vendorId}/trends")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER')")
    public ResponseEntity<VendorTrendsResponse> getVendorTrends(
            @PathVariable UUID vendorId,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(performanceService.getVendorTrends(user.getOrganizationId(), vendorId, user));
    }

    // FR-PERF-006: Vendor Self-Service Scorecard
    @GetMapping("/api/v1/vendors/me/scorecards")
    @PreAuthorize("hasRole('VENDOR_USER')")
    public ResponseEntity<List<VendorScorecardResponse>> getMyScorecards(
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(performanceService.getMyScorecards(user));
    }

    // List Reviews (Internal Staff)
    @GetMapping("/api/v1/vendors/{vendorId}/reviews")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER', 'REQUESTER')")
    public ResponseEntity<List<VendorPerformanceReviewResponse>> listReviews(
            @PathVariable UUID vendorId,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(performanceService.listReviews(user.getOrganizationId(), vendorId, user));
    }
}
