package com.procurex.document;

import com.procurex.audit.service.AuditService;
import com.procurex.common.context.TenantContext;
import com.procurex.common.error.ApiException;
import com.procurex.document.adapter.LocalFilesystemStorageAdapter;
import com.procurex.document.adapter.TestMalwareScanningAdapter;
import com.procurex.document.domain.Document;
import com.procurex.document.domain.DownloadToken;
import com.procurex.document.dto.DocumentDtos.DocumentResponse;
import com.procurex.document.dto.DocumentDtos.DownloadTokenResponse;
import com.procurex.document.port.StoragePort;
import com.procurex.document.repository.DocumentRepository;
import com.procurex.document.repository.DocumentVersionRepository;
import com.procurex.document.repository.DownloadTokenRepository;
import com.procurex.document.service.DocumentAuthorizationService;
import com.procurex.document.service.DocumentService;
import com.procurex.document.service.DocumentValidationService;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DocumentServiceSecurityUnitTest {

    @TempDir
    Path tempDir;

    private DocumentRepository documentRepository;
    private DocumentVersionRepository versionRepository;
    private DownloadTokenRepository tokenRepository;
    private DocumentValidationService validationService;
    private DocumentAuthorizationService authorizationService;
    private TestMalwareScanningAdapter malwareScanner;
    private StoragePort storagePort;
    private AuditService auditService;
    private DocumentService documentService;

    private UUID orgId;
    private UUID entityId;
    private User actor;

    @BeforeEach
    void setUp() {
        documentRepository = Mockito.mock(DocumentRepository.class);
        versionRepository = Mockito.mock(DocumentVersionRepository.class);
        tokenRepository = Mockito.mock(DownloadTokenRepository.class);
        validationService = Mockito.mock(DocumentValidationService.class);
        authorizationService = Mockito.mock(DocumentAuthorizationService.class);
        malwareScanner = new TestMalwareScanningAdapter();
        storagePort = new LocalFilesystemStorageAdapter(tempDir.toString());
        auditService = Mockito.mock(AuditService.class);

        documentService = new DocumentService(
                documentRepository,
                versionRepository,
                tokenRepository,
                validationService,
                authorizationService,
                malwareScanner,
                storagePort,
                auditService
        );

        orgId = UUID.randomUUID();
        entityId = UUID.randomUUID();
        actor = new User(orgId, "req@procurex.io", "hash", "Rachel", "Requester");
        actor.setId(UUID.randomUUID());
        actor.setRoles(Set.of(Role.REQUESTER));

        TenantContext.setCurrentTenant(orgId);
        when(validationService.validateAndDetectContentType(any())).thenReturn("application/pdf");
        when(documentRepository.save(any(Document.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        malwareScanner.reset();
    }

    private MockMultipartFile samplePdf(String name) {
        return new MockMultipartFile("file", name, "application/pdf",
                ("%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF").getBytes());
    }

    @Test
    void newDocumentEntityDefaultsToPendingScan() {
        Document doc = new Document(orgId, "REQUISITION", entityId, "f.pdf", "f.pdf",
                "application/pdf", 42L, "abc", "path/f.pdf", actor.getId());
        assertThat(doc.getStatus()).isEqualTo("PENDING_SCAN");
    }

    @Test
    void uploadWithScannerErrorQuarantinesFailClosedAndAuditsFailure() {
        malwareScanner.setSimulateTimeout(true);
        DocumentResponse response = documentService.uploadDocument("REQUISITION", entityId, samplePdf("err.pdf"), actor);

        assertThat(response.status()).isEqualTo("QUARANTINED");
        verify(auditService).logEvent(eq(orgId), eq(actor.getEmail()), eq("DOCUMENT_SCAN_FAILED"),
                eq("DOCUMENT"), any(), eq("FAILURE"), any());
    }

    @Test
    void uploadWithInfectedPayloadMarksInfectedAndAudits() {
        malwareScanner.setSimulateInfected(true);
        DocumentResponse response = documentService.uploadDocument("REQUISITION", entityId, samplePdf("bad.pdf"), actor);

        assertThat(response.status()).isEqualTo("INFECTED");
        verify(auditService).logEvent(eq(orgId), eq(actor.getEmail()), eq("DOCUMENT_MALWARE_DETECTED"),
                eq("DOCUMENT"), any(), eq("FAILURE"), any());
    }

    @Test
    void uploadWithCleanPayloadPromotesToActiveAndAudits() {
        DocumentResponse response = documentService.uploadDocument("REQUISITION", entityId, samplePdf("ok.pdf"), actor);

        assertThat(response.status()).isEqualTo("ACTIVE");
        verify(auditService).logEvent(eq(orgId), eq(actor.getEmail()), eq("DOCUMENT_SCAN_CLEAN"),
                eq("DOCUMENT"), any(), eq("SUCCESS"), any());
    }

    @Test
    void replaceWithScannerErrorRejectsAndLeavesActiveV1Intact() {
        Document existing = new Document(orgId, "REQUISITION", entityId, "v1.pdf", "v1.pdf",
                "application/pdf", 50L, "sum1", orgId + "/requisition/v1.bin", actor.getId());
        existing.setStatus("ACTIVE");
        when(documentRepository.findByIdAndOrganizationId(existing.getId(), orgId)).thenReturn(Optional.of(existing));

        malwareScanner.setSimulateTimeout(true);
        assertThatThrownBy(() -> documentService.replaceDocument(existing.getId(), samplePdf("v2.pdf"), "v2", actor))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));

        assertThat(existing.getStatus()).isEqualTo("ACTIVE");
        assertThat(existing.getCurrentVersion()).isEqualTo(1);
        assertThat(existing.getFileName()).isEqualTo("v1.pdf");
    }

    @Test
    void replaceWithInfectedFileRejectsAndPreservesV1() {
        Document existing = new Document(orgId, "REQUISITION", entityId, "v1.pdf", "v1.pdf",
                "application/pdf", 50L, "sum1", orgId + "/requisition/v1.bin", actor.getId());
        existing.setStatus("ACTIVE");
        when(documentRepository.findByIdAndOrganizationId(existing.getId(), orgId)).thenReturn(Optional.of(existing));

        malwareScanner.setSimulateInfected(true);
        assertThatThrownBy(() -> documentService.replaceDocument(existing.getId(), samplePdf("v2.pdf"), "v2", actor))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));

        assertThat(existing.getCurrentVersion()).isEqualTo(1);
        assertThat(existing.getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void downloadBlockedForAllNonActiveStatusesIncludingTokenAuthAndDeletedPreserved() {
        for (String forbiddenStatus : new String[]{"PENDING_SCAN", "QUARANTINED", "INFECTED", "SCAN_FAILED", "UNKNOWN", null}) {
            Document doc = new Document(orgId, "REQUISITION", entityId, "doc.pdf", "doc.pdf",
                    "application/pdf", 50L, "sum", "p", actor.getId());
            doc.setStatus(forbiddenStatus);
            when(documentRepository.findByIdAndOrganizationId(doc.getId(), orgId)).thenReturn(Optional.of(doc));

            // 1. Token creation blocked with 403
            assertThatThrownBy(() -> documentService.createDownloadToken(doc.getId(), actor))
                    .isInstanceOf(ApiException.class)
                    .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

            // 2. Direct download blocked with 403
            assertThatThrownBy(() -> documentService.getDownloadResource(doc.getId(), null, actor, null))
                    .isInstanceOf(ApiException.class)
                    .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

            // 3. Previously-issued valid token download MUST also block non-ACTIVE statuses with 403
            String tokId = "tok-" + UUID.randomUUID();
            DownloadToken preIssued = new DownloadToken(tokId, doc.getId(), orgId, actor.getId(),
                    Instant.now().plus(5, ChronoUnit.MINUTES));
            when(tokenRepository.findById(tokId)).thenReturn(Optional.of(preIssued));
            assertThatThrownBy(() -> documentService.getDownloadResource(doc.getId(), tokId, null, null))
                    .isInstanceOf(ApiException.class)
                    .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        }

        // Preserve DELETED -> 400 Bad Request compatibility
        Document deletedDoc = new Document(orgId, "REQUISITION", entityId, "del.pdf", "del.pdf",
                "application/pdf", 50L, "sum", "p", actor.getId());
        deletedDoc.setStatus("DELETED");
        when(documentRepository.findByIdAndOrganizationId(deletedDoc.getId(), orgId)).thenReturn(Optional.of(deletedDoc));
        assertThatThrownBy(() -> documentService.createDownloadToken(deletedDoc.getId(), actor))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void downloadTokenAllowedOnlyWhenActive() {
        Document doc = new Document(orgId, "REQUISITION", entityId, "doc.pdf", "doc.pdf",
                "application/pdf", 50L, "sum", "p", actor.getId());
        doc.setStatus("ACTIVE");
        when(documentRepository.findByIdAndOrganizationId(doc.getId(), orgId)).thenReturn(Optional.of(doc));
        when(tokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        DownloadTokenResponse token = documentService.createDownloadToken(doc.getId(), actor);
        assertThat(token.token()).isNotBlank();
    }

    @Test
    void uploadCompensatingDeleteRemovesStoredObjectWhenDatabaseSaveFails() {
        when(documentRepository.save(any(Document.class))).thenThrow(new IllegalStateException("DB write failed"));

        assertThatThrownBy(() -> documentService.uploadDocument("REQUISITION", entityId, samplePdf("fail.pdf"), actor))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DB write failed");

        assertThat(tempDir.toFile().listFiles()).satisfies(files -> {
            long storedObjects = 0;
            try (var walk = java.nio.file.Files.walk(tempDir)) {
                storedObjects = walk.filter(java.nio.file.Files::isRegularFile).count();
            }
            assertThat(storedObjects).isZero();
        });
    }

    @Test
    void downloadTokenIsSingleUseAndRejectsReplay() {
        Document doc = new Document(orgId, "REQUISITION", entityId, "doc.pdf", "doc.pdf",
                "application/pdf", 50L, "sum", "p", actor.getId());
        doc.setStatus("ACTIVE");
        String tokId = "tok-single-" + UUID.randomUUID();
        DownloadToken usedToken = new DownloadToken(tokId, doc.getId(), orgId, actor.getId(),
                Instant.now().plus(5, ChronoUnit.MINUTES));
        usedToken.setUsed(true);
        when(tokenRepository.findById(tokId)).thenReturn(Optional.of(usedToken));

        assertThatThrownBy(() -> documentService.getDownloadResource(doc.getId(), tokId, null, null))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }
}
