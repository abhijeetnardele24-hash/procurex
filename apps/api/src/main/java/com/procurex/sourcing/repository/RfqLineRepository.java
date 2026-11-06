package com.procurex.sourcing.repository;

import com.procurex.sourcing.domain.RfqLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface RfqLineRepository extends JpaRepository<RfqLine, UUID> {
    List<RfqLine> findByRfqIdOrderByLineNumberAsc(UUID rfqId);
}
