package com.procurex.approval.repository;

import com.procurex.approval.domain.ApprovalDecision;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ApprovalDecisionRepository extends JpaRepository<ApprovalDecision, UUID> {
    List<ApprovalDecision> findByStepIdOrderByDecidedAtAsc(UUID stepId);
}
