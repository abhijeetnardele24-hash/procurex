package com.procurex.requisition.repository;

import com.procurex.requisition.domain.RequisitionAttachment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RequisitionAttachmentRepository extends JpaRepository<RequisitionAttachment, UUID> {
    List<RequisitionAttachment> findByOrgIdAndRequisitionIdOrderByCreatedAtAsc(UUID orgId, UUID requisitionId);
    Optional<RequisitionAttachment> findByOrgIdAndId(UUID orgId, UUID id);
}
