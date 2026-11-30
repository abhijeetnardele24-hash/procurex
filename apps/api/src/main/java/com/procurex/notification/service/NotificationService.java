package com.procurex.notification.service;

import com.procurex.audit.service.AuditService;
import com.procurex.common.context.TenantContext;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.User;
import com.procurex.notification.domain.Notification;
import com.procurex.notification.domain.NotificationOutbox;
import com.procurex.notification.dto.NotificationDtos.*;
import com.procurex.notification.port.NotificationDeliveryPort;
import com.procurex.notification.repository.NotificationOutboxRepository;
import com.procurex.notification.repository.NotificationRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final NotificationOutboxRepository outboxRepository;
    private final NotificationDeliveryPort deliveryPort;
    private final AuditService auditService;
    private final TransactionTemplate transactionTemplate;

    @Autowired(required = false)
    private com.procurex.identity.repository.UserRepository userRepository;

    @Autowired
    public NotificationService(NotificationRepository notificationRepository,
                               NotificationOutboxRepository outboxRepository,
                               NotificationDeliveryPort deliveryPort,
                               AuditService auditService,
                               PlatformTransactionManager transactionManager) {
        this.notificationRepository = notificationRepository;
        this.outboxRepository = outboxRepository;
        this.deliveryPort = deliveryPort;
        this.auditService = auditService;
        this.transactionTemplate = transactionManager != null ? new TransactionTemplate(transactionManager) : null;
    }

    public NotificationService(NotificationRepository notificationRepository,
                               NotificationOutboxRepository outboxRepository,
                               NotificationDeliveryPort deliveryPort,
                               AuditService auditService) {
        this(notificationRepository, outboxRepository, deliveryPort, auditService, null);
    }

    private UUID getTenantId() {
        UUID tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Organization context missing");
        }
        return tenantId;
    }

    // FR-NOT-001: Deliver In-App Notification
    @Transactional
    public NotificationResponse sendInAppNotification(UUID orgId, UUID userId, String title,
                                                     String message, String eventType,
                                                     String referenceType, String referenceId) {
        Notification notification = new Notification(
                orgId,
                userId,
                title,
                message,
                eventType,
                referenceType,
                referenceId
        );
        Notification saved = notificationRepository.save(notification);
        return mapNotification(saved);
    }

    @Transactional
    public void sendInAppNotificationIdempotent(UUID orgId, UUID userId, String title,
                                                String message, String eventType,
                                                String referenceType, String referenceId) {
        if (orgId == null || userId == null || eventType == null) {
            return;
        }
        if (referenceType != null && referenceId != null &&
                notificationRepository.existsByOrgIdAndUserIdAndEventTypeAndReferenceTypeAndReferenceId(
                        orgId, userId, eventType, referenceType, referenceId)) {
            return;
        }
        sendInAppNotification(orgId, userId, title, message, eventType, referenceType, referenceId);
    }

    // FR-NOT-002, FR-NOT-003: Transactional Outbox Queue with Non-Confidential Content
    @Transactional
    public NotificationOutboxResponse queueEmail(UUID orgId, String recipientEmail, UUID recipientUserId,
                                                String eventType, String subject, String bodyText,
                                                String metadataJson) {
        // Sanitize body to avoid leaking raw tokens or secret hashes (FR-NOT-003)
        String sanitizedBody = sanitizeBodyText(bodyText);

        NotificationOutbox outbox = new NotificationOutbox(
                orgId,
                recipientEmail,
                recipientUserId,
                eventType,
                subject,
                sanitizedBody,
                metadataJson
        );
        NotificationOutbox saved = outboxRepository.save(outbox);
        return mapOutbox(saved);
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> getNotificationsForUser(User actor, int page, int size) {
        UUID orgId = getTenantId();
        PageRequest pageRequest = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50));
        return notificationRepository.findByOrgIdAndUserIdOrderByCreatedAtDesc(orgId, actor.getId(), pageRequest)
                .map(this::mapNotification);
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount(User actor) {
        UUID orgId = getTenantId();
        long count = notificationRepository.countByOrgIdAndUserIdAndIsReadFalse(orgId, actor.getId());
        return new UnreadCountResponse(count);
    }

    @Transactional
    public NotificationResponse markAsRead(UUID notificationId, User actor) {
        Notification notification = notificationRepository.findByIdAndUserId(notificationId, actor.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Notification not found"));
        notification.markRead();
        return mapNotification(notificationRepository.save(notification));
    }

    @Transactional
    public int markAllAsRead(User actor) {
        UUID orgId = getTenantId();
        return notificationRepository.markAllReadForUser(orgId, actor.getId());
    }

    // FR-NOT-004: List Outbox Items
    @Transactional(readOnly = true)
    public List<NotificationOutboxResponse> getOutboxItems(User actor) {
        UUID orgId = getTenantId();
        return outboxRepository.findByOrgIdOrderByCreatedAtDesc(orgId, PageRequest.of(0, 50)).stream()
                .map(this::mapOutbox)
                .toList();
    }

    // FR-NOT-004, FR-NOT-006: Multi-Worker Crash-Recoverable Outbox Processing Loop
    public OutboxProcessResult processOutbox(int batchSize) {
        String workerId = "worker-" + UUID.randomUUID().toString().substring(0, 8);
        List<NotificationOutbox> claimedItems = claimBatch(workerId, batchSize);

        if (claimedItems.isEmpty()) {
            return new OutboxProcessResult(0, 0, 0);
        }

        int successCount = 0;
        int failureCount = 0;

        for (NotificationOutbox item : claimedItems) {
            try {
                // Real delivery adapter executes transport send outside database transaction
                deliveryPort.deliver(item.getRecipientEmail(), item.getSubject(), item.getBodyText());
                if (recordItemSuccess(item.getId(), workerId)) {
                    successCount++;
                }
            } catch (Exception e) {
                String safeError = sanitizeError(e.getMessage());
                if (recordItemFailure(item.getId(), workerId, safeError)) {
                    failureCount++;
                }
            }
        }

        return new OutboxProcessResult(claimedItems.size(), successCount, failureCount);
    }

    public List<NotificationOutbox> claimBatch(String workerId, int batchSize) {
        if (transactionTemplate != null) {
            return transactionTemplate.execute(status -> doClaimBatch(workerId, batchSize));
        }
        return doClaimBatch(workerId, batchSize);
    }

    private List<NotificationOutbox> doClaimBatch(String workerId, int batchSize) {
        int limit = Math.min(Math.max(1, batchSize), 100);
        Instant now = Instant.now();
        Instant leaseExpiresAt = now.plus(java.time.Duration.ofMinutes(2));
        List<NotificationOutbox> candidates = outboxRepository.findPendingOutboxItems(now, PageRequest.of(0, limit));
        List<NotificationOutbox> claimed = new ArrayList<>();
        for (NotificationOutbox candidate : candidates) {
            int updated = outboxRepository.claimLeaseAtomically(candidate.getId(), workerId, now, leaseExpiresAt);
            if (updated == 1) {
                candidate.claimLease(workerId, java.time.Duration.ofMinutes(2));
                claimed.add(candidate);
            }
        }
        return claimed;
    }

    public boolean recordItemSuccess(UUID itemId, String workerId) {
        if (transactionTemplate != null) {
            return Boolean.TRUE.equals(transactionTemplate.execute(status -> doRecordItemSuccess(itemId, workerId)));
        }
        return doRecordItemSuccess(itemId, workerId);
    }

    private boolean doRecordItemSuccess(UUID itemId, String workerId) {
        return outboxRepository.findByIdForWorkerUpdate(itemId, workerId).map(item -> {
            item.recordSuccess();
            outboxRepository.save(item);

            auditService.recordEvent(
                    item.getOrgId(),
                    "NOTIFICATION_DELIVERED",
                    item.getRecipientUserId(),
                    item.getRecipientEmail(),
                    "SYSTEM",
                    "NOTIFICATION",
                    item.getId().toString(),
                    "DELIVER",
                    "SUCCESS",
                    "Notification sent via " + item.getChannel() + " to " + item.getRecipientEmail(),
                    "{}"
            );
            return true;
        }).orElse(false);
    }

    public boolean recordItemFailure(UUID itemId, String workerId, String errorMessage) {
        if (transactionTemplate != null) {
            return Boolean.TRUE.equals(transactionTemplate.execute(
                    status -> doRecordItemFailure(itemId, workerId, errorMessage)));
        }
        return doRecordItemFailure(itemId, workerId, errorMessage);
    }

    private boolean doRecordItemFailure(UUID itemId, String workerId, String errorMessage) {
        return outboxRepository.findByIdForWorkerUpdate(itemId, workerId).map(item -> {
            item.recordFailure(errorMessage);
            outboxRepository.save(item);

            auditService.recordEvent(
                    item.getOrgId(),
                    "NOTIFICATION_DELIVERY_FAILED",
                    item.getRecipientUserId(),
                    item.getRecipientEmail(),
                    "SYSTEM",
                    "NOTIFICATION",
                    item.getId().toString(),
                    "DELIVER",
                    "FAILURE",
                    "Delivery attempt failed: " + errorMessage,
                    "{}"
            );
            if ("FAILED_PERMANENT".equals(item.getStatus()) && userRepository != null) {
                userRepository.findByOrganizationIdOrderByFirstNameAscLastNameAsc(item.getOrgId()).stream()
                        .filter(u -> u.getRoles().contains(com.procurex.identity.domain.Role.ADMINISTRATOR))
                        .forEach(admin -> sendInAppNotification(
                                item.getOrgId(),
                                admin.getId(),
                                "Email Delivery Exhausted",
                                "Email delivery to " + item.getRecipientEmail() + " (" + item.getEventType() + ") exhausted max retries.",
                                "EMAIL_EXHAUSTED",
                                "NOTIFICATION_OUTBOX",
                                item.getId().toString()
                        ));
            }
            return true;
        }).orElse(false);
    }

    @Transactional
    public NotificationOutboxResponse retryOutboxItem(UUID outboxId, User actor) {
        UUID orgId = getTenantId();
        NotificationOutbox item = outboxRepository.findById(outboxId)
                .filter(o -> orgId.equals(o.getOrgId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Outbox item not found"));
        item.resetForManualRetry();
        NotificationOutbox saved = outboxRepository.save(item);
        auditService.recordEvent(
                orgId,
                "NOTIFICATION_RETRY_REQUESTED",
                actor != null ? actor.getId() : null,
                actor != null ? actor.getEmail() : "SYSTEM",
                "ADMINISTRATOR",
                "NOTIFICATION",
                saved.getId().toString(),
                "RETRY",
                "SUCCESS",
                "Manual retry queued for outbox item " + saved.getId(),
                "{}"
        );
        return mapOutbox(saved);
    }

    private String sanitizeError(String msg) {
        if (msg == null) return "Unknown delivery error";
        String redacted = msg.replaceAll("(?i)(?<![?&])\\b(token|secret|password|key)=[^&\\s]+", "$1=[REDACTED]");
        return redacted.length() > 255 ? redacted.substring(0, 255) : redacted;
    }

    private String sanitizeBodyText(String text) {
        if (text == null) return "";
        // Strip sensitive authorization tokens or passwords if mistakenly passed as standalone key-value pairs
        // Preserve URL query parameters (?token=... or &token=...) required for one-time verification links
        return text.replaceAll("(?i)password=[^&\\s]+", "password=[REDACTED]")
                   .replaceAll("(?i)(?<![?&])\\btoken=[^&\\s]+", "token=[REDACTED]");
    }

    private NotificationResponse mapNotification(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getOrgId(),
                n.getUserId(),
                n.getTitle(),
                n.getMessage(),
                n.getEventType(),
                n.getReferenceType(),
                n.getReferenceId(),
                resolveFrontendLink(n.getReferenceType(), n.getReferenceId()),
                n.isRead(),
                n.getReadAt(),
                n.getCreatedAt()
        );
    }

    private String resolveFrontendLink(String referenceType, String referenceId) {
        if (referenceType == null || referenceId == null || referenceId.isBlank()) {
            return "/";
        }
        return switch (referenceType.trim().toUpperCase()) {
            case "REQUISITION" -> "/requisitions/" + referenceId;
            case "APPROVAL_STEP" -> "/approvals";
            case "PURCHASE_ORDER" -> "/orders/" + referenceId;
            case "RFQ" -> "/rfqs/" + referenceId;
            case "VENDOR_PERFORMANCE" -> "/vendors/my-scorecard";
            default -> "/";
        };
    }

    private NotificationOutboxResponse mapOutbox(NotificationOutbox o) {
        return new NotificationOutboxResponse(
                o.getId(),
                o.getOrgId(),
                o.getRecipientEmail(),
                o.getRecipientUserId(),
                o.getEventType(),
                o.getSubject(),
                o.getChannel(),
                o.getStatus(),
                o.getAttempts(),
                o.getLastAttemptAt(),
                o.getNextRetryAt(),
                o.getLastError(),
                o.getSentAt(),
                o.getCreatedAt()
        );
    }
}
