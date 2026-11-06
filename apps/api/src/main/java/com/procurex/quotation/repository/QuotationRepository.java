package com.procurex.quotation.repository;

import com.procurex.quotation.domain.Quotation;
import com.procurex.quotation.domain.QuotationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface QuotationRepository extends JpaRepository<Quotation, UUID> {
    Optional<Quotation> findByRfqIdAndVendorId(UUID rfqId, UUID vendorId);
    List<Quotation> findByRfqId(UUID rfqId);
    List<Quotation> findByVendorId(UUID vendorId);
    Page<Quotation> findByVendorId(UUID vendorId, Pageable pageable);
    boolean existsByRfqIdAndVendorId(UUID rfqId, UUID vendorId);
    List<Quotation> findByRfqIdAndStatus(UUID rfqId, QuotationStatus status);
}
