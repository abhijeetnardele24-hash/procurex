package com.procurex.approval.repository;

import com.procurex.approval.domain.ApprovalInstance;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ApprovalInstanceRepository extends JpaRepository<ApprovalInstance, UUID> {
    Optional<ApprovalInstance> findByOrgIdAndRequisitionIdAndVersion(UUID orgId, UUID requisitionId, int version);
    Optional<ApprovalInstance> findTopByOrgIdAndRequisitionIdOrderByVersionDesc(UUID orgId, UUID requisitionId);
    List<ApprovalInstance> findByOrgIdAndRequisitionIdOrderByVersionDesc(UUID orgId, UUID requisitionId);
    List<ApprovalInstance> findByOrgIdAndStatus(UUID orgId, String status);
}
