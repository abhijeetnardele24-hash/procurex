package com.procurex.organization.repository;

import com.procurex.organization.domain.UserInvitation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserInvitationRepository extends JpaRepository<UserInvitation, UUID> {
    Optional<UserInvitation> findByTokenHash(String tokenHash);
    Optional<UserInvitation> findByOrganizationIdAndEmailAndStatus(UUID organizationId, String email, String status);
    List<UserInvitation> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
    List<UserInvitation> findByOrganizationIdAndStatusOrderByCreatedAtDesc(UUID organizationId, String status);
}
