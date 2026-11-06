package com.procurex.order.repository;

import com.procurex.order.domain.PoStatus;
import com.procurex.order.domain.PurchaseOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, UUID> {
    Optional<PurchaseOrder> findByIdAndOrgId(UUID id, UUID orgId);
    Optional<PurchaseOrder> findByPoNumberAndOrgId(String poNumber, UUID orgId);
    List<PurchaseOrder> findByOrgIdOrderByCreatedAtDesc(UUID orgId);
    List<PurchaseOrder> findByVendorIdOrderByCreatedAtDesc(UUID vendorId);
    List<PurchaseOrder> findByOrgIdAndStatusOrderByCreatedAtDesc(UUID orgId, PoStatus status);
    boolean existsByRfqId(UUID rfqId);
}
