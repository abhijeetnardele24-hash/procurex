package com.procurex.receipt.repository;

import com.procurex.receipt.domain.Receipt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReceiptRepository extends JpaRepository<Receipt, UUID> {
    Optional<Receipt> findByIdAndOrgId(UUID id, UUID orgId);
    List<Receipt> findByPoIdOrderByReceivedAtDesc(UUID poId);
    List<Receipt> findByOrgIdOrderByReceivedAtDesc(UUID orgId);
}
