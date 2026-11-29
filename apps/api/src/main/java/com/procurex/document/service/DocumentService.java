package com.procurex.document.service;

import com.procurex.audit.service.AuditService;
import com.procurex.common.context.TenantContext;
import com.procurex.common.error.ApiException;
import com.procurex.document.domain.Document;
import com.procurex.document.domain.DocumentVersion;
import com.procurex.document.domain.DownloadToken;
import com.procurex.document.dto.DocumentDtos.*;
import com.procurex.document.port.MalwareScanningPort;
import com.procurex.document.port.StoragePort;
import com.procurex.document.repository.DocumentRepository;
import com.procurex.document.repository.DocumentVersionRepository;
import com.procurex.document.repository.DownloadTokenRepository;
import com.procurex.identity.domain.User;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final DocumentVersionRepository versionRepository;
    private final DownloadTokenRepository tokenRepository;
    private final DocumentValidationService validationService;
    private final DocumentAuthorizationService authorizationService;
    private final MalwareScanningPort malwareScanner;
    private final StoragePort storagePort;
    private final AuditService auditService;

    public DocumentService(DocumentRepository documentRepository,
                           DocumentVersionRepository versionRepository,
                           DownloadTokenRepository tokenRepository,
                           DocumentValidationService validationService,
                           DocumentAuthorizationService authorizationService,
                           MalwareScanningPort malwareScanner,
                           StoragePort storagePort,
                           AuditService auditService) {
        this.documentRepository = documentRepository;
        this.versionRepository = versionRepository;
        this.tokenRepository = tokenRepository;
        this.validationService = validationService;
        this.authorizationService = authorizationService;
        this.malwareScanner = malwareScanner;
        this.storagePort = storagePort;
        this.auditService = auditService;
    }

    private UUID getTenantId() {
        UUID tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Organization context missing");
        }
        return tenantId;
    }

    // --- Upload Document with Magic-Byte Inspection (FR-DOC-001, FR-DOC-002) ---

    @Transactional
    public DocumentResponse uploadDocument(String entityType, UUID entityId, MultipartFile file, User actor) {
        UUID orgId = getTenantId();

        // Check object authorization before processing upload
        authorizationService.authorize(orgId, entityType, entityId, null, DocumentAuthorizationService.DocumentOperation.UPLOAD, actor);

        // 1. Validate magic bytes, extensions, and size limit (FR-DOC-001)
        String detectedContentType = validationService.validateAndDetectContentType(file);

        // 2. Compute SHA-256 checksum (FR-DOC-002)
        byte[] fileBytes;
        try {
            fileBytes = file.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read file content");
        }
        String checksum = calculateSha256(fileBytes);

        UUID docId = UUID.randomUUID();
        String originalFilename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "file.bin";
        String sanitizedFilename = sanitizeFilename(originalFilename);

        // 3. Save physical file to storage path
        String relativeStoragePath = String.format("%s/%s/%s_v1.bin", orgId, entityType.toLowerCase(), docId);
        storagePort.upload(relativeStoragePath, new ByteArrayInputStream(fileBytes), fileBytes.length,
                detectedContentType, Map.of("organizationId", orgId.toString(), "entityType", entityType.toUpperCase()));

        Document saved;
        MalwareScanningPort.ScanResult uploadScan;
        try {
            // 4. Save metadata separately in database (FR-DOC-002)
            Document document = new Document(
                    orgId,
                    entityType.toUpperCase(),
                    entityId,
                    sanitizedFilename,
                    originalFilename,
                    detectedContentType,
                    file.getSize(),
                    checksum,
                    relativeStoragePath,
                    actor.getId()
            );

            // 5. Create version 1 record (FR-DOC-006)
            DocumentVersion version1 = new DocumentVersion(
                    1,
                    sanitizedFilename,
                    detectedContentType,
                    file.getSize(),
                    checksum,
                    relativeStoragePath,
                    actor.getId(),
                    "Initial upload"
            );
            version1.setDocument(document);
            document.addVersion(version1);

            uploadScan = malwareScanner.scan(fileBytes, sanitizedFilename);
            if (uploadScan.status() == MalwareScanningPort.ScanStatus.INFECTED) {
                document.setStatus("INFECTED");
            } else if (uploadScan.status() == MalwareScanningPort.ScanStatus.ERROR) {
                // Fail-closed: scanner error → quarantine, never leave accessible (FR-DOC-004)
                document.setStatus("QUARANTINED");
            } else {
                // CLEAN → promote to ACTIVE
                document.setStatus("ACTIVE");
            }

            saved = documentRepository.save(document);
        } catch (RuntimeException ex) {
            safeDeleteStorageObject(relativeStoragePath);
            throw ex;
        }

        auditService.logEvent(
                orgId,
                actor.getEmail(),
                "DOCUMENT_UPLOADED",
                "DOCUMENT",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("fileName", originalFilename, "contentType", detectedContentType, "sizeBytes", file.getSize(), "checksum", checksum)
        );

        if (uploadScan.status() == MalwareScanningPort.ScanStatus.INFECTED) {
            auditService.logEvent(
                    orgId, actor.getEmail(), "DOCUMENT_MALWARE_DETECTED", "DOCUMENT", saved.getId().toString(),
                    "FAILURE", Map.of("status", "INFECTED", "quarantine", "true",
                            "signature", uploadScan.signature() != null ? uploadScan.signature() : "DETECTED")
            );
        } else if (uploadScan.status() == MalwareScanningPort.ScanStatus.ERROR) {
            auditService.logEvent(
                    orgId, actor.getEmail(), "DOCUMENT_SCAN_FAILED", "DOCUMENT", saved.getId().toString(),
                    "FAILURE", Map.of("status", "QUARANTINED", "error", uploadScan.message() != null ? uploadScan.message() : "Scanner error")
            );
        } else {
            auditService.logEvent(
                    orgId, actor.getEmail(), "DOCUMENT_SCAN_CLEAN", "DOCUMENT", saved.getId().toString(),
                    "SUCCESS", Map.of("status", "ACTIVE", "quarantineReleased", "true")
            );
        }

        return mapDocument(saved);
    }

    // --- Replace Document with Version Retention (FR-DOC-006) ---

    @Transactional
    public DocumentResponse replaceDocument(UUID documentId, MultipartFile file, String changeSummary, User actor) {
        UUID orgId = getTenantId();

        Document document = documentRepository.findByIdAndOrganizationId(documentId, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Document not found"));

        authorizationService.authorize(orgId, document.getEntityType(), document.getEntityId(), document, DocumentAuthorizationService.DocumentOperation.REPLACE, actor);

        if (!"ACTIVE".equals(document.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot replace a document with status: " + document.getStatus());
        }

        // Validate replacement file (FR-DOC-001)
        String detectedContentType = validationService.validateAndDetectContentType(file);

        byte[] fileBytes;
        try {
            fileBytes = file.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read file content");
        }
        String checksum = calculateSha256(fileBytes);

        int newVersionNumber = document.getCurrentVersion() + 1;
        String originalFilename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "file.bin";
        String sanitizedFilename = sanitizeFilename(originalFilename);

        // Enforce fail-closed scan lifecycle on replacement bytes BEFORE writing to storage or updating metadata (FR-DOC-004)
        MalwareScanningPort.ScanResult replaceScan = malwareScanner.scan(fileBytes, sanitizedFilename);
        if (replaceScan.status() == MalwareScanningPort.ScanStatus.INFECTED) {
            auditService.logEvent(orgId, actor.getEmail(), "DOCUMENT_REPLACE_REJECTED_INFECTED",
                    "DOCUMENT", documentId.toString(), "FAILURE",
                    Map.of("newVersion", newVersionNumber, "fileName", originalFilename, "reason", "INFECTED"));
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Replacement file is infected with malware and has been rejected");
        } else if (replaceScan.status() == MalwareScanningPort.ScanStatus.ERROR) {
            auditService.logEvent(orgId, actor.getEmail(), "DOCUMENT_REPLACE_REJECTED_SCAN_ERROR",
                    "DOCUMENT", documentId.toString(), "FAILURE",
                    Map.of("newVersion", newVersionNumber, "fileName", originalFilename, "reason", "SCAN_ERROR"));
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Malware scanner is unavailable; replacement rejected to preserve integrity");
        }
        // CLEAN — safe to persist new version bytes and update metadata
        String relativeStoragePath = String.format("%s/%s/%s_v%d.bin", orgId, document.getEntityType().toLowerCase(), documentId, newVersionNumber);
        storagePort.upload(relativeStoragePath, new ByteArrayInputStream(fileBytes), fileBytes.length,
                detectedContentType, Map.of("organizationId", orgId.toString(), "version", Integer.toString(newVersionNumber)));

        Document saved;
        try {
            // Create new historical version (FR-DOC-006)
            DocumentVersion newVersion = new DocumentVersion(
                    newVersionNumber,
                    sanitizedFilename,
                    detectedContentType,
                    file.getSize(),
                    checksum,
                    relativeStoragePath,
                    actor.getId(),
                    changeSummary != null ? changeSummary : "Replaced document"
            );
            document.addVersion(newVersion);

            document.setCurrentVersion(newVersionNumber);
            document.setFileName(sanitizedFilename);
            document.setOriginalFileName(originalFilename);
            document.setContentType(detectedContentType);
            document.setFileSizeBytes(file.getSize());
            document.setChecksumSha256(checksum);
            document.setStoragePath(relativeStoragePath);
            document.setUpdatedAt(Instant.now());

            saved = documentRepository.save(document);
        } catch (RuntimeException ex) {
            safeDeleteStorageObject(relativeStoragePath);
            throw ex;
        }

        auditService.logEvent(
                orgId,
                actor.getEmail(),
                "DOCUMENT_REPLACED",
                "DOCUMENT",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("newVersion", newVersionNumber, "fileName", originalFilename, "changeSummary", changeSummary != null ? changeSummary : "")
        );

        return mapDocument(saved);
    }

    // --- Soft Delete Document (FR-DOC-006, FR-ADM-003) ---

    @Transactional
    public void softDeleteDocument(UUID documentId, User actor) {
        UUID orgId = getTenantId();

        Document document = documentRepository.findByIdAndOrganizationId(documentId, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Document not found"));

        authorizationService.authorize(orgId, document.getEntityType(), document.getEntityId(), document, DocumentAuthorizationService.DocumentOperation.DELETE, actor);

        document.setStatus("DELETED");
        document.setUpdatedAt(Instant.now());
        documentRepository.save(document);

        auditService.logEvent(
                orgId,
                actor.getEmail(),
                "DOCUMENT_DELETED",
                "DOCUMENT",
                document.getId().toString(),
                "SUCCESS",
                Map.of("fileName", document.getOriginalFileName(), "currentVersion", document.getCurrentVersion())
        );
    }

    // --- Short-Lived Download Token (FR-DOC-003) ---

    @Transactional
    public DownloadTokenResponse createDownloadToken(UUID documentId, User actor) {
        UUID orgId = getTenantId();

        Document document = documentRepository.findByIdAndOrganizationId(documentId, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Document not found"));

        authorizationService.authorize(orgId, document.getEntityType(), document.getEntityId(), document, DocumentAuthorizationService.DocumentOperation.CREATE_DOWNLOAD_TOKEN, actor);

        assertDocumentDownloadable(document);

        String token = UUID.randomUUID().toString();
        Instant expiresAt = Instant.now().plus(5, ChronoUnit.MINUTES); // 5-minute validity (FR-DOC-003)

        DownloadToken downloadToken = new DownloadToken(token, documentId, orgId, actor.getId(), expiresAt);
        tokenRepository.save(downloadToken);

        auditService.logEvent(
                orgId,
                actor.getEmail(),
                "DOCUMENT_DOWNLOAD_TOKEN_CREATED",
                "DOCUMENT",
                documentId.toString(),
                "SUCCESS",
                Map.of("expiresAt", expiresAt.toString())
        );

        String downloadUrl = "/api/v1/documents/" + documentId + "/download?token=" + token;
        return new DownloadTokenResponse(token, documentId, expiresAt, downloadUrl);
    }

    // --- Stream Document File with Anti-Executable Headers (FR-DOC-003, FR-DOC-005) ---

    @Transactional
    public DownloadResult getDownloadResource(UUID documentId, String token, User user, Integer versionNumber) {
        UUID orgId;
        Document document;

        if (token != null && !token.isBlank()) {
            DownloadToken dt = tokenRepository.findById(token)
                    .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid download token"));

            if (!dt.isValid() || !dt.getDocumentId().equals(documentId)) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "Download token has expired or is invalid");
            }
            dt.setUsed(true);
            tokenRepository.save(dt);

            orgId = dt.getOrganizationId();
            document = documentRepository.findByIdAndOrganizationId(documentId, orgId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Document not found"));
        } else if (user != null) {
            orgId = getTenantId();
            document = documentRepository.findByIdAndOrganizationId(documentId, orgId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Document not found"));
            authorizationService.authorize(orgId, document.getEntityType(), document.getEntityId(), document, DocumentAuthorizationService.DocumentOperation.DOWNLOAD, user);
        } else {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication or valid download token required");
        }

        assertDocumentDownloadable(document);

        String storageRelPath = document.getStoragePath();
        String downloadFileName = document.getOriginalFileName();
        String contentType = document.getContentType();
        long contentLength = document.getFileSizeBytes();

        // If specific historical version requested
        if (versionNumber != null && versionNumber != document.getCurrentVersion()) {
            DocumentVersion v = versionRepository.findByDocumentIdAndVersionNumber(documentId, versionNumber)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Document version " + versionNumber + " not found"));
            storageRelPath = v.getStoragePath();
            downloadFileName = v.getFileName();
            contentType = v.getContentType();
            contentLength = v.getFileSizeBytes();
        }

        if (!storagePort.exists(storageRelPath)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Physical file missing from storage repository");
        }
        InputStream stream = storagePort.download(storageRelPath);

        auditService.logEvent(
                orgId,
                user != null ? user.getEmail() : "TOKEN_ACCESS",
                "DOCUMENT_DOWNLOADED",
                "DOCUMENT",
                documentId.toString(),
                "SUCCESS",
                Map.of("fileName", downloadFileName, "version", versionNumber != null ? versionNumber : document.getCurrentVersion())
        );

        return new DownloadResult(new InputStreamResource(stream), downloadFileName, contentType, contentLength);
    }

    // --- Detail & Version Query (FR-DOC-006) ---

    @Transactional(readOnly = true)
    public DocumentDetailResponse getDocumentDetail(UUID documentId, User actor) {
        UUID orgId = getTenantId();
        Document document = documentRepository.findByIdAndOrganizationId(documentId, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Document not found"));

        if (actor != null) {
            authorizationService.authorize(orgId, document.getEntityType(), document.getEntityId(), document, DocumentAuthorizationService.DocumentOperation.DETAIL, actor);
        }

        List<DocumentVersionResponse> versions = versionRepository.findByDocumentIdOrderByVersionNumberDesc(documentId)
                .stream().map(this::mapVersion).toList();

        return new DocumentDetailResponse(mapDocument(document), versions);
    }

    @Transactional(readOnly = true)
    public List<DocumentResponse> listDocumentsForEntity(String entityType, UUID entityId, User actor) {
        UUID orgId = getTenantId();
        if (actor != null) {
            authorizationService.authorize(orgId, entityType, entityId, null, DocumentAuthorizationService.DocumentOperation.LIST, actor);
        }
        return documentRepository.findByOrganizationIdAndEntityTypeAndEntityIdAndStatus(orgId, entityType.toUpperCase(), entityId, "ACTIVE")
                .stream().map(this::mapDocument).toList();
    }

    // --- Helpers ---

    private void assertDocumentDownloadable(Document document) {
        String status = document.getStatus();
        if ("DELETED".equals(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot download deleted document");
        }
        if (!"ACTIVE".equals(status)) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Document is not yet available for download (pending scan, quarantined, or infected)");
        }
    }

    private String calculateSha256(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(data);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }

    private void safeDeleteStorageObject(String storagePath) {
        try {
            storagePort.delete(storagePath);
        } catch (RuntimeException ignored) {
            // Best-effort compensating delete; primary DB failure must still propagate.
        }
    }

    private String sanitizeFilename(String filename) {
        // Strip directory traversal components
        String clean = filename.replace("\\", "/");
        int lastSlash = clean.lastIndexOf('/');
        if (lastSlash != -1) {
            clean = clean.substring(lastSlash + 1);
        }
        return clean.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private DocumentResponse mapDocument(Document d) {
        return new DocumentResponse(
                d.getId(), d.getOrganizationId(), d.getEntityType(), d.getEntityId(),
                d.getFileName(), d.getOriginalFileName(), d.getContentType(),
                d.getFileSizeBytes(), d.getChecksumSha256(), d.getCurrentVersion(),
                d.getStatus(), d.getUploadedBy(), d.getCreatedAt(), d.getUpdatedAt()
        );
    }

    private DocumentVersionResponse mapVersion(DocumentVersion v) {
        return new DocumentVersionResponse(
                v.getId(), v.getDocument().getId(), v.getVersionNumber(),
                v.getFileName(), v.getContentType(), v.getFileSizeBytes(),
                v.getChecksumSha256(), v.getUploadedBy(), v.getChangeSummary(), v.getCreatedAt()
        );
    }

    // --- Anti-Malware Scan Quarantine Boundary (FR-DOC-004) ---
    @Transactional
    public ScanResultResponse scanDocument(UUID documentId, User actor) {
        UUID orgId = getTenantId();
        Document document = documentRepository.findByIdAndOrganizationId(documentId, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Document not found"));

        authorizationService.authorize(orgId, document.getEntityType(), document.getEntityId(), document, DocumentAuthorizationService.DocumentOperation.SCAN, actor);

        if (!storagePort.exists(document.getStoragePath())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Physical file missing from storage repository");
        }

        byte[] bytes;
        try (InputStream stream = storagePort.download(document.getStoragePath())) {
            bytes = stream.readAllBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read file for scanning");
        }

        MalwareScanningPort.ScanResult scanResult = malwareScanner.scan(bytes, document.getOriginalFileName());

        if (scanResult.status() == MalwareScanningPort.ScanStatus.INFECTED) {
            document.setStatus("INFECTED");
            documentRepository.save(document);

            auditService.logEvent(
                    orgId,
                    actor.getEmail(),
                    "DOCUMENT_MALWARE_DETECTED",
                    "DOCUMENT",
                    documentId.toString(),
                    "FAILURE",
                    Map.of("status", "INFECTED", "quarantine", "true", "signature", scanResult.signature() != null ? scanResult.signature() : "DETECTED")
            );

            return new ScanResultResponse(
                    documentId,
                    "INFECTED",
                    false,
                    scanResult.message()
            );
        } else if (scanResult.status() == MalwareScanningPort.ScanStatus.ERROR) {
            document.setStatus("QUARANTINED");
            documentRepository.save(document);

            auditService.logEvent(
                    orgId,
                    actor.getEmail(),
                    "DOCUMENT_SCAN_FAILED",
                    "DOCUMENT",
                    documentId.toString(),
                    "FAILURE",
                    Map.of("status", "QUARANTINED", "error", scanResult.message())
            );

            return new ScanResultResponse(
                    documentId,
                    "QUARANTINED",
                    false,
                    "Scanner error (fail-closed): " + scanResult.message()
            );
        } else {
            document.setStatus("ACTIVE");
            documentRepository.save(document);

            auditService.logEvent(
                    orgId,
                    actor.getEmail(),
                    "DOCUMENT_SCAN_CLEAN",
                    "DOCUMENT",
                    documentId.toString(),
                    "SUCCESS",
                    Map.of("status", "ACTIVE", "quarantineReleased", "true")
            );

            return new ScanResultResponse(
                    documentId,
                    "ACTIVE",
                    true,
                    scanResult.message()
            );
        }
    }

    public record DownloadResult(Resource resource, String filename, String contentType, long contentLength) {}
}
