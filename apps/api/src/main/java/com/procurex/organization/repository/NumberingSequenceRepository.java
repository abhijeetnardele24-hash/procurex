package com.procurex.organization.repository;

import com.procurex.organization.domain.NumberingSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface NumberingSequenceRepository extends JpaRepository<NumberingSequence, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM NumberingSequence s WHERE s.organizationId = :orgId AND s.sequenceType = :seqType")
    Optional<NumberingSequence> findByOrganizationIdAndSequenceTypeForUpdate(
        @Param("orgId") UUID orgId,
        @Param("seqType") String seqType
    );

    Optional<NumberingSequence> findByOrganizationIdAndSequenceType(UUID orgId, String seqType);
    List<NumberingSequence> findByOrganizationId(UUID orgId);
}
