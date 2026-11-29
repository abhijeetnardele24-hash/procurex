package com.procurex.notification.service;

import com.procurex.notification.dto.NotificationDtos.OutboxProcessResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled polling dispatcher for the transactional notification outbox.
 * Periodically claims and delivers queued email notifications with safe concurrency
 * and bounded exponential retry backoff.
 */
@Component
public class NotificationOutboxDispatcher {

    private static final Logger log = LoggerFactory.getLogger(NotificationOutboxDispatcher.class);

    private final NotificationService notificationService;
    private final int batchSize;
    private final boolean enabled;

    public NotificationOutboxDispatcher(
            NotificationService notificationService,
            @Value("${procurex.notification.outbox.batch-size:25}") int batchSize,
            @Value("${procurex.notification.outbox.enabled:true}") boolean enabled
    ) {
        this.notificationService = notificationService;
        this.batchSize = batchSize;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${procurex.notification.outbox.interval-ms:5000}", initialDelay = 5000)
    public void dispatchPendingOutbox() {
        if (!enabled) {
            return;
        }

        try {
            OutboxProcessResult result = notificationService.processOutbox(batchSize);
            if (result.processedCount() > 0) {
                log.info("Notification outbox batch processed: total={}, succeeded={}, failed/retrying={}",
                        result.processedCount(), result.successCount(), result.failureCount());
            }
        } catch (Exception ex) {
            log.error("Notification outbox dispatcher error: {}", ex.getMessage());
        }
    }
}
