package com.procurex.document.controller;

import com.procurex.common.error.ApiException;
import com.procurex.document.dto.DocumentDtos.*;
import com.procurex.document.service.DocumentService;
import com.procurex.document.service.DocumentService.DownloadResult;
import com.procurex.identity.domain.User;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    // --- Upload Document (FR-DOC-001, FR-DOC-002) ---

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentResponse> uploadDocument(
            @RequestParam String entityType,
            @RequestParam UUID entityId,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal User user
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(documentService.uploadDocument(entityType, entityId, file, user));
    }

    // --- Replace Document (FR-DOC-006) ---

    @PostMapping(value = "/{id}/replace", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentResponse> replaceDocument(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String changeSummary,
            @AuthenticationPrincipal User user
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(documentService.replaceDocument(id, file, changeSummary, user));
    }

    // --- Document Detail with Version History (FR-DOC-002, FR-DOC-006) ---

    @GetMapping("/{id}")
    public ResponseEntity<DocumentDetailResponse> getDocumentDetail(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(documentService.getDocumentDetail(id, user));
    }

    // --- List Documents for Entity ---

    @GetMapping
    public ResponseEntity<List<DocumentResponse>> listDocumentsForEntity(
            @RequestParam String entityType,
            @RequestParam UUID entityId,
            @AuthenticationPrincipal User user
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(documentService.listDocumentsForEntity(entityType, entityId, user));
    }

    // --- Create Download Token (FR-DOC-003) ---

    @PostMapping("/{id}/download-token")
    public ResponseEntity<DownloadTokenResponse> createDownloadToken(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(documentService.createDownloadToken(id, user));
    }

    // --- Download Document File with Anti-Executable Headers (FR-DOC-003, FR-DOC-005) ---

    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> downloadFile(
            @PathVariable UUID id,
            @RequestParam(required = false) String token,
            @RequestParam(required = false) Integer version,
            @AuthenticationPrincipal User user
    ) {
        DownloadResult downloadResult = documentService.getDownloadResource(id, token, user, version);

        String encodedFilename = URLEncoder.encode(downloadResult.filename(), StandardCharsets.UTF_8).replace("+", "%20");
        String contentDisposition = "attachment; filename=\"" + downloadResult.filename().replace("\"", "\\\"") + "\"; filename*=UTF-8''" + encodedFilename;

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition)
                .header("X-Content-Type-Options", "nosniff") // Anti-executable sniffing protection (FR-DOC-005)
                .header(HttpHeaders.CACHE_CONTROL, "private, no-transform, max-age=300")
                .contentType(MediaType.parseMediaType(downloadResult.contentType()))
                .contentLength(downloadResult.contentLength())
                .body(downloadResult.resource());
    }

    // --- Anti-Malware Scan Quarantine Boundary (FR-DOC-004) ---

    @PostMapping("/{id}/scan")
    public ResponseEntity<ScanResultResponse> scanDocument(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(documentService.scanDocument(id, user));
    }

    // --- Soft Delete Document (FR-DOC-006, FR-ADM-003) ---

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteDocument(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user
    ) {
        ensureAuthenticated(user);
        documentService.softDeleteDocument(id, user);
        return ResponseEntity.noContent().build();
    }

    private void ensureAuthenticated(User user) {
        if (user == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
    }
}
