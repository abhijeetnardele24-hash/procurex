package com.procurex.vendor.repository;

import com.procurex.vendor.domain.Vendor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VendorRepository extends JpaRepository<Vendor, UUID>, JpaSpecificationExecutor<Vendor> {
    List<Vendor> findByOrganizationIdOrderByNameAsc(UUID organizationId);
    List<Vendor> findByOrganizationIdAndStatusOrderByNameAsc(UUID organizationId, String status);
    Optional<Vendor> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<Vendor> findByOrganizationIdAndVendorCode(UUID organizationId, String vendorCode);
    boolean existsByOrganizationIdAndNormalizedTaxId(UUID organizationId, String normalizedTaxId);
    boolean existsByOrganizationIdAndNormalizedName(UUID organizationId, String normalizedName);
    Optional<Vendor> findByOrganizationIdAndNormalizedTaxId(UUID organizationId, String normalizedTaxId);
}
