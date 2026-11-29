package com.procurex.sourcing.repository;

import com.procurex.sourcing.domain.RfqDeadlineExtension;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface RfqDeadlineExtensionRepository extends JpaRepository<RfqDeadlineExtension, UUID> {
    List<RfqDeadlineExtension> findByRfqIdOrderByCreatedAtAsc(UUID rfqId);
}
