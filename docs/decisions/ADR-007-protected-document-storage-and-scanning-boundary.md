# ADR-007: Protected Document Storage and Malware Scanning Boundary

## Status
Accepted

## Context
Requisitions and vendor compliance records require supporting document attachments (PDFs, certifications, tax documents). File uploads present significant security risks (remote code execution, malware distribution, path traversal, unauthorized disclosure) (SRS Section 6.15, FR-DOC-001, FR-DOC-002, FR-DOC-003, FR-DOC-005, FR-DOC-006).

## Decision
1. **Allowed File Types and Limits**:
   - Permitted MIME types: `application/pdf`, `image/png`, `image/jpeg`.
   - Maximum file size: 10 MB per file (`10,485,760` bytes).
   - Strict validation: Check declared MIME type, file extension, and **magic bytes** (file signature header inspection) to block renamed executables (e.g. `.exe`, `.bat`, `.sh`, `.jsp`).
2. **Storage Architecture**:
   - Files are stored outside the web root via an abstract `StorageService` interface:
     - Local development: File system storage in a designated protected scratch directory (`./data/attachments`).
     - Cloud / Production: S3-compatible object storage (e.g. Neon Object Storage or AWS S3).
   - Database stores document metadata: `id (UUID)`, `organization_id`, `owning_entity_type`, `owning_entity_id`, `filename`, `content_type`, `byte_size`, `sha256_checksum`, `scan_status`, `storage_path`, `created_at`, `created_by`.
3. **Download Security (`FR-DOC-003`, `FR-DOC-005`)**:
   - Public bucket access is strictly forbidden.
   - Downloads require runtime authorization matching tenant and role permissions.
   - Files are served with protective HTTP headers:
     - `Content-Disposition: attachment; filename="safe_filename.pdf"`
     - `X-Content-Type-Options: nosniff`
     - `Content-Security-Policy: default-src 'none'; sandbox`
4. **Malware Scanning Boundary (`FR-DOC-004`)**:
   - Uploaded documents receive initial status `UNSCANNED`.
   - `FR-DOC-004` (active malware scanning provider integration) is **explicitly deferred** to Phase 2 per prompt Section 2.
   - The application provides a clean `MalwareScanner` adapter interface ready for ClamAV / AWS GuardDuty / external API integration without falsely claiming live scanning.

## Consequences
- **Positive**: Complete defense against uploaded file execution, predictable document ownership and retention.
- **Negative**: Downloads must pass through an authorized application proxy or time-limited presigned URL.
