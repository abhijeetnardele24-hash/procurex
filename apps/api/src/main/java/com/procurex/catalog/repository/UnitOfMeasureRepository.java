package com.procurex.catalog.repository;

import com.procurex.catalog.domain.UnitOfMeasure;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UnitOfMeasureRepository extends JpaRepository<UnitOfMeasure, UUID> {
    List<UnitOfMeasure> findByOrgIdOrderByCodeAsc(UUID orgId);
    List<UnitOfMeasure> findByOrgIdAndStatusOrderByCodeAsc(UUID orgId, String status);
    Optional<UnitOfMeasure> findByOrgIdAndId(UUID orgId, UUID id);
    Optional<UnitOfMeasure> findByOrgIdAndCode(UUID orgId, String code);
    boolean existsByOrgIdAndCode(UUID orgId, String code);
}
