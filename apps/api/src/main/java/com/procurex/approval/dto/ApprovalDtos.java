package com.procurex.approval.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class ApprovalDtos {

    public record ApprovalRuleCreateRequest(
            @NotBlank @Size(max = 150) String name,
            String description,
            UUID departmentId,
            UUID categoryId,
            @NotNull @PositiveOrZero BigDecimal minAmount,
            BigDecimal maxAmount,
            @Positive int stepOrder,
            @NotBlank String approverRole,
            UUID approverUserId,
            @Positive int dueDays
    ) {}

    public record ApprovalRuleResponse(
            UUID id,
            UUID orgId,
            String name,
            String description,
            UUID departmentId,
            UUID categoryId,
            BigDecimal minAmount,
            BigDecimal maxAmount,
            int stepOrder,
            String approverRole,
            UUID approverUserId,
            int dueDays,
            String status,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record ApprovalRuleStatusUpdateRequest(
            @NotBlank @Pattern(regexp = "^(ACTIVE|INACTIVE)$", message = "Status must be ACTIVE or INACTIVE") String status
    ) {}

    public record ApprovalDecisionRequest(
            @NotBlank @Pattern(regexp = "^(APPROVE|REJECT|RETURN)$", message = "Decision must be APPROVE, REJECT, or RETURN") String decision,
            String comment,
            UUID onBehalfOfId
    ) {}

    public record ApprovalDecisionResponse(
            UUID id,
            UUID stepId,
            UUID actorId,
            String actorName,
            String actingRole,
            UUID onBehalfOfId,
            String onBehalfOfName,
            String decision,
            String comment,
            int requisitionVersion,
            Instant decidedAt
    ) {}

    public record ApprovalStepResponse(
            UUID id,
            int stepOrder,
            String stepName,
            String approverRole,
            UUID assignedUserId,
            String assignedUserName,
            BigDecimal financialLimit,
            String status,
            Instant dueDate,
            boolean overdue,
            Instant completedAt,
            List<ApprovalDecisionResponse> decisions
    ) {}

    public record ApprovalTimelineResponse(
            UUID instanceId,
            UUID requisitionId,
            String requisitionNumber,
            String requisitionTitle,
            int version,
            int currentStepOrder,
            int totalSteps,
            String status,
            Instant startedAt,
            Instant completedAt,
            List<ApprovalStepResponse> steps
    ) {}

    public record PendingApprovalTaskResponse(
            UUID taskId,
            UUID instanceId,
            UUID requisitionId,
            String requisitionNumber,
            String requisitionTitle,
            String requesterName,
            BigDecimal totalAmount,
            String currency,
            int stepOrder,
            String stepName,
            String approverRole,
            Instant dueDate,
            boolean overdue
    ) {}
}
