package com.procurex.organization.repository;

import com.procurex.organization.domain.Department;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DepartmentRepository extends JpaRepository<Department, UUID> {
    List<Department> findByOrganizationIdOrderByCodeAsc(UUID organizationId);
    List<Department> findByOrganizationIdAndStatus(UUID organizationId, String status);
    Optional<Department> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<Department> findByOrganizationIdAndCode(UUID organizationId, String code);
    boolean existsByOrganizationIdAndCode(UUID organizationId, String code);
}
