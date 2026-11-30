package com.procurex.notification.repository;

import com.procurex.notification.domain.Notification;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByOrgIdAndUserIdOrderByCreatedAtDesc(UUID orgId, UUID userId, Pageable pageable);

    long countByOrgIdAndUserIdAndIsReadFalse(UUID orgId, UUID userId);

    Optional<Notification> findByIdAndUserId(UUID id, UUID userId);

    boolean existsByOrgIdAndUserIdAndEventTypeAndReferenceTypeAndReferenceId(
            UUID orgId, UUID userId, String eventType, String referenceType, String referenceId);

    @Modifying
    @Query("UPDATE Notification n SET n.isRead = true, n.readAt = CURRENT_TIMESTAMP WHERE n.orgId = :orgId AND n.userId = :userId AND n.isRead = false")
    int markAllReadForUser(@Param("orgId") UUID orgId, @Param("userId") UUID userId);
}
