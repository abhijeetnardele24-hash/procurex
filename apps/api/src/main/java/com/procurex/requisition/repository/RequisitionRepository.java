package com.procurex.requisition.repository;

import com.procurex.requisition.domain.Requisition;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface RequisitionRepository extends JpaRepository<Requisition, UUID>, JpaSpecificationExecutor<Requisition> {
    Optional<Requisition> findByOrgIdAndId(UUID orgId, UUID id);
    Optional<Requisition> findByOrgIdAndRequisitionNumber(UUID orgId, String requisitionNumber);
    List<Requisition> findByOrgIdAndRequesterIdOrderByCreatedAtDesc(UUID orgId, UUID requesterId);
    Page<Requisition> findAll(Specification<Requisition> spec, Pageable pageable);
    boolean existsByOrgIdAndRequisitionNumber(UUID orgId, String requisitionNumber);
    boolean existsByOrgIdAndDepartmentId(UUID orgId, UUID departmentId);
    boolean existsByOrgIdAndLocationId(UUID orgId, UUID locationId);
}
