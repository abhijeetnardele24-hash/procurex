package com.procurex.vendor.repository;

import com.procurex.vendor.domain.VendorInvitation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VendorInvitationRepository extends JpaRepository<VendorInvitation, UUID> {
    Optional<VendorInvitation> findByTokenHash(String tokenHash);
    List<VendorInvitation> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
    List<VendorInvitation> findByOrganizationIdAndStatusOrderByCreatedAtDesc(UUID organizationId, String status);
    Optional<VendorInvitation> findByOrganizationIdAndEmailAndStatus(UUID organizationId, String email, String status);
}
