package com.procurex.receipt.repository;

import com.procurex.receipt.domain.ReceiptDiscrepancy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ReceiptDiscrepancyRepository extends JpaRepository<ReceiptDiscrepancy, UUID> {
    List<ReceiptDiscrepancy> findByReceiptId(UUID receiptId);
}
