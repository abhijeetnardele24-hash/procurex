package com.procurex.vendor.repository;

import com.procurex.vendor.domain.VendorBankDetails;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface VendorBankDetailsRepository extends JpaRepository<VendorBankDetails, UUID> {
    Optional<VendorBankDetails> findByVendorId(UUID vendorId);
    boolean existsByVendorId(UUID vendorId);
}
