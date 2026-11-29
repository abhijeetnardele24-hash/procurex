package com.procurex.reporting.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ReportingDtos {

    public record CategorySpendDto(
            String categoryName,
            BigDecimal totalAmount,
            long orderCount
    ) {}

    public record DepartmentSpendDto(
            String departmentName,
            BigDecimal totalAmount,
            long orderCount
    ) {}

    public record ActivityDto(
            String type,
            String description,
            String timestamp,
            String status
    ) {}

    public record DashboardMetricsResponse(
            String role,
            Map<String, Object> summaryCounters,
            List<CategorySpendDto> categoryBreakdown,
            List<DepartmentSpendDto> departmentBreakdown,
            List<ActivityDto> recentActivities
    ) {}

    public record ProcurementFilterCriteria(
            Instant startDate,
            Instant endDate,
            UUID departmentId,
            UUID categoryId,
            UUID vendorId,
            String status
    ) {}

    public record ProcurementSummaryRow(
            UUID id,
            String referenceNumber,
            String title,
            String entityType,
            String departmentName,
            String categoryName,
            String vendorName,
            BigDecimal amount,
            String currency,
            String status,
            Instant createdAt
    ) {}

    public record ExportRequest(
            String reportType,
            Instant startDate,
            Instant endDate,
            UUID departmentId,
            UUID categoryId,
            UUID vendorId,
            String status
    ) {}

    public record ExportTokenResponse(
            String exportToken,
            String fileName,
            int rowCount,
            Instant expiresAt,
            String downloadUrl
    ) {}
}
