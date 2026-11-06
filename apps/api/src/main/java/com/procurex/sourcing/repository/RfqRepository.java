package com.procurex.sourcing.repository;

import com.procurex.sourcing.domain.Rfq;
import com.procurex.sourcing.domain.RfqStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RfqRepository extends JpaRepository<Rfq, UUID> {
    Optional<Rfq> findByIdAndOrgId(UUID id, UUID orgId);

    Page<Rfq> findByOrgId(UUID orgId, Pageable pageable);

    Page<Rfq> findByOrgIdAndStatus(UUID orgId, RfqStatus status, Pageable pageable);

    boolean existsByOrgIdAndRfqNumber(UUID orgId, String rfqNumber);

    @Query("SELECT r FROM Rfq r JOIN r.invitations inv WHERE inv.vendorId = :vendorId AND r.status IN ('OPEN', 'CLOSED', 'EVALUATING', 'AWARDED', 'NO_AWARD')")
    List<Rfq> findByInvitedVendorId(@Param("vendorId") UUID vendorId);
}
