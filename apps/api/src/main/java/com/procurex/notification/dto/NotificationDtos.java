package com.procurex.notification.dto;

import java.time.Instant;
import java.util.UUID;

public class NotificationDtos {

    public record NotificationResponse(
            UUID id,
            UUID orgId,
            UUID userId,
            String title,
            String message,
            String eventType,
            String referenceType,
            String referenceId,
            String link,
            boolean isRead,
            Instant readAt,
            Instant createdAt
    ) {}

    public record UnreadCountResponse(
            long unreadCount
    ) {}

    public record NotificationOutboxResponse(
            UUID id,
            UUID orgId,
            String recipientEmail,
            UUID recipientUserId,
            String eventType,
            String subject,
            String channel,
            String status,
            int attempts,
            Instant lastAttemptAt,
            Instant nextRetryAt,
            String lastError,
            Instant sentAt,
            Instant createdAt
    ) {}

    public record OutboxProcessResult(
            int processedCount,
            int successCount,
            int failureCount
    ) {}
}
