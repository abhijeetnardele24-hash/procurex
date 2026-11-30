package com.procurex.approval.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.approval.domain.ApprovalDecision;
import com.procurex.approval.domain.ApprovalInstance;
import com.procurex.approval.domain.ApprovalRule;
import com.procurex.approval.domain.ApprovalStep;
import com.procurex.approval.dto.ApprovalDtos.*;
import com.procurex.approval.repository.ApprovalDecisionRepository;
import com.procurex.approval.repository.ApprovalInstanceRepository;
import com.procurex.approval.repository.ApprovalRuleRepository;
import com.procurex.approval.repository.ApprovalStepRepository;
import com.procurex.audit.service.AuditService;
import com.procurex.common.context.TenantContext;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.UserRepository;
import com.procurex.requisition.domain.Requisition;
import com.procurex.requisition.repository.RequisitionRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApprovalService {

    private final ApprovalRuleRepository ruleRepository;
    private final ApprovalInstanceRepository instanceRepository;
    private final ApprovalStepRepository stepRepository;
    private final ApprovalDecisionRepository decisionRepository;
    private final RequisitionRepository requisitionRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final com.procurex.organization.service.DelegationService delegationService;
    private final com.procurex.notification.service.NotificationService notificationService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @org.springframework.beans.factory.annotation.Autowired
    public ApprovalService(ApprovalRuleRepository ruleRepository,
                           ApprovalInstanceRepository instanceRepository,
                           ApprovalStepRepository stepRepository,
                           ApprovalDecisionRepository decisionRepository,
                           RequisitionRepository requisitionRepository,
                           UserRepository userRepository,
                           AuditService auditService,
                           com.procurex.organization.service.DelegationService delegationService,
                           com.procurex.notification.service.NotificationService notificationService) {
        this.ruleRepository = ruleRepository;
        this.instanceRepository = instanceRepository;
        this.stepRepository = stepRepository;
        this.decisionRepository = decisionRepository;
        this.requisitionRepository = requisitionRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.delegationService = delegationService;
        this.notificationService = notificationService;
    }

    public ApprovalService(ApprovalRuleRepository ruleRepository,
                           ApprovalInstanceRepository instanceRepository,
                           ApprovalStepRepository stepRepository,
                           ApprovalDecisionRepository decisionRepository,
                           RequisitionRepository requisitionRepository,
                           UserRepository userRepository,
                           AuditService auditService,
                           com.procurex.organization.service.DelegationService delegationService) {
        this(ruleRepository, instanceRepository, stepRepository, decisionRepository, requisitionRepository, userRepository, auditService, delegationService, null);
    }

    private UUID getTenantId() {
        UUID tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Organization context missing");
        }
        return tenantId;
    }

    // --- Approval Rule Management (FR-APR-001, FR-ADM-001) ---

    @Transactional
    public ApprovalRuleResponse createRule(ApprovalRuleCreateRequest request, UUID actorId) {
        UUID orgId = getTenantId();

        ApprovalRule rule = new ApprovalRule(
                orgId,
                request.name().trim(),
                request.description(),
                request.departmentId(),
                request.categoryId(),
                request.minAmount(),
                request.maxAmount(),
                request.stepOrder(),
                request.approverRole().trim().toUpperCase(),
                request.approverUserId(),
                request.dueDays()
        );
        ApprovalRule saved = ruleRepository.save(rule);

        auditService.logEvent(
                orgId,
                actorId != null ? actorId.toString() : "SYSTEM",
                "APPROVAL_RULE_CREATED",
                "APPROVAL_RULE",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("name", saved.getName(), "role", saved.getApproverRole(), "stepOrder", saved.getStepOrder())
        );

        return mapRule(saved);
    }

    @Transactional(readOnly = true)
    public List<ApprovalRuleResponse> listRules() {
        UUID orgId = getTenantId();
        return ruleRepository.findByOrgIdOrderByStepOrderAsc(orgId).stream().map(this::mapRule).toList();
    }

    @Transactional
    public ApprovalRuleResponse updateRuleStatus(UUID id, String status, UUID actorId) {
        UUID orgId = getTenantId();
        ApprovalRule rule = ruleRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Approval rule not found"));

        rule.setStatus(status);
        ApprovalRule saved = ruleRepository.save(rule);

        auditService.logEvent(
                orgId,
                actorId != null ? actorId.toString() : "SYSTEM",
                "APPROVAL_RULE_STATUS_CHANGED",
                "APPROVAL_RULE",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("name", saved.getName(), "status", status)
        );

        return mapRule(saved);
    }

    // --- Workflow Generation (FR-APR-001, FR-APR-002) ---

    @Transactional
    public ApprovalInstance generateApprovalWorkflow(Requisition requisition) {
        UUID orgId = requisition.getOrgId();

        // Query matching rules for this organization
        List<ApprovalRule> activeRules = ruleRepository.findByOrgIdAndStatusOrderByStepOrderAsc(orgId, "ACTIVE");
        List<ApprovalRule> matchingRules = activeRules.stream()
                .filter(r -> (r.getDepartmentId() == null || r.getDepartmentId().equals(requisition.getDepartmentId()))
                        && requisition.getTotalAmount().compareTo(r.getMinAmount()) >= 0
                        && (r.getMaxAmount() == null || requisition.getTotalAmount().compareTo(r.getMaxAmount()) <= 0))
                .sorted(Comparator.comparingInt(ApprovalRule::getStepOrder))
                .toList();

        List<ApprovalStep> stepsToCreate = new ArrayList<>();
        if (!matchingRules.isEmpty()) {
            int currentOrder = 1;
            for (ApprovalRule rule : matchingRules) {
                Instant dueDate = Instant.now().plus(rule.getDueDays(), ChronoUnit.DAYS);
                ApprovalStep step = new ApprovalStep(
                        currentOrder++,
                        rule.getName(),
                        rule.getApproverRole(),
                        rule.getApproverUserId(),
                        rule.getMaxAmount(),
                        dueDate
                );
                stepsToCreate.add(step);
            }
        } else {
            // Standard fallback 2-stage workflow: Department Level (under 50k), Executive Review (above 50k)
            Instant d1 = Instant.now().plus(3, ChronoUnit.DAYS);
            stepsToCreate.add(new ApprovalStep(1, "Department Review", "APPROVER", null, new BigDecimal("50000.00"), d1));

            if (requisition.getTotalAmount().compareTo(new BigDecimal("50000.00")) > 0) {
                Instant d2 = Instant.now().plus(5, ChronoUnit.DAYS);
                stepsToCreate.add(new ApprovalStep(2, "Executive Approval", "APPROVER", null, null, d2));
            }
        }

        ApprovalInstance instance = new ApprovalInstance(orgId, requisition.getId(), requisition.getVersion(), stepsToCreate.size());
        for (ApprovalStep step : stepsToCreate) {
            instance.addStep(step);
        }

        requisition.setStatus("SUBMITTED");
        requisitionRepository.save(requisition);

        ApprovalInstance saved = instanceRepository.save(instance);

        if (notificationService != null) {
            saved.getSteps().stream()
                    .filter(s -> "IN_PROGRESS".equals(s.getStatus()))
                    .findFirst()
                    .ifPresent(firstStep -> notifyAssignedApprovers(
                            orgId,
                            firstStep,
                            requisition.getRequesterId(),
                            "Approval Required: " + requisition.getRequisitionNumber(),
                            "Requisition " + requisition.getRequisitionNumber() + " (" + requisition.getTitle() + ") requires your approval decision."
                    ));
        }

        auditService.logEvent(
                orgId,
                "SYSTEM",
                "APPROVAL_WORKFLOW_GENERATED",
                "APPROVAL_INSTANCE",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("requisitionId", requisition.getId(), "totalSteps", saved.getTotalSteps())
        );

        if (notificationService != null) {
            notificationService.sendInAppNotification(
                    orgId,
                    requisition.getRequesterId(),
                    "Requisition Submitted",
                    "Requisition " + requisition.getRequisitionNumber() + " was submitted for approval (" + saved.getTotalSteps() + " step(s)).",
                    "REQUISITION_SUBMITTED",
                    "REQUISITION",
                    requisition.getId().toString()
            );
            saved.getSteps().stream()
                    .filter(s -> "IN_PROGRESS".equals(s.getStatus()))
                    .findFirst()
                    .ifPresent(firstStep -> notifyAssignedApprovers(orgId, requisition, firstStep));
        }

        return saved;
    }

    private void notifyAssignedApprovers(UUID orgId, Requisition requisition, ApprovalStep step) {
        if (notificationService == null) {
            return;
        }
        if (step.getAssignedUserId() != null) {
            if (!step.getAssignedUserId().equals(requisition.getRequesterId())) {
                notificationService.sendInAppNotification(
                        orgId,
                        step.getAssignedUserId(),
                        "Approval Task Assigned",
                        "Requisition " + requisition.getRequisitionNumber() + " requires your " + step.getStepName() + " approval.",
                        "APPROVAL_TASK_ASSIGNED",
                        "REQUISITION",
                        requisition.getId().toString()
                );
            }
            return;
        }
        userRepository.findByOrganizationIdOrderByFirstNameAscLastNameAsc(orgId).stream()
                .filter(u -> "ACTIVE".equalsIgnoreCase(u.getStatus())
                        && !u.getId().equals(requisition.getRequesterId())
                        && u.getRoles().stream().anyMatch(r -> r.name().equalsIgnoreCase(step.getApproverRole())))
                .forEach(approver -> notificationService.sendInAppNotification(
                        orgId,
                        approver.getId(),
                        "Approval Task Assigned",
                        "Requisition " + requisition.getRequisitionNumber() + " requires " + step.getStepName() + " approval.",
                        "APPROVAL_TASK_ASSIGNED",
                        "REQUISITION",
                        requisition.getId().toString()
                ));
    }

    // --- Decision Execution (FR-APR-003, FR-APR-004, FR-APR-005, FR-APR-006, FR-APR-007) ---

    @Transactional
    public ApprovalStepResponse recordDecision(UUID taskId, ApprovalDecisionRequest request, User actor) {
        UUID orgId = getTenantId();

        ApprovalStep step = stepRepository.findById(taskId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Approval task not found"));

        ApprovalInstance instance = step.getInstance();
        if (!orgId.equals(instance.getOrgId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Approval task not found");
        }

        Requisition requisition = requisitionRepository.findByOrgIdAndId(orgId, instance.getRequisitionId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Associated requisition not found"));

        // FR-APR-005: Self-approval prevention (check first so self-approval attempts are flagged)
        if (actor.getId().equals(requisition.getRequesterId())) {
            auditService.logEvent(
                    orgId,
                    actor.getEmail(),
                    "SELF_APPROVAL_ATTEMPT_BLOCKED",
                    "REQUISITION",
                    requisition.getId().toString(),
                    "DENIED",
                    Map.of("actorId", actor.getId(), "requesterId", requisition.getRequesterId())
            );
            throw new ApiException(HttpStatus.FORBIDDEN, "Self-approval is prohibited; requesters cannot approve their own requisitions");
        }

        // Only active APPROVER or ADMINISTRATOR can decide approval tasks
        boolean isApprover = actor.getRoles().contains(Role.APPROVER);
        boolean isAdmin = actor.getRoles().contains(Role.ADMINISTRATOR);
        if (!isApprover && !isAdmin) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only active approvers can decide approval tasks");
        }

        // Verify task is currently active
        if (!"IN_PROGRESS".equals(step.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Approval task is not currently in progress. Status: " + step.getStatus());
        }

        // Verify assignment: user must be assigned, delegated, or match approver role
        boolean isAssigned = false;
        if (step.getAssignedUserId() != null) {
            if (step.getAssignedUserId().equals(actor.getId())) {
                isAssigned = true;
            } else if (delegationService != null && delegationService.isDelegated(orgId, step.getAssignedUserId(), actor.getId(), Instant.now())) {
                isAssigned = true;
            }
        } else {
            if (step.getApproverRole() == null || actor.getRoles().stream().anyMatch(r -> r.name().equalsIgnoreCase(step.getApproverRole())) || isAdmin) {
                isAssigned = true;
            }
        }
        if (!isAssigned) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not assigned to this approval task");
        }

        // Separation of duties: approver cannot approve multiple sequential stages for the same requisition
        List<ApprovalStep> allSteps = stepRepository.findByInstanceIdOrderByStepOrderAsc(instance.getId());
        for (ApprovalStep s : allSteps) {
            if (s.getStepOrder() < step.getStepOrder() && "APPROVED".equalsIgnoreCase(s.getStatus())) {
                if (s.getDecisions() != null) {
                    for (ApprovalDecision d : s.getDecisions()) {
                        if (actor.getId().equals(d.getActorId())) {
                            auditService.logEvent(
                                    orgId,
                                    actor.getEmail(),
                                    "SEPARATION_OF_DUTIES_BLOCKED",
                                    "REQUISITION",
                                    requisition.getId().toString(),
                                    "DENIED",
                                    Map.of("actorId", actor.getId(), "previousStepOrder", s.getStepOrder())
                            );
                            throw new ApiException(HttpStatus.FORBIDDEN, "Separation of duties violation: approver cannot approve multiple sequential stages for the same requisition");
                        }
                    }
                }
            }
        }

        // FR-APR-004: Financial authority limit check
        if ("APPROVE".equalsIgnoreCase(request.decision()) && step.getFinancialLimit() != null) {
            if (requisition.getTotalAmount().compareTo(step.getFinancialLimit()) > 0) {
                throw new ApiException(HttpStatus.FORBIDDEN,
                        "Requisition total (" + requisition.getTotalAmount() + ") exceeds approver financial authority limit (" + step.getFinancialLimit() + ")");
            }
        }

        // FR-APR-003: Mandatory comments on REJECT or RETURN
        if (("REJECT".equalsIgnoreCase(request.decision()) || "RETURN".equalsIgnoreCase(request.decision()))
                && (request.comment() == null || request.comment().trim().isEmpty())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Comment is mandatory when rejecting or returning an approval task");
        }

        // Create data snapshot for audit and history (FR-APR-006)
        String dataSnapshot;
        try {
            Map<String, Object> snapshot = new HashMap<>();
            snapshot.put("requisitionNumber", requisition.getRequisitionNumber());
            snapshot.put("totalAmount", requisition.getTotalAmount());
            snapshot.put("currency", requisition.getCurrency());
            snapshot.put("version", requisition.getVersion());
            snapshot.put("decision", request.decision());
            snapshot.put("decidedBy", actor.getFullName());
            dataSnapshot = objectMapper.writeValueAsString(snapshot);
        } catch (Exception e) {
            dataSnapshot = "{}";
        }

        String primaryRole = actor.getRoles().stream().findFirst().map(Role::name).orElse("APPROVER");
        ApprovalDecision decision = new ApprovalDecision(
                actor.getId(),
                primaryRole,
                request.onBehalfOfId(),
                request.decision().toUpperCase(),
                request.comment() != null ? request.comment().trim() : null,
                requisition.getVersion(),
                dataSnapshot
        );
        step.addDecision(decision);
        step.setCompletedAt(Instant.now());

        if ("APPROVE".equalsIgnoreCase(request.decision())) {
            step.setStatus("APPROVED");

            if (instance.getCurrentStepOrder() < instance.getTotalSteps()) {
                // Advance to next sequential step (FR-APR-002)
                instance.setCurrentStepOrder(instance.getCurrentStepOrder() + 1);
                stepRepository.findByInstanceIdAndStepOrder(instance.getId(), instance.getCurrentStepOrder())
                        .ifPresent(nextStep -> {
                            nextStep.setStatus("IN_PROGRESS");
                            notifyAssignedApprovers(orgId, requisition, nextStep);
                        });
            } else {
                // Final step approved -> Requisition is fully approved
                instance.setStatus("APPROVED");
                instance.setCompletedAt(Instant.now());
                requisition.setStatus("APPROVED");
                requisition.setApprovedDate(Instant.now());
                requisitionRepository.save(requisition);
                if (notificationService != null) {
                    notificationService.sendInAppNotification(
                            orgId,
                            requisition.getRequesterId(),
                            "Requisition Approved",
                            "Requisition " + requisition.getRequisitionNumber() + " has been fully approved.",
                            "REQUISITION_APPROVED",
                            "REQUISITION",
                            requisition.getId().toString()
                    );
                }
            }
        } else if ("REJECT".equalsIgnoreCase(request.decision())) {
            // FR-APR-007: Terminal state REJECTED, cannot proceed to sourcing
            step.setStatus("REJECTED");
            instance.setStatus("REJECTED");
            instance.setCompletedAt(Instant.now());
            requisition.setStatus("REJECTED");
            requisitionRepository.save(requisition);
            if (notificationService != null) {
                notificationService.sendInAppNotification(
                        orgId,
                        requisition.getRequesterId(),
                        "Requisition Rejected",
                        "Requisition " + requisition.getRequisitionNumber() + " was rejected: " + (request.comment() != null ? request.comment() : ""),
                        "REQUISITION_REJECTED",
                        "REQUISITION",
                        requisition.getId().toString()
                );
            }
        } else if ("RETURN".equalsIgnoreCase(request.decision())) {
            step.setStatus("RETURNED");
            instance.setStatus("RETURNED");
            instance.setCompletedAt(Instant.now());
            requisition.setStatus("RETURNED_FOR_CORRECTION");
            requisition.setReturnComment(request.comment());
            requisition.setVersion(requisition.getVersion() + 1);
            requisitionRepository.save(requisition);
            if (notificationService != null) {
                notificationService.sendInAppNotification(
                        orgId,
                        requisition.getRequesterId(),
                        "Requisition Returned for Correction",
                        "Requisition " + requisition.getRequisitionNumber() + " was returned: " + (request.comment() != null ? request.comment() : ""),
                        "REQUISITION_RETURNED",
                        "REQUISITION",
                        requisition.getId().toString()
                );
            }
        }

        instanceRepository.save(instance);
        ApprovalStep savedStep = stepRepository.save(step);

        if (notificationService != null) {
            if ("APPROVE".equalsIgnoreCase(request.decision())) {
                if ("APPROVED".equals(instance.getStatus())) {
                    notificationService.sendInAppNotificationIdempotent(
                            orgId,
                            requisition.getRequesterId(),
                            "Requisition Approved: " + requisition.getRequisitionNumber(),
                            "Your requisition " + requisition.getRequisitionNumber() + " has received final approval.",
                            "REQUISITION_APPROVED",
                            "REQUISITION",
                            requisition.getId().toString()
                    );
                } else {
                    stepRepository.findByInstanceIdAndStepOrder(instance.getId(), instance.getCurrentStepOrder())
                            .ifPresent(nextStep -> notifyAssignedApprovers(
                                    orgId,
                                    nextStep,
                                    actor.getId(),
                                    "Approval Required: " + requisition.getRequisitionNumber(),
                                    "Requisition " + requisition.getRequisitionNumber() + " has advanced to step " + nextStep.getStepName() + " for your review."
                            ));
                }
            } else if ("REJECT".equalsIgnoreCase(request.decision())) {
                notificationService.sendInAppNotificationIdempotent(
                        orgId,
                        requisition.getRequesterId(),
                        "Requisition Rejected: " + requisition.getRequisitionNumber(),
                        "Your requisition " + requisition.getRequisitionNumber() + " was rejected during approval review.",
                        "REQUISITION_REJECTED",
                        "REQUISITION",
                        requisition.getId().toString()
                );
            } else if ("RETURN".equalsIgnoreCase(request.decision())) {
                notificationService.sendInAppNotificationIdempotent(
                        orgId,
                        requisition.getRequesterId(),
                        "Requisition Returned: " + requisition.getRequisitionNumber(),
                        "Your requisition " + requisition.getRequisitionNumber() + " was returned for correction.",
                        "REQUISITION_RETURNED",
                        "REQUISITION",
                        requisition.getId().toString()
                );
            }
        }

        auditService.logEvent(
                orgId,
                actor.getEmail(),
                "APPROVAL_DECISION_RECORDED",
                "APPROVAL_STEP",
                savedStep.getId().toString(),
                "SUCCESS",
                Map.of("decision", request.decision(), "requisitionNumber", requisition.getRequisitionNumber())
        );

        return mapStep(savedStep);
    }

    private void notifyAssignedApprovers(UUID orgId, ApprovalStep step, UUID excludeUserId, String title, String message) {
        if (notificationService == null || step == null) {
            return;
        }
        String refId = step.getId() != null ? step.getId().toString() : null;
        if (step.getAssignedUserId() != null) {
            if (!step.getAssignedUserId().equals(excludeUserId)) {
                notificationService.sendInAppNotificationIdempotent(
                        orgId, step.getAssignedUserId(), title, message,
                        "APPROVAL_TASK_ASSIGNED", "APPROVAL_STEP", refId
                );
            }
            return;
        }
        Role targetRole = Role.APPROVER;
        if (step.getApproverRole() != null) {
            targetRole = switch (step.getApproverRole().trim().toUpperCase()) {
                case "ADMINISTRATOR" -> Role.ADMINISTRATOR;
                case "REQUESTER" -> Role.REQUESTER;
                case "VENDOR_USER" -> Role.VENDOR_USER;
                default -> Role.APPROVER;
            };
        }
        List<User> recipients = userRepository.findByOrganizationIdAndRolesContainingAndStatus(orgId, targetRole, "ACTIVE");
        for (User recipient : recipients) {
            if (!recipient.getId().equals(excludeUserId)) {
                notificationService.sendInAppNotificationIdempotent(
                        orgId, recipient.getId(), title, message,
                        "APPROVAL_TASK_ASSIGNED", "APPROVAL_STEP", refId
                );
            }
        }
    }

    // --- Material Change Re-approval Invalidation (FR-APR-008) ---

    @Transactional
    public void invalidateApprovalsOnMaterialChange(UUID requisitionId, UUID actorId) {
        UUID orgId = getTenantId();
        instanceRepository.findTopByOrgIdAndRequisitionIdOrderByVersionDesc(orgId, requisitionId)
                .ifPresent(instance -> {
                    if ("APPROVED".equals(instance.getStatus()) || "PENDING".equals(instance.getStatus())) {
                        instance.setStatus("INVALIDATED");
                        instanceRepository.save(instance);

                        auditService.logEvent(
                                orgId,
                                actorId != null ? actorId.toString() : "SYSTEM",
                                "APPROVAL_WORKFLOW_INVALIDATED",
                                "APPROVAL_INSTANCE",
                                instance.getId().toString(),
                                "SUCCESS",
                                Map.of("requisitionId", requisitionId, "reason", "Material change made to requisition")
                        );
                    }
                });
    }

    // --- Overdue & Inbox Tasks (FR-APR-009, FR-APR-010) ---

    @Transactional(readOnly = true)
    public List<PendingApprovalTaskResponse> listPendingTasksForUser(User user) {
        UUID orgId = getTenantId();
        List<String> roleNames = user.getRoles().stream().map(Role::name).toList();
        List<ApprovalStep> steps = stepRepository.findPendingStepsForUser(orgId, user.getId(), roleNames);

        Instant now = Instant.now();
        return steps.stream().map(s -> {
            Requisition req = requisitionRepository.findById(s.getInstance().getRequisitionId()).orElse(null);
            User reqUser = req != null ? userRepository.findById(req.getRequesterId()).orElse(null) : null;
            boolean overdue = s.getDueDate().isBefore(now);

            return new PendingApprovalTaskResponse(
                    s.getId(),
                    s.getInstance().getId(),
                    s.getInstance().getRequisitionId(),
                    req != null ? req.getRequisitionNumber() : "",
                    req != null ? req.getTitle() : "",
                    reqUser != null ? reqUser.getFullName() : "Unknown",
                    req != null ? req.getTotalAmount() : BigDecimal.ZERO,
                    req != null ? req.getCurrency() : "USD",
                    s.getStepOrder(),
                    s.getStepName(),
                    s.getApproverRole(),
                    s.getDueDate(),
                    overdue
            );
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<PendingApprovalTaskResponse> getOverdueTasks() {
        UUID orgId = getTenantId();
        List<ApprovalStep> overdueSteps = stepRepository.findOverdueSteps(orgId, Instant.now());

        return overdueSteps.stream().map(s -> {
            Requisition req = requisitionRepository.findById(s.getInstance().getRequisitionId()).orElse(null);
            User reqUser = req != null ? userRepository.findById(req.getRequesterId()).orElse(null) : null;

            return new PendingApprovalTaskResponse(
                    s.getId(),
                    s.getInstance().getId(),
                    s.getInstance().getRequisitionId(),
                    req != null ? req.getRequisitionNumber() : "",
                    req != null ? req.getTitle() : "",
                    reqUser != null ? reqUser.getFullName() : "Unknown",
                    req != null ? req.getTotalAmount() : BigDecimal.ZERO,
                    req != null ? req.getCurrency() : "USD",
                    s.getStepOrder(),
                    s.getStepName(),
                    s.getApproverRole(),
                    s.getDueDate(),
                    true
            );
        }).toList();
    }

    // --- Approval Timeline (FR-APR-010) ---

    @Transactional(readOnly = true)
    public ApprovalTimelineResponse getApprovalTimeline(UUID requisitionId) {
        UUID orgId = getTenantId();
        Requisition requisition = requisitionRepository.findByOrgIdAndId(orgId, requisitionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Requisition not found"));

        ApprovalInstance instance = instanceRepository.findTopByOrgIdAndRequisitionIdOrderByVersionDesc(orgId, requisitionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Approval workflow instance not found for requisition"));

        List<ApprovalStep> steps = stepRepository.findByInstanceIdOrderByStepOrderAsc(instance.getId());
        List<ApprovalStepResponse> stepResponses = steps.stream().map(this::mapStep).toList();

        return new ApprovalTimelineResponse(
                instance.getId(),
                requisition.getId(),
                requisition.getRequisitionNumber(),
                requisition.getTitle(),
                instance.getVersion(),
                instance.getCurrentStepOrder(),
                instance.getTotalSteps(),
                instance.getStatus(),
                instance.getStartedAt(),
                instance.getCompletedAt(),
                stepResponses
        );
    }

    // --- Helper Mappers ---

    private ApprovalRuleResponse mapRule(ApprovalRule r) {
        return new ApprovalRuleResponse(
                r.getId(), r.getOrgId(), r.getName(), r.getDescription(),
                r.getDepartmentId(), r.getCategoryId(), r.getMinAmount(), r.getMaxAmount(),
                r.getStepOrder(), r.getApproverRole(), r.getApproverUserId(), r.getDueDays(),
                r.getStatus(), r.getCreatedAt(), r.getUpdatedAt()
        );
    }

    private ApprovalStepResponse mapStep(ApprovalStep s) {
        String assignedName = s.getAssignedUserId() != null
                ? userRepository.findById(s.getAssignedUserId()).map(User::getFullName).orElse(null)
                : null;
        boolean overdue = s.getDueDate() != null && s.getDueDate().isBefore(Instant.now()) && !"APPROVED".equals(s.getStatus());

        List<ApprovalDecisionResponse> decisions = s.getDecisions().stream().map(d -> {
            String actorName = userRepository.findById(d.getActorId()).map(User::getFullName).orElse("Unknown");
            String delegateName = d.getOnBehalfOfId() != null
                    ? userRepository.findById(d.getOnBehalfOfId()).map(User::getFullName).orElse(null)
                    : null;
            return new ApprovalDecisionResponse(
                    d.getId(), s.getId(), d.getActorId(), actorName, d.getActingRole(),
                    d.getOnBehalfOfId(), delegateName, d.getDecision(), d.getComment(),
                    d.getRequisitionVersion(), d.getDecidedAt()
            );
        }).toList();

        return new ApprovalStepResponse(
                s.getId(), s.getStepOrder(), s.getStepName(), s.getApproverRole(),
                s.getAssignedUserId(), assignedName, s.getFinancialLimit(), s.getStatus(),
                s.getDueDate(), overdue, s.getCompletedAt(), decisions
        );
    }
}
