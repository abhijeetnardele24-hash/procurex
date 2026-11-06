package com.procurex.receipt.repository;

import com.procurex.receipt.domain.ReceiptLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ReceiptLineRepository extends JpaRepository<ReceiptLine, UUID> {
    List<ReceiptLine> findByReceiptId(UUID receiptId);
    List<ReceiptLine> findByPoLineId(UUID poLineId);
}
