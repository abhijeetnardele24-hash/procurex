package com.procurex.identity.repository;

import com.procurex.identity.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByOrganizationIdAndNormalizedEmail(UUID organizationId, String normalizedEmail);
    Optional<User> findByNormalizedEmail(String normalizedEmail);
    Optional<User> findByIdAndOrganizationId(UUID id, UUID organizationId);
    boolean existsByOrganizationIdAndNormalizedEmail(UUID organizationId, String normalizedEmail);
    List<User> findByOrganizationIdOrderByFirstNameAscLastNameAsc(UUID organizationId);
    Page<User> findByOrganizationId(UUID organizationId, Pageable pageable);
    long countByOrganizationIdAndRolesContainingAndStatus(UUID organizationId, com.procurex.identity.domain.Role role, String status);
    List<User> findByOrganizationIdAndRolesContainingAndStatus(UUID organizationId, com.procurex.identity.domain.Role role, String status);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") UUID id);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.data.jpa.repository.Query("UPDATE User u SET u.mfaLastTotpStep = :matchedStep WHERE u.id = :userId AND (u.mfaLastTotpStep IS NULL OR u.mfaLastTotpStep < :matchedStep)")
    int claimTotpStep(@org.springframework.data.repository.query.Param("userId") UUID userId, @org.springframework.data.repository.query.Param("matchedStep") Long matchedStep);
}
