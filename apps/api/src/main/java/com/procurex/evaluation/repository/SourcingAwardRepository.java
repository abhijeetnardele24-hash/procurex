package com.procurex.evaluation.repository;

import com.procurex.evaluation.domain.SourcingAward;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface SourcingAwardRepository extends JpaRepository<SourcingAward, UUID> {
    Optional<SourcingAward> findByRfqId(UUID rfqId);
    boolean existsByRfqId(UUID rfqId);
}
