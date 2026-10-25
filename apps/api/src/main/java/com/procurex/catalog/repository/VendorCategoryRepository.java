package com.procurex.catalog.repository;

import com.procurex.catalog.domain.VendorCategory;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface VendorCategoryRepository extends JpaRepository<VendorCategory, UUID> {
    List<VendorCategory> findByOrgIdAndVendorId(UUID orgId, UUID vendorId);
    List<VendorCategory> findByOrgIdAndStatus(UUID orgId, String status);
    Optional<VendorCategory> findByOrgIdAndVendorIdAndCategoryId(UUID orgId, UUID vendorId, UUID categoryId);
    boolean existsByOrgIdAndCategoryId(UUID orgId, UUID categoryId);
}
