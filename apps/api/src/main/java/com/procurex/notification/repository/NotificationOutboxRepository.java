package com.procurex.notification.repository;

import com.procurex.notification.domain.NotificationOutbox;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface NotificationOutboxRepository extends JpaRepository<NotificationOutbox, UUID> {

    @Query("SELECT o FROM NotificationOutbox o WHERE o.status IN ('PENDING', 'RETRYING') AND o.nextRetryAt <= :now ORDER BY o.createdAt ASC")
    List<NotificationOutbox> findPendingOutboxItems(@Param("now") Instant now, Pageable pageable);

    List<NotificationOutbox> findByOrgIdOrderByCreatedAtDesc(UUID orgId, Pageable pageable);
}
