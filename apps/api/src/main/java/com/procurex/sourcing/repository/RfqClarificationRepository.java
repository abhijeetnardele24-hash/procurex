package com.procurex.sourcing.repository;

import com.procurex.sourcing.domain.RfqClarification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface RfqClarificationRepository extends JpaRepository<RfqClarification, UUID> {
    List<RfqClarification> findByRfqIdOrderByCreatedAtAsc(UUID rfqId);

    List<RfqClarification> findByRfqIdAndIsBroadcastTrueOrderByCreatedAtAsc(UUID rfqId);

    List<RfqClarification> findByRfqIdAndVendorIdOrderByCreatedAtAsc(UUID rfqId, UUID vendorId);

    @org.springframework.data.jpa.repository.Query("SELECT c FROM RfqClarification c WHERE c.rfq.id = :rfqId AND (c.isBroadcast = true OR c.vendorId = :vendorId) ORDER BY c.createdAt ASC")
    List<RfqClarification> findPublicAndVendorClarifications(UUID rfqId, UUID vendorId);
}
