package com.procurex.document.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "download_tokens")
public class DownloadToken {

    @Id
    @Column(name = "token", length = 100)
    private String token;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used", nullable = false)
    private boolean used = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected DownloadToken() {}

    public DownloadToken(String token, UUID documentId, UUID organizationId, UUID userId, Instant expiresAt) {
        this.token = token;
        this.documentId = documentId;
        this.organizationId = organizationId;
        this.userId = userId;
        this.expiresAt = expiresAt;
        this.used = false;
        this.createdAt = Instant.now();
    }

    public String getToken() { return token; }
    public UUID getDocumentId() { return documentId; }
    public UUID getOrganizationId() { return organizationId; }
    public UUID getUserId() { return userId; }
    public Instant getExpiresAt() { return expiresAt; }
    public boolean isUsed() { return used; }
    public void setUsed(boolean used) { this.used = used; }
    public Instant getCreatedAt() { return createdAt; }

    public boolean isValid() {
        return !used && expiresAt.isAfter(Instant.now());
    }
}
