package com.procurex.sourcing.dto;

import com.procurex.sourcing.domain.RfqStatus;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class RfqDtos {

    public record CreateRfqRequest(
        @NotBlank(message = "Title is required") String title,
        String description,
        @NotNull(message = "Response deadline is required") @Future(message = "Deadline must be in the future") Instant responseDeadline,
        String currency,
        String deliveryRequirements,
        String commercialTerms,
        String contactName,
        String contactEmail,
        @NotEmpty(message = "At least one line item is required") List<RfqLineRequest> lines,
        List<UUID> initialVendorIds
    ) {}

    public record CreateRfqFromRequisitionRequest(
        @NotNull(message = "Requisition ID is required") UUID requisitionId,
        @NotBlank(message = "Title is required") String title,
        @NotNull(message = "Response deadline is required") @Future(message = "Deadline must be in the future") Instant responseDeadline,
        String deliveryRequirements,
        String commercialTerms,
        List<UUID> initialVendorIds
    ) {}

    public record RfqLineRequest(
        @NotBlank(message = "Description is required") String description,
        @NotNull(message = "Quantity is required") BigDecimal quantity,
        @NotBlank(message = "Unit of measure is required") String unitOfMeasure,
        UUID categoryId,
        BigDecimal targetUnitPrice,
        String specifications
    ) {}

    public record InviteVendorsRequest(
        @NotEmpty(message = "At least one vendor ID is required") List<UUID> vendorIds
    ) {}

    public record ExtendDeadlineRequest(
        @NotNull(message = "New deadline is required") @Future(message = "New deadline must be in the future") Instant newDeadline,
        @NotBlank(message = "Reason is required") String reason
    ) {}

    public record CreateClarificationRequest(
        UUID vendorId, // null for broadcast
        @NotBlank(message = "Subject is required") String subject,
        @NotBlank(message = "Message is required") String message,
        boolean isBroadcast
    ) {}

    public record UpdateRfqStatusRequest(
        @NotNull(message = "Status is required") RfqStatus status,
        String reason
    ) {}

    public record AmendRfqRequest(
        @NotBlank(message = "Title is required") String title,
        String description,
        String deliveryRequirements,
        String commercialTerms,
        @NotBlank(message = "Amendment reason is required") String amendmentReason,
        List<RfqLineRequest> lines
    ) {}

    public record RfqSummaryDto(
        UUID id,
        String rfqNumber,
        String title,
        String currency,
        RfqStatus status,
        Instant issueDate,
        Instant responseDeadline,
        int version,
        int lineCount,
        int invitedVendorCount,
        Instant createdAt
    ) {}

    public record RfqDetailDto(
        UUID id,
        UUID orgId,
        UUID requisitionId,
        String rfqNumber,
        String title,
        String description,
        String currency,
        RfqStatus status,
        Instant issueDate,
        Instant responseDeadline,
        String deliveryRequirements,
        String commercialTerms,
        String contactName,
        String contactEmail,
        int version,
        UUID createdBy,
        Instant createdAt,
        Instant updatedAt,
        List<RfqLineDto> lines,
        List<RfqVendorInvitationDto> invitations
    ) {}

    public record RfqLineDto(
        UUID id,
        int lineNumber,
        UUID categoryId,
        String description,
        BigDecimal quantity,
        String unitOfMeasure,
        BigDecimal targetUnitPrice,
        String specifications
    ) {}

    public record RfqVendorInvitationDto(
        UUID id,
        UUID vendorId,
        String vendorName,
        String status,
        Instant invitedAt
    ) {}

    public record RfqClarificationDto(
        UUID id,
        UUID rfqId,
        UUID senderId,
        UUID vendorId,
        String subject,
        String message,
        boolean isBroadcast,
        Instant createdAt
    ) {}

    public record RfqDeadlineExtensionDto(
        UUID id,
        UUID rfqId,
        Instant previousDeadline,
        Instant newDeadline,
        String reason,
        UUID actorId,
        Instant createdAt
    ) {}

    public record VendorRfqDetailResponse(
        UUID id,
        String rfqNumber,
        String title,
        String description,
        String currency,
        RfqStatus status,
        Instant issueDate,
        Instant responseDeadline,
        String deliveryRequirements,
        String commercialTerms,
        String contactName,
        String contactEmail,
        int version,
        List<VendorRfqLineDto> lines,
        RfqVendorInvitationDto myInvitation,
        List<RfqClarificationDto> publicClarifications
    ) {}

    public record VendorRfqLineDto(
        UUID id,
        int lineNumber,
        UUID categoryId,
        String description,
        BigDecimal quantity,
        String unitOfMeasure,
        String specifications
    ) {}
}
