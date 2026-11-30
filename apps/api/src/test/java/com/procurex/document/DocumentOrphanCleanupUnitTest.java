package com.procurex.document;

import com.procurex.audit.service.AuditService;
import com.procurex.document.domain.Document;
import com.procurex.document.port.StoragePort;
import com.procurex.document.repository.DocumentRepository;
import com.procurex.document.repository.DocumentVersionRepository;
import com.procurex.document.service.DocumentOrphanCleanupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DocumentOrphanCleanupUnitTest {

    private DocumentRepository documentRepository;
    private DocumentVersionRepository documentVersionRepository;
    private StoragePort storagePort;
    private AuditService auditService;
    private DocumentOrphanCleanupService cleanupService;

    @BeforeEach
    void setUp() {
        documentRepository = Mockito.mock(DocumentRepository.class);
        documentVersionRepository = Mockito.mock(DocumentVersionRepository.class);
        storagePort = Mockito.mock(StoragePort.class);
        auditService = Mockito.mock(AuditService.class);
        cleanupService = new DocumentOrphanCleanupService(
                documentRepository, documentVersionRepository, storagePort, auditService, true);
    }

    @Test
    @DisplayName("Purges physical binary for infected document past retention threshold")
    void testPurgeInfectedDocumentStorage() {
        UUID docId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        Document infectedDoc = new Document(
                orgId, "REQUISITION", UUID.randomUUID(), "malware.exe", "malware.exe",
                "application/octet-stream", 1024L, "checksum", "org/req/malware.bin", UUID.randomUUID()
        );
        infectedDoc.setStatus("INFECTED");

        when(documentRepository.findByStatusInAndCreatedAtBefore(eq(List.of("INFECTED")), any()))
                .thenReturn(List.of(infectedDoc));
        when(storagePort.exists("org/req/malware.bin")).thenReturn(true);

        DocumentOrphanCleanupService.CleanupSummary summary = cleanupService.performCleanup(Duration.ofDays(7), Duration.ofHours(2));

        assertThat(summary.infectedPurged()).isEqualTo(1);
        assertThat(infectedDoc.getStatus()).isEqualTo("PURGED");
        verify(storagePort).delete("org/req/malware.bin");
        verify(documentRepository).save(infectedDoc);
        verify(auditService).logEvent(eq(orgId), eq("SYSTEM"), eq("DOCUMENT_INFECTED_PAYLOAD_PURGED"), eq("DOCUMENT"), eq(infectedDoc.getId().toString()), eq("SUCCESS"), any());
    }

    @Test
    @DisplayName("Quarantines documents stranded in transient PENDING_SCAN state past timeout threshold")
    void testQuarantineStrandedPendingScanDocuments() {
        UUID docId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        Document strandedDoc = new Document(
                orgId, "REQUISITION", UUID.randomUUID(), "report.pdf", "report.pdf",
                "application/pdf", 2048L, "checksum", "org/req/report.bin", UUID.randomUUID()
        );
        strandedDoc.setStatus("PENDING_SCAN");

        when(documentRepository.findByStatusInAndCreatedAtBefore(eq(List.of("PENDING_SCAN")), any()))
                .thenReturn(List.of(strandedDoc));

        DocumentOrphanCleanupService.CleanupSummary summary = cleanupService.performCleanup(Duration.ofDays(7), Duration.ofHours(2));

        assertThat(summary.pendingQuarantined()).isEqualTo(1);
        assertThat(strandedDoc.getStatus()).isEqualTo("QUARANTINED");
        verify(documentRepository).save(strandedDoc);
        verify(auditService).logEvent(eq(orgId), eq("SYSTEM"), eq("DOCUMENT_PENDING_SCAN_TIMED_OUT"), eq("DOCUMENT"), eq(strandedDoc.getId().toString()), eq("WARNING"), any());
    }

    @Test
    @DisplayName("Marks ACTIVE document as MISSING_PHYSICAL if storage object does not exist")
    void testDetectAndMarkMissingPhysicalObjects() {
        UUID docId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        Document activeDoc = new Document(
                orgId, "REQUISITION", UUID.randomUUID(), "contract.pdf", "contract.pdf",
                "application/pdf", 4096L, "checksum", "org/req/missing.bin", UUID.randomUUID()
        );
        activeDoc.setStatus("ACTIVE");

        when(documentRepository.findByStatus("ACTIVE")).thenReturn(List.of(activeDoc));
        when(storagePort.exists("org/req/missing.bin")).thenReturn(false);

        DocumentOrphanCleanupService.CleanupSummary summary = cleanupService.performCleanup(Duration.ofDays(7), Duration.ofHours(2));

        assertThat(summary.missingPhysicalMarked()).isEqualTo(1);
        assertThat(activeDoc.getStatus()).isEqualTo("MISSING_PHYSICAL");
        verify(documentRepository).save(activeDoc);
        verify(auditService).logEvent(eq(orgId), eq("SYSTEM"), eq("DOCUMENT_PHYSICAL_PAYLOAD_MISSING"), eq("DOCUMENT"), eq(activeDoc.getId().toString()), eq("ERROR"), any());
    }

    @Test
    @DisplayName("Detects and audits orphaned storage objects without DB record")
    void testDetectOrphanedStorageObjects() {
        when(storagePort.listKeys("")).thenReturn(List.of(
                "org/requisition/known.bin",
                "org/requisition/historical-version.bin",
                "org/requisition/orphan.bin"));
        when(documentRepository.existsByStoragePath("org/requisition/known.bin")).thenReturn(true);
        when(documentVersionRepository.existsByStoragePath("org/requisition/historical-version.bin")).thenReturn(true);
        when(documentRepository.existsByStoragePath("org/requisition/orphan.bin")).thenReturn(false);

        DocumentOrphanCleanupService.CleanupSummary summary = cleanupService.performCleanup(Duration.ofDays(7), Duration.ofHours(2));

        assertThat(summary.orphanObjectsDetected()).isEqualTo(1);

        verify(auditService).logEvent(
                isNull(),
                eq("SYSTEM"),
                eq("STORAGE_ORPHAN_OBJECT_DETECTED"),
                eq("STORAGE"),
                eq("org/requisition/orphan.bin"),
                eq("WARNING"),
                any()
        );
    }
}
