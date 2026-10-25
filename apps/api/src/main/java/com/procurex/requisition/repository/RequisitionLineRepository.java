package com.procurex.requisition.repository;

import com.procurex.requisition.domain.RequisitionLine;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RequisitionLineRepository extends JpaRepository<RequisitionLine, UUID> {
    List<RequisitionLine> findByRequisitionIdOrderByLineNumberAsc(UUID requisitionId);
    boolean existsByCategoryId(UUID categoryId);
    boolean existsByUomId(UUID uomId);
    boolean existsByCatalogItemId(UUID catalogItemId);
}
