package com.procurex.evaluation.repository;

import com.procurex.evaluation.domain.QuotationEvaluation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface QuotationEvaluationRepository extends JpaRepository<QuotationEvaluation, UUID> {
    List<QuotationEvaluation> findByRfqId(UUID rfqId);
    List<QuotationEvaluation> findByQuotationId(UUID quotationId);
    Optional<QuotationEvaluation> findByRfqIdAndQuotationIdAndEvaluatorId(UUID rfqId, UUID quotationId, UUID evaluatorId);
}
