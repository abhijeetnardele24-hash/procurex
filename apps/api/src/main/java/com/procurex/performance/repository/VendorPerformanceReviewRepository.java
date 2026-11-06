package com.procurex.performance.repository;

import com.procurex.performance.domain.VendorPerformanceReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VendorPerformanceReviewRepository extends JpaRepository<VendorPerformanceReview, UUID> {
    Optional<VendorPerformanceReview> findByIdAndOrgId(UUID id, UUID orgId);
    List<VendorPerformanceReview> findByOrgIdAndVendorIdOrderByCreatedAtDesc(UUID orgId, UUID vendorId);
    List<VendorPerformanceReview> findByVendorIdAndStatusOrderByPublishedAtDesc(UUID vendorId, String status);
    boolean existsByOrgIdAndVendorIdAndReviewPeriod(UUID orgId, UUID vendorId, String reviewPeriod);
}
