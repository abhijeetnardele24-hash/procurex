package com.procurex.document.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "document_versions")
public class DocumentVersion {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id", nullable = false)
    private Document document;

    @Column(name = "version_number", nullable = false)
    private int versionNumber;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "file_size_bytes", nullable = false)
    private long fileSizeBytes;

    @Column(name = "checksum_sha256", nullable = false, length = 64)
    private String checksumSha256;

    @Column(name = "storage_path", nullable = false, length = 500)
    private String storagePath;

    @Column(name = "uploaded_by", nullable = false)
    private UUID uploadedBy;

    @Column(name = "change_summary", length = 255)
    private String changeSummary;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected DocumentVersion() {}

    public DocumentVersion(int versionNumber, String fileName, String contentType,
                           long fileSizeBytes, String checksumSha256, String storagePath,
                           UUID uploadedBy, String changeSummary) {
        this.id = UUID.randomUUID();
        this.versionNumber = versionNumber;
        this.fileName = fileName;
        this.contentType = contentType;
        this.fileSizeBytes = fileSizeBytes;
        this.checksumSha256 = checksumSha256;
        this.storagePath = storagePath;
        this.uploadedBy = uploadedBy;
        this.changeSummary = changeSummary;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public Document getDocument() { return document; }
    public void setDocument(Document document) { this.document = document; }
    public int getVersionNumber() { return versionNumber; }
    public String getFileName() { return fileName; }
    public String getContentType() { return contentType; }
    public long getFileSizeBytes() { return fileSizeBytes; }
    public String getChecksumSha256() { return checksumSha256; }
    public String getStoragePath() { return storagePath; }
    public UUID getUploadedBy() { return uploadedBy; }
    public String getChangeSummary() { return changeSummary; }
    public Instant getCreatedAt() { return createdAt; }
}
