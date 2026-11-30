package com.procurex.document.service;

import com.procurex.audit.service.AuditService;
import com.procurex.document.domain.Document;
import com.procurex.document.port.StoragePort;
import com.procurex.document.repository.DocumentRepository;
import com.procurex.document.repository.DocumentVersionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Scheduled and on-demand maintenance service for document storage reconciliation.
 * - Safely purges physical binary payloads of quarantined/infected documents past retention window.
 * - Reconciles documents stranded in transient PENDING_SCAN state after ungraceful crashes or scanner dropouts.
 * - Confirms physical storage integrity against database records.
 */
@Service
public class DocumentOrphanCleanupService {

    private static final Logger log = LoggerFactory.getLogger(DocumentOrphanCleanupService.class);

    private final DocumentRepository documentRepository;
    private final DocumentVersionRepository documentVersionRepository;
    private final StoragePort storagePort;
    private final AuditService auditService;
    private final boolean cleanupEnabled;

    public DocumentOrphanCleanupService(
            DocumentRepository documentRepository,
            DocumentVersionRepository documentVersionRepository,
            StoragePort storagePort,
            AuditService auditService,
            @Value("${procurex.storage.orphan-cleanup-enabled:true}") boolean cleanupEnabled
    ) {
        this.documentRepository = documentRepository;
        this.documentVersionRepository = documentVersionRepository;
        this.storagePort = storagePort;
        this.auditService = auditService;
        this.cleanupEnabled = cleanupEnabled;
    }

    public record CleanupSummary(
            int infectedPurged,
            int pendingQuarantined,
            int missingPhysicalMarked,
            int orphanObjectsDetected
    ) {}

    /**
     * Nightly scheduled maintenance job (default: 03:00 AM daily).
     */
    @Scheduled(cron = "${procurex.storage.orphan-cleanup-cron:0 0 3 * * ?}")
    public void runScheduledCleanup() {
        if (!cleanupEnabled) {
            log.info("Document storage orphan cleanup is disabled by configuration");
            return;
        }
        log.info("Executing scheduled document storage orphan cleanup and reconciliation...");
        CleanupSummary summary = performCleanup(Duration.ofDays(7), Duration.ofHours(2));
        log.info("Document storage cleanup complete: purgedInfected={}, quarantinedStuckPending={}, missingPhysical={}, orphanObjects={}",
                summary.infectedPurged(), summary.pendingQuarantined(), summary.missingPhysicalMarked(),
                summary.orphanObjectsDetected());
    }

    @Transactional
    public CleanupSummary performCleanup(Duration infectedRetention, Duration pendingTimeout) {
        int purgedInfected = 0;
        int quarantinedPending = 0;
        int missingPhysical = 0;
        int orphanObjects = 0;

        Duration effInfectedRetention = infectedRetention != null ? infectedRetention : Duration.ofDays(7);
        Duration effPendingTimeout = pendingTimeout != null ? pendingTimeout : Duration.ofHours(2);

        Instant infectedCutoff = Instant.now().minus(effInfectedRetention);
        Instant pendingCutoff = Instant.now().minus(effPendingTimeout);

        // 1. Purge physical storage of old INFECTED documents
        List<Document> infectedDocs = documentRepository.findByStatusInAndCreatedAtBefore(List.of("INFECTED"), infectedCutoff);
        for (Document doc : infectedDocs) {
            try {
                if (storagePort.exists(doc.getStoragePath())) {
                    storagePort.delete(doc.getStoragePath());
                }
                doc.setStatus("PURGED");
                documentRepository.save(doc);
                purgedInfected++;
                auditService.logEvent(
                        doc.getOrganizationId(),
                        "SYSTEM",
                        "DOCUMENT_INFECTED_PAYLOAD_PURGED",
                        "DOCUMENT",
                        doc.getId().toString(),
                        "SUCCESS",
                        Map.of("storagePath", doc.getStoragePath(), "retentionDays", String.valueOf(effInfectedRetention.toDays()))
                );
            } catch (Exception ex) {
                log.warn("Failed to purge infected document payload for docId={}: {}", doc.getId(), ex.getMessage());
            }
        }

        // 2. Reconcile stuck PENDING_SCAN documents
        List<Document> stuckPending = documentRepository.findByStatusInAndCreatedAtBefore(List.of("PENDING_SCAN"), pendingCutoff);
        for (Document doc : stuckPending) {
            doc.setStatus("QUARANTINED");
            documentRepository.save(doc);
            quarantinedPending++;
            auditService.logEvent(
                    doc.getOrganizationId(),
                    "SYSTEM",
                    "DOCUMENT_PENDING_SCAN_TIMED_OUT",
                    "DOCUMENT",
                    doc.getId().toString(),
                    "WARNING",
                    Map.of("message", "Document was stranded in PENDING_SCAN state past timeout threshold, quarantined fail-closed")
            );
        }

        // 3. Reconcile missing physical storage for clean/stored documents
        List<Document> activeDocs = documentRepository.findByStatus("ACTIVE");
        for (Document doc : activeDocs) {
            try {
                if (!storagePort.exists(doc.getStoragePath())) {
                    doc.setStatus("MISSING_PHYSICAL");
                    documentRepository.save(doc);
                    missingPhysical++;
                    auditService.logEvent(
                            doc.getOrganizationId(),
                            "SYSTEM",
                            "DOCUMENT_PHYSICAL_PAYLOAD_MISSING",
                            "DOCUMENT",
                            doc.getId().toString(),
                            "ERROR",
                            Map.of("storagePath", doc.getStoragePath(), "message", "Physical binary object was not found in storage; marked MISSING_PHYSICAL")
                    );
                }
            } catch (Exception ex) {
                log.warn("Failed checking physical storage for docId={}: {}", doc.getId(), ex.getMessage());
            }
        }

        // 4. Detect orphaned storage objects (physical files with no DB metadata)
        try {
            List<String> keys = storagePort.listKeys("");
            for (String key : keys) {
                boolean referencedByCurrentDocument = documentRepository.existsByStoragePath(key);
                boolean referencedByVersion = !referencedByCurrentDocument
                        && documentVersionRepository.existsByStoragePath(key);
                if (!referencedByCurrentDocument && !referencedByVersion) {
                    orphanObjects++;
                    auditService.logEvent(
                            null,
                            "SYSTEM",
                            "STORAGE_ORPHAN_OBJECT_DETECTED",
                            "STORAGE",
                            key,
                            "WARNING",
                            Map.of("storagePath", key, "message", "Storage object exists with no corresponding database document")
                    );
                }
            }
        } catch (Exception ex) {
            log.warn("Failed listing storage objects for orphan reconciliation: {}", ex.getMessage());
        }

        return new CleanupSummary(purgedInfected, quarantinedPending, missingPhysical, orphanObjects);
    }
}
