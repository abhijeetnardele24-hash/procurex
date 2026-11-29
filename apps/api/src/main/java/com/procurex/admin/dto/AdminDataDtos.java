package com.procurex.admin.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public class AdminDataDtos {

    public record EntitySummary(
            String entity,
            String label,
            long totalCount
    ) {}

    public record DataCenterSummaryResponse(
            List<EntitySummary> entities
    ) {}

    public record AdminDataRecord(
            String id,
            String code,
            String title,
            String subtitle,
            String status,
            Instant createdAt,
            Map<String, String> metadata
    ) {}

    public record AdminDataPageResponse(
            String entity,
            int page,
            int size,
            long totalElements,
            int totalPages,
            List<AdminDataRecord> content
    ) {}
}
