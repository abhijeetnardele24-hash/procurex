package com.procurex.identity.repository;

import com.procurex.identity.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByOrganizationIdAndNormalizedEmail(UUID organizationId, String normalizedEmail);
    Optional<User> findByNormalizedEmail(String normalizedEmail);
    Optional<User> findByIdAndOrganizationId(UUID id, UUID organizationId);
    boolean existsByOrganizationIdAndNormalizedEmail(UUID organizationId, String normalizedEmail);
    Page<User> findByOrganizationId(UUID organizationId, Pageable pageable);
}
