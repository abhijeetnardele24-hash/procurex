package com.procurex.approval.controller;

import com.procurex.approval.dto.ApprovalDtos.*;
import com.procurex.approval.service.ApprovalService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.User;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ApprovalController {

    private final ApprovalService approvalService;

    public ApprovalController(ApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    // --- Approval Rules (FR-APR-001, FR-ADM-001) ---

    @PostMapping("/api/v1/approval-rules")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<ApprovalRuleResponse> createRule(
            @Valid @RequestBody ApprovalRuleCreateRequest request,
            @AuthenticationPrincipal User user
    ) {
        ensureHasRole(user, com.procurex.identity.domain.Role.ADMINISTRATOR);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(approvalService.createRule(request, user.getId()));
    }

    @GetMapping("/api/v1/approval-rules")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<List<ApprovalRuleResponse>> listRules(@AuthenticationPrincipal User user) {
        ensureHasRole(user, com.procurex.identity.domain.Role.ADMINISTRATOR);
        return ResponseEntity.ok(approvalService.listRules());
    }

    @PutMapping("/api/v1/approval-rules/{id}/status")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<ApprovalRuleResponse> updateRuleStatus(
            @PathVariable UUID id,
            @Valid @RequestBody ApprovalRuleStatusUpdateRequest request,
            @AuthenticationPrincipal User user
    ) {
        ensureHasRole(user, com.procurex.identity.domain.Role.ADMINISTRATOR);
        return ResponseEntity.ok(approvalService.updateRuleStatus(id, request.status(), user.getId()));
    }

    // --- Approver Tasks & Decision (FR-APR-002, FR-APR-003, FR-APR-004, FR-APR-005, FR-APR-007, FR-APR-009) ---

    @GetMapping("/api/v1/approval-tasks/pending")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('APPROVER', 'ADMINISTRATOR')")
    public ResponseEntity<List<PendingApprovalTaskResponse>> listPendingTasks(@AuthenticationPrincipal User user) {
        ensureHasAnyRole(user, com.procurex.identity.domain.Role.APPROVER, com.procurex.identity.domain.Role.ADMINISTRATOR);
        return ResponseEntity.ok(approvalService.listPendingTasksForUser(user));
    }

    @GetMapping("/api/v1/approval-tasks/overdue")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('APPROVER', 'ADMINISTRATOR')")
    public ResponseEntity<List<PendingApprovalTaskResponse>> listOverdueTasks(@AuthenticationPrincipal User user) {
        ensureHasAnyRole(user, com.procurex.identity.domain.Role.APPROVER, com.procurex.identity.domain.Role.ADMINISTRATOR);
        return ResponseEntity.ok(approvalService.getOverdueTasks());
    }

    @PostMapping("/api/v1/approval-tasks/{id}/decision")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('APPROVER', 'ADMINISTRATOR', 'REQUESTER')")
    public ResponseEntity<ApprovalStepResponse> recordDecision(
            @PathVariable UUID id,
            @Valid @RequestBody ApprovalDecisionRequest request,
            @AuthenticationPrincipal User user
    ) {
        ensureHasAnyRole(user, com.procurex.identity.domain.Role.APPROVER,
                com.procurex.identity.domain.Role.ADMINISTRATOR,
                com.procurex.identity.domain.Role.REQUESTER);
        return ResponseEntity.ok(approvalService.recordDecision(id, request, user));
    }

    // --- Approval Timeline (FR-APR-006, FR-APR-010) ---

    @GetMapping("/api/v1/approvals/requisitions/{requisitionId}/timeline")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER', 'REQUESTER')")
    public ResponseEntity<ApprovalTimelineResponse> getApprovalTimeline(
            @PathVariable UUID requisitionId,
            @AuthenticationPrincipal User user
    ) {
        ensureHasAnyRole(user, com.procurex.identity.domain.Role.ADMINISTRATOR,
                com.procurex.identity.domain.Role.APPROVER,
                com.procurex.identity.domain.Role.REQUESTER);
        return ResponseEntity.ok(approvalService.getApprovalTimeline(requisitionId));
    }

    private void ensureAuthenticated(User user) {
        if (user == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
    }

    private void ensureHasRole(User user, com.procurex.identity.domain.Role role) {
        ensureAuthenticated(user);
        if (!user.getRoles().contains(role)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: Required role " + role.name());
        }
    }

    private void ensureHasAnyRole(User user, com.procurex.identity.domain.Role... roles) {
        ensureAuthenticated(user);
        for (com.procurex.identity.domain.Role r : roles) {
            if (user.getRoles().contains(r)) {
                return;
            }
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: User does not have authorized role");
    }
}
