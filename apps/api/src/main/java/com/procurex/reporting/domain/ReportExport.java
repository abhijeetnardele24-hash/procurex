package com.procurex.reporting.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "report_exports")
public class ReportExport {

    @Id
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "report_type", nullable = false, length = 64)
    private String reportType;

    @Column(name = "export_token", nullable = false, unique = true, length = 128)
    private String exportToken;

    @Column(name = "status", nullable = false, length = 32)
    private String status = "COMPLETED";

    @Column(name = "filter_criteria_json")
    private String filterCriteriaJson;

    @Column(name = "row_count", nullable = false)
    private int rowCount = 0;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "content_csv", columnDefinition = "TEXT")
    private String contentCsv;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected ReportExport() {}

    public ReportExport(UUID orgId, UUID userId, String reportType, String exportToken,
                        String filterCriteriaJson, int rowCount, String fileName,
                        String contentCsv, Instant expiresAt) {
        this.id = UUID.randomUUID();
        this.orgId = orgId;
        this.userId = userId;
        this.reportType = reportType;
        this.exportToken = exportToken;
        this.filterCriteriaJson = filterCriteriaJson;
        this.rowCount = rowCount;
        this.fileName = fileName;
        this.contentCsv = contentCsv;
        this.expiresAt = expiresAt;
        this.status = "COMPLETED";
        this.createdAt = Instant.now();
    }

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }

    public UUID getId() { return id; }
    public UUID getOrgId() { return orgId; }
    public UUID getUserId() { return userId; }
    public String getReportType() { return reportType; }
    public String getExportToken() { return exportToken; }
    public String getStatus() { return status; }
    public String getFilterCriteriaJson() { return filterCriteriaJson; }
    public int getRowCount() { return rowCount; }
    public String getFileName() { return fileName; }
    public String getContentCsv() { return contentCsv; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCreatedAt() { return createdAt; }
}
