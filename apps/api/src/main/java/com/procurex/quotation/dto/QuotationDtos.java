package com.procurex.quotation.dto;

import com.procurex.quotation.domain.QuotationStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class QuotationDtos {

    public record QuotationLineInput(
            @NotNull(message = "RFQ line ID is required")
            UUID rfqLineId,

            @NotNull(message = "Unit price is required")
            @DecimalMin(value = "0.0", inclusive = true, message = "Unit price cannot be negative")
            BigDecimal unitPrice,

            @NotNull(message = "Quantity is required")
            @DecimalMin(value = "0.0001", inclusive = true, message = "Quantity must be greater than zero")
            BigDecimal quantity,

            Integer leadTimeDays,
            String partNumber,
            String manufacturer,
            String notes
    ) {}

    public record CreateQuotationRequest(
            @NotNull(message = "RFQ ID is required")
            UUID rfqId,

            String currency,
            LocalDate validUntil,
            Integer leadTimeDays,
            String paymentTerms,
            String warrantyTerms,
            String submissionNotes,

            @DecimalMin(value = "0.0", inclusive = true)
            BigDecimal taxAmount,

            @DecimalMin(value = "0.0", inclusive = true)
            BigDecimal shippingAmount,

            @NotEmpty(message = "Quotation must have at least one line item")
            List<QuotationLineInput> lines
    ) {}

    public record UpdateQuotationRequest(
            LocalDate validUntil,
            Integer leadTimeDays,
            String paymentTerms,
            String warrantyTerms,
            String submissionNotes,

            @DecimalMin(value = "0.0", inclusive = true)
            BigDecimal taxAmount,

            @DecimalMin(value = "0.0", inclusive = true)
            BigDecimal shippingAmount,

            List<QuotationLineInput> lines
    ) {}

    public record WithdrawQuotationRequest(
            @NotBlank(message = "Withdrawal reason is required")
            String reason
    ) {}

    public record CalculateTotalsLine(
            @NotNull BigDecimal unitPrice,
            @NotNull BigDecimal quantity
    ) {}

    public record CalculateTotalsRequest(
            @NotEmpty List<CalculateTotalsLine> lines,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            BigDecimal discountAmount
    ) {}

    public record CalculateTotalsResponse(
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            BigDecimal discountAmount,
            BigDecimal totalAmount
    ) {}

    public record LateSubmissionRequest(
            @NotBlank(message = "Authorization reason is required for late submission")
            String reason,
            String authorizedBy
    ) {}

    public record QuotationVersionResponse(
            UUID id,
            UUID quotationId,
            int versionNumber,
            String snapshotData,
            Instant createdAt
    ) {}

    public record QuotationLineResponse(
            UUID id,
            UUID rfqLineId,
            String rfqLineDescription,
            BigDecimal unitPrice,
            BigDecimal quantity,
            BigDecimal lineTotal,
            Integer leadTimeDays,
            String partNumber,
            String manufacturer,
            String notes
    ) {}

    public record QuotationResponse(
            UUID id,
            UUID rfqId,
            String rfqNumber,
            String rfqTitle,
            UUID vendorId,
            String vendorName,
            String quotationNumber,
            QuotationStatus status,
            String currency,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            BigDecimal totalAmount,
            LocalDate validUntil,
            Integer leadTimeDays,
            String paymentTerms,
            String warrantyTerms,
            String submissionNotes,
            String withdrawalReason,
            Instant submittedAt,
            Instant withdrawnAt,
            boolean isLate,
            int version,
            Instant createdAt,
            Instant updatedAt,
            List<QuotationLineResponse> lines
    ) {}

    public record QuotationSummaryResponse(
            UUID id,
            UUID rfqId,
            String rfqNumber,
            String rfqTitle,
            UUID vendorId,
            String vendorName,
            String quotationNumber,
            QuotationStatus status,
            String currency,
            BigDecimal totalAmount,
            Instant submittedAt,
            boolean isLate,
            int version
    ) {}
}
