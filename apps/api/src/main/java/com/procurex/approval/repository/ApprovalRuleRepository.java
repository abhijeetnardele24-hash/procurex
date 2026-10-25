package com.procurex.approval.repository;

import com.procurex.approval.domain.ApprovalRule;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ApprovalRuleRepository extends JpaRepository<ApprovalRule, UUID> {
    List<ApprovalRule> findByOrgIdAndStatusOrderByStepOrderAsc(UUID orgId, String status);
    List<ApprovalRule> findByOrgIdOrderByStepOrderAsc(UUID orgId);
    Optional<ApprovalRule> findByOrgIdAndId(UUID orgId, UUID id);
    boolean existsByOrgIdAndDepartmentId(UUID orgId, UUID departmentId);
    boolean existsByOrgIdAndCategoryId(UUID orgId, UUID categoryId);
}
