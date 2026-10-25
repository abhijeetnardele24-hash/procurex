package com.procurex.requisition.repository;

import com.procurex.requisition.domain.RequisitionVersion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RequisitionVersionRepository extends JpaRepository<RequisitionVersion, UUID> {
    List<RequisitionVersion> findByOrgIdAndRequisitionIdOrderByVersionNumberDesc(UUID orgId, UUID requisitionId);
    Optional<RequisitionVersion> findByOrgIdAndRequisitionIdAndVersionNumber(UUID orgId, UUID requisitionId, int versionNumber);
}
