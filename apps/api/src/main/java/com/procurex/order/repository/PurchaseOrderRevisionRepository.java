package com.procurex.order.repository;

import com.procurex.order.domain.PurchaseOrderRevision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface PurchaseOrderRevisionRepository extends JpaRepository<PurchaseOrderRevision, UUID> {
    List<PurchaseOrderRevision> findByPurchaseOrderIdOrderByRevisionNumberDesc(UUID poId);
}
