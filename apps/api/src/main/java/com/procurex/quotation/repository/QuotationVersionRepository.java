package com.procurex.quotation.repository;

import com.procurex.quotation.domain.QuotationVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface QuotationVersionRepository extends JpaRepository<QuotationVersion, UUID> {
    List<QuotationVersion> findByQuotationIdOrderByVersionNumberDesc(UUID quotationId);
}
