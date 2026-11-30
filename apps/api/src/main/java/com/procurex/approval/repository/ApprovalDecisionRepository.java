package com.procurex.approval.repository;

import com.procurex.approval.domain.ApprovalDecision;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ApprovalDecisionRepository extends JpaRepository<ApprovalDecision, UUID> {
    List<ApprovalDecision> findByStepIdOrderByDecidedAtAsc(UUID stepId);

    @Query("SELECT COUNT(d) FROM ApprovalDecision d JOIN d.step s JOIN s.instance i WHERE i.orgId = :orgId AND d.actorId = :actorId AND d.decidedAt >= :since")
    long countDecisionsByActorInOrgSince(@Param("orgId") UUID orgId, @Param("actorId") UUID actorId, @Param("since") Instant since);

    @Query("SELECT d FROM ApprovalDecision d JOIN d.step s JOIN s.instance i WHERE i.orgId = :orgId AND d.actorId = :actorId ORDER BY d.decidedAt DESC")
    List<ApprovalDecision> findRecentDecisionsByActorInOrg(@Param("orgId") UUID orgId, @Param("actorId") UUID actorId, Pageable pageable);
}
