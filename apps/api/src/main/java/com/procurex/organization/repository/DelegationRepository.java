package com.procurex.organization.repository;

import com.procurex.organization.domain.Delegation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DelegationRepository extends JpaRepository<Delegation, UUID> {
    List<Delegation> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
    List<Delegation> findByOrganizationIdAndDelegatorUserIdOrderByCreatedAtDesc(UUID organizationId, UUID delegatorUserId);
    List<Delegation> findByOrganizationIdAndDelegateeUserIdOrderByCreatedAtDesc(UUID organizationId, UUID delegateeUserId);

    @Query("SELECT d FROM Delegation d WHERE d.organizationId = :organizationId AND d.delegatorUserId = :delegatorId AND d.delegateeUserId = :delegateeId AND d.status = 'ACTIVE' AND :now >= d.startTime AND :now <= d.endTime")
    Optional<Delegation> findActiveDelegation(
        @Param("organizationId") UUID organizationId,
        @Param("delegatorId") UUID delegatorId,
        @Param("delegateeId") UUID delegateeId,
        @Param("now") Instant now
    );
}
