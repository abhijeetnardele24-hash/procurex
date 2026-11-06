package com.procurex.document.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class DocumentDtos {

    public record DocumentResponse(
            UUID id,
            UUID organizationId,
            String entityType,
            UUID entityId,
            String fileName,
            String originalFileName,
            String contentType,
            long fileSizeBytes,
            String checksumSha256,
            int currentVersion,
            String status,
            UUID uploadedBy,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record DocumentVersionResponse(
            UUID id,
            UUID documentId,
            int versionNumber,
            String fileName,
            String contentType,
            long fileSizeBytes,
            String checksumSha256,
            UUID uploadedBy,
            String changeSummary,
            Instant createdAt
    ) {}

    public record DocumentDetailResponse(
            DocumentResponse document,
            List<DocumentVersionResponse> versions
    ) {}

    public record DownloadTokenResponse(
            String token,
            UUID documentId,
            Instant expiresAt,
            String downloadUrl
    ) {}

    public record ScanResultResponse(
            UUID documentId,
            String status,
            boolean clean,
            String message
    ) {}
}
