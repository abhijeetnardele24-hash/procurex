package com.procurex.requisition.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class RequisitionDtos {

    public record RequisitionLineInput(
            UUID id,
            int lineNumber,
            @NotNull UUID categoryId,
            UUID catalogItemId,
            @NotBlank String description,
            @NotNull @Positive BigDecimal quantity,
            @NotNull UUID uomId,
            @NotNull @DecimalMin(value = "0.01") BigDecimal estimatedUnitPrice,
            Map<String, Object> specifications
    ) {}

    public record RequisitionLineOutput(
            UUID id,
            int lineNumber,
            UUID categoryId,
            String categoryCode,
            String categoryName,
            UUID catalogItemId,
            String catalogItemSku,
            String description,
            BigDecimal quantity,
            UUID uomId,
            String uomCode,
            String uomName,
            BigDecimal estimatedUnitPrice,
            BigDecimal lineTotal,
            Map<String, Object> specifications
    ) {}

    public record RequisitionCreateRequest(
            @NotBlank @Size(max = 255) String title,
            @NotNull UUID departmentId,
            UUID locationId,
            @NotNull LocalDate requiredByDate,
            @NotBlank String justification,
            @NotBlank @Size(min = 3, max = 3) String currency,
            @Valid List<RequisitionLineInput> lines
    ) {}

    public record RequisitionUpdateRequest(
            @NotBlank @Size(max = 255) String title,
            @NotNull UUID departmentId,
            UUID locationId,
            @NotNull LocalDate requiredByDate,
            @NotBlank String justification,
            @NotBlank @Size(min = 3, max = 3) String currency,
            @Valid List<RequisitionLineInput> lines
    ) {}

    public record CalculateLineInput(
            int lineNumber,
            @NotNull @Positive BigDecimal quantity,
            @NotNull @DecimalMin(value = "0.01") BigDecimal estimatedUnitPrice
    ) {}

    public record CalculateTotalsRequest(
            @NotEmpty @Valid List<CalculateLineInput> lines
    ) {}

    public record LineTotalResult(
            int lineNumber,
            BigDecimal quantity,
            BigDecimal estimatedUnitPrice,
            BigDecimal lineTotal
    ) {}

    public record CalculateTotalsResponse(
            List<LineTotalResult> lineTotals,
            BigDecimal grandTotal
    ) {}

    public record ValidationResultResponse(
            boolean valid,
            List<String> errors,
            List<String> warnings
    ) {}

    public record RequisitionReturnRequest(
            @NotBlank String comment
    ) {}

    public record RequisitionCancelRequest(
            @NotBlank String reason
    ) {}

    public record RequisitionResponse(
            UUID id,
            UUID orgId,
            String requisitionNumber,
            String title,
            UUID requesterId,
            String requesterName,
            UUID departmentId,
            String departmentName,
            UUID locationId,
            LocalDate requiredByDate,
            String justification,
            String currency,
            BigDecimal totalAmount,
            String status,
            int version,
            int lineCount,
            Instant submissionDate,
            Instant approvedDate,
            Instant cancelledDate,
            String returnComment,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record RequisitionDetailResponse(
            UUID id,
            UUID orgId,
            String requisitionNumber,
            String title,
            UUID requesterId,
            String requesterName,
            String requesterEmail,
            UUID departmentId,
            String departmentCode,
            String departmentName,
            UUID locationId,
            String locationName,
            LocalDate requiredByDate,
            String justification,
            String currency,
            BigDecimal totalAmount,
            String status,
            int version,
            Instant submissionDate,
            Instant approvedDate,
            Instant cancelledDate,
            String cancellationReason,
            String returnComment,
            List<RequisitionLineOutput> lines,
            List<RequisitionAttachmentOutput> attachments,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record RequisitionAttachmentOutput(
            UUID id,
            String fileName,
            long fileSizeBytes,
            String mimeType,
            UUID uploadedBy,
            Instant createdAt
    ) {}

    public record RequisitionVersionResponse(
            UUID id,
            int versionNumber,
            UUID createdBy,
            String changeSummary,
            Instant createdAt,
            String snapshotData
    ) {}
}
