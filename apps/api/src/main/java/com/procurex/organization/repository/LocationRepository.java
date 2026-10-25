package com.procurex.organization.repository;

import com.procurex.organization.domain.Location;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface LocationRepository extends JpaRepository<Location, UUID> {
    List<Location> findByOrganizationIdOrderByCodeAsc(UUID organizationId);
    List<Location> findByOrganizationIdAndStatusOrderByCodeAsc(UUID organizationId, String status);
    Optional<Location> findByOrganizationIdAndCode(UUID organizationId, String code);
    Optional<Location> findByOrganizationIdAndId(UUID organizationId, UUID id);
    boolean existsByOrganizationIdAndCode(UUID organizationId, String code);
}
