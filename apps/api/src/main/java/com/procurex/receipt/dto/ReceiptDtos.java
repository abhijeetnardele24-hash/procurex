package com.procurex.receipt.dto;

import com.procurex.receipt.domain.DiscrepancyType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class ReceiptDtos {

    public record ReceiptLineInput(
            @NotNull(message = "PO line ID is required")
            UUID poLineId,

            @NotNull(message = "Accepted quantity is required")
            @DecimalMin(value = "0.0", inclusive = true)
            BigDecimal acceptedQuantity,

            @DecimalMin(value = "0.0", inclusive = true)
            BigDecimal rejectedQuantity,

            String notes
    ) {}

    public record ReceiptDiscrepancyInput(
            @NotNull(message = "PO line ID is required")
            UUID poLineId,

            @NotNull(message = "Discrepancy type is required")
            DiscrepancyType discrepancyType,

            @NotNull(message = "Discrepant quantity is required")
            @DecimalMin(value = "0.0001", inclusive = true)
            BigDecimal discrepantQuantity,

            @NotBlank(message = "Discrepancy description is required")
            String description
    ) {}

    public record CreateReceiptRequest(
            @NotNull(message = "PO ID is required")
            UUID poId,

            String deliveryNoteNumber,
            String carrierName,
            String trackingNumber,
            Instant receivedAt,
            String notes,

            @NotEmpty(message = "Receipt must include at least one item line")
            List<ReceiptLineInput> lines,

            List<ReceiptDiscrepancyInput> discrepancies
    ) {}

    public record ShortClosePoRequest(
            @NotBlank(message = "Short close rationale is required")
            String reason
    ) {}

    public record ReceiptLineResponse(
            UUID id,
            UUID poLineId,
            String itemDescription,
            BigDecimal acceptedQuantity,
            BigDecimal rejectedQuantity,
            String notes
    ) {}

    public record ReceiptDiscrepancyResponse(
            UUID id,
            UUID poLineId,
            String itemDescription,
            DiscrepancyType discrepancyType,
            BigDecimal discrepantQuantity,
            String description,
            boolean vendorNotified,
            Instant createdAt
    ) {}

    public record ReceiptResponse(
            UUID id,
            UUID orgId,
            String receiptNumber,
            UUID poId,
            String poNumber,
            String vendorName,
            String deliveryNoteNumber,
            String carrierName,
            String trackingNumber,
            Instant receivedAt,
            String receivedByName,
            String notes,
            Instant createdAt,
            List<ReceiptLineResponse> lines,
            List<ReceiptDiscrepancyResponse> discrepancies
    ) {}

    public record ReceiptSummaryResponse(
            UUID id,
            String receiptNumber,
            UUID poId,
            String poNumber,
            String vendorName,
            String deliveryNoteNumber,
            Instant receivedAt,
            int lineCount,
            int discrepancyCount
    ) {}
}
