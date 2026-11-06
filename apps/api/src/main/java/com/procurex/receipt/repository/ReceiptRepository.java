package com.procurex.receipt.repository;

import com.procurex.receipt.domain.Receipt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReceiptRepository extends JpaRepository<Receipt, UUID> {
    Optional<Receipt> findByIdAndOrgId(UUID id, UUID orgId);

    @Query("SELECT r FROM Receipt r WHERE r.purchaseOrder.id = :poId ORDER BY r.receivedAt DESC")
    List<Receipt> findByPoIdOrderByReceivedAtDesc(@Param("poId") UUID poId);

    List<Receipt> findByOrgIdOrderByReceivedAtDesc(UUID orgId);
}

