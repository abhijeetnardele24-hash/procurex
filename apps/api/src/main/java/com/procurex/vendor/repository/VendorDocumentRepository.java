package com.procurex.vendor.repository;

import com.procurex.vendor.domain.VendorDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VendorDocumentRepository extends JpaRepository<VendorDocument, UUID> {
    List<VendorDocument> findByVendorIdOrderByCreatedAtDesc(UUID vendorId);
    List<VendorDocument> findByVendorIdAndVerificationStatusOrderByCreatedAtDesc(UUID vendorId, String verificationStatus);
    Optional<VendorDocument> findByIdAndVendorId(UUID id, UUID vendorId);

    @Query("SELECT d FROM VendorDocument d WHERE d.expirationDate IS NOT NULL AND d.expirationDate <= :threshold AND d.verificationStatus = 'VERIFIED'")
    List<VendorDocument> findExpiringOrExpiredDocuments(@Param("threshold") LocalDate threshold);
}
