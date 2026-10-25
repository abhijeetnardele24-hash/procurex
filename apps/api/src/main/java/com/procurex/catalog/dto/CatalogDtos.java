package com.procurex.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public class CatalogDtos {

    public record CategoryCreateRequest(
            UUID parentId,
            @NotBlank @Size(max = 50) @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Category code must be uppercase alphanumeric or underscores/hyphens") String code,
            @NotBlank @Size(max = 200) String name,
            String description
    ) {}

    public record CategoryStatusUpdateRequest(
            @NotBlank @Pattern(regexp = "^(ACTIVE|INACTIVE)$", message = "Status must be ACTIVE or INACTIVE") String status
    ) {}

    public record CategoryResponse(
            UUID id,
            UUID orgId,
            UUID parentId,
            String code,
            String name,
            String description,
            String path,
            String status,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record UnitOfMeasureCreateRequest(
            @NotBlank @Size(max = 20) @Pattern(regexp = "^[A-Z0-9_-]+$", message = "UOM code must be uppercase alphanumeric") String code,
            @NotBlank @Size(max = 100) String name,
            String description,
            boolean allowFractions
    ) {}

    public record UnitOfMeasureStatusUpdateRequest(
            @NotBlank @Pattern(regexp = "^(ACTIVE|INACTIVE)$", message = "Status must be ACTIVE or INACTIVE") String status
    ) {}

    public record UnitOfMeasureResponse(
            UUID id,
            UUID orgId,
            String code,
            String name,
            String description,
            boolean allowFractions,
            String status,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record CatalogItemCreateRequest(
            @NotNull UUID categoryId,
            @NotNull UUID uomId,
            @NotBlank @Size(max = 100) String sku,
            @NotBlank @Size(max = 255) String name,
            String description,
            @NotNull @PositiveOrZero BigDecimal estimatedPrice,
            @NotBlank @Size(min = 3, max = 3) String currency,
            Map<String, Object> specifications
    ) {}

    public record CatalogItemStatusUpdateRequest(
            @NotBlank @Pattern(regexp = "^(ACTIVE|INACTIVE)$", message = "Status must be ACTIVE or INACTIVE") String status
    ) {}

    public record CatalogItemResponse(
            UUID id,
            UUID orgId,
            UUID categoryId,
            UUID uomId,
            String sku,
            String name,
            String description,
            BigDecimal estimatedPrice,
            String currency,
            Map<String, Object> specifications,
            String status,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record VendorCategoryAssignRequest(
            @NotNull UUID categoryId
    ) {}

    public record VendorCategoryReviewRequest(
            @NotBlank @Pattern(regexp = "^(APPROVED|REJECTED)$", message = "Status must be APPROVED or REJECTED") String status,
            String comment
    ) {}

    public record VendorCategoryResponse(
            UUID id,
            UUID orgId,
            UUID vendorId,
            UUID categoryId,
            String categoryCode,
            String categoryName,
            String status,
            UUID reviewedBy,
            Instant reviewedAt,
            String reviewComment,
            Instant createdAt
    ) {}
}
