package com.procurex.order.dto;

import com.procurex.order.domain.PoStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class PoDtos {

    public record PoLineInput(
            UUID categoryId,

            @NotBlank(message = "Item description is required")
            String description,

            @NotNull(message = "Quantity is required")
            @DecimalMin(value = "0.0001", inclusive = true)
            BigDecimal quantity,

            String unitOfMeasure,

            @NotNull(message = "Unit price is required")
            @DecimalMin(value = "0.0", inclusive = true)
            BigDecimal unitPrice
    ) {}

    public record CreatePoFromAwardRequest(
            @NotNull(message = "RFQ ID is required")
            UUID rfqId,

            String shippingAddress,
            String billingAddress,
            String deliveryTerms,
            LocalDate promisedDeliveryDate,
            UUID assignedApproverId
    ) {
        public CreatePoFromAwardRequest(UUID rfqId, String shippingAddress, String billingAddress, String deliveryTerms, LocalDate promisedDeliveryDate) {
            this(rfqId, shippingAddress, billingAddress, deliveryTerms, promisedDeliveryDate, null);
        }
    }

    public record SubmitForApprovalRequest(
            UUID assignedApproverId
    ) {}

    public record UpdatePoStatusRequest(
            @NotNull(message = "PO status is required")
            PoStatus status
    ) {}

    public record CreateStandalonePoRequest(
            @NotNull(message = "Vendor ID is required")
            UUID vendorId,

            UUID requisitionId,
            String currency,
            String paymentTerms,
            String deliveryTerms,
            String shippingAddress,
            String billingAddress,
            LocalDate promisedDeliveryDate,

            @DecimalMin(value = "0.0", inclusive = true)
            BigDecimal taxAmount,

            @DecimalMin(value = "0.0", inclusive = true)
            BigDecimal shippingAmount,

            @NotEmpty(message = "PO must contain at least one line item")
            List<PoLineInput> lines
    ) {}

    public record UpdatePoRequest(
            String shippingAddress,
            String billingAddress,
            String deliveryTerms,
            LocalDate promisedDeliveryDate,

            @DecimalMin(value = "0.0", inclusive = true)
            BigDecimal taxAmount,

            @DecimalMin(value = "0.0", inclusive = true)
            BigDecimal shippingAmount,

            String revisionReason,
            List<PoLineInput> lines
    ) {}

    public record VendorAcknowledgeRequest(
            @NotBlank(message = "Vendor acknowledgement reference is required")
            String acknowledgementRef,

            LocalDate promisedDeliveryDate
    ) {}

    public record CancelPoRequest(
            @NotBlank(message = "Cancellation reason is required")
            String reason
    ) {}

    public record PurchaseOrderLineResponse(
            UUID id,
            int lineNumber,
            UUID categoryId,
            String description,
            BigDecimal quantity,
            String unitOfMeasure,
            BigDecimal unitPrice,
            BigDecimal lineTotal,
            BigDecimal receivedQuantity
    ) {}

    public record PurchaseOrderRevisionResponse(
            UUID id,
            int revisionNumber,
            String revisionReason,
            String createdByName,
            Instant createdAt
    ) {}

    public record PurchaseOrderDetailResponse(
            UUID id,
            UUID orgId,
            String poNumber,
            UUID rfqId,
            String rfqNumber,
            UUID quotationId,
            UUID requisitionId,
            UUID vendorId,
            String vendorName,
            String vendorTaxId,
            String vendorContactEmail,
            PoStatus status,
            String currency,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            BigDecimal totalAmount,
            String paymentTerms,
            String deliveryTerms,
            String shippingAddress,
            String billingAddress,
            LocalDate promisedDeliveryDate,
            String vendorAcknowledgementRef,
            Instant vendorAcknowledgedAt,
            Instant issuedAt,
            Instant approvedAt,
            Instant cancelledAt,
            String cancellationReason,
            int revision,
            Instant createdAt,
            Instant updatedAt,
            List<PurchaseOrderLineResponse> lines,
            List<PurchaseOrderRevisionResponse> revisions
    ) {}

    public record PurchaseOrderSummaryResponse(
            UUID id,
            String poNumber,
            UUID vendorId,
            String vendorName,
            PoStatus status,
            String currency,
            BigDecimal totalAmount,
            int revision,
            Instant issuedAt,
            LocalDate promisedDeliveryDate,
            Instant createdAt
    ) {}

    public record PrintablePoResponse(
            PurchaseOrderDetailResponse order,
            String organizationName,
            String organizationTaxId,
            String renderedHtml
    ) {}
}
