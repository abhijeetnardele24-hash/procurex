package com.procurex.sourcing.repository;

import com.procurex.sourcing.domain.RfqVendorInvitation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RfqVendorInvitationRepository extends JpaRepository<RfqVendorInvitation, UUID> {
    List<RfqVendorInvitation> findByRfqId(UUID rfqId);

    Optional<RfqVendorInvitation> findByRfqIdAndVendorId(UUID rfqId, UUID vendorId);

    boolean existsByRfqIdAndVendorId(UUID rfqId, UUID vendorId);

    Optional<RfqVendorInvitation> findByInvitationToken(String invitationToken);
}
