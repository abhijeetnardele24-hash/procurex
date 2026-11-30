package com.procurex.notification.repository;

import com.procurex.notification.domain.NotificationOutbox;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface NotificationOutboxRepository extends JpaRepository<NotificationOutbox, UUID> {

    @Query("SELECT o FROM NotificationOutbox o WHERE (o.status IN ('PENDING', 'RETRYING') AND o.nextRetryAt <= :now) OR (o.status = 'PROCESSING' AND o.leaseExpiresAt IS NOT NULL AND o.leaseExpiresAt <= :now) ORDER BY o.createdAt ASC")
    List<NotificationOutbox> findPendingOutboxItems(@Param("now") Instant now, Pageable pageable);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.transaction.annotation.Transactional
    @Query("UPDATE NotificationOutbox o SET o.status = 'PROCESSING', o.leaseWorkerId = :workerId, o.lastAttemptAt = :now, o.leaseExpiresAt = :leaseExpiresAt WHERE o.id = :id AND (o.status IN ('PENDING', 'RETRYING') OR (o.status = 'PROCESSING' AND o.leaseExpiresAt IS NOT NULL AND o.leaseExpiresAt <= :now))")
    int claimLeaseAtomically(@Param("id") UUID id, @Param("workerId") String workerId, @Param("now") Instant now, @Param("leaseExpiresAt") Instant leaseExpiresAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM NotificationOutbox o WHERE o.id = :id AND o.status = 'PROCESSING' AND o.leaseWorkerId = :workerId")
    Optional<NotificationOutbox> findByIdForWorkerUpdate(@Param("id") UUID id, @Param("workerId") String workerId);

    List<NotificationOutbox> findByOrgIdOrderByCreatedAtDesc(UUID orgId, Pageable pageable);
}
