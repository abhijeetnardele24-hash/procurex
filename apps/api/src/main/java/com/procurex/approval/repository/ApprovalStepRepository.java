package com.procurex.approval.repository;

import com.procurex.approval.domain.ApprovalStep;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ApprovalStepRepository extends JpaRepository<ApprovalStep, UUID> {
    List<ApprovalStep> findByInstanceIdOrderByStepOrderAsc(UUID instanceId);
    Optional<ApprovalStep> findByInstanceIdAndStepOrder(UUID instanceId, int stepOrder);

    @Query("SELECT s FROM ApprovalStep s JOIN s.instance i WHERE i.orgId = :orgId AND s.status = 'IN_PROGRESS' AND s.dueDate < :now")
    List<ApprovalStep> findOverdueSteps(@Param("orgId") UUID orgId, @Param("now") Instant now);

    @Query("SELECT s FROM ApprovalStep s JOIN s.instance i WHERE i.orgId = :orgId AND s.status = 'IN_PROGRESS' AND (s.assignedUserId = :userId OR (s.assignedUserId IS NULL AND s.approverRole IN :roles))")
    List<ApprovalStep> findPendingStepsForUser(@Param("orgId") UUID orgId, @Param("userId") UUID userId, @Param("roles") List<String> roles);
}
