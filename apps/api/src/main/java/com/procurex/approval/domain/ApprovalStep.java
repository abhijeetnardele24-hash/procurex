package com.procurex.approval.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "approval_steps")
public class ApprovalStep {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "instance_id", nullable = false)
    @JsonIgnore
    private ApprovalInstance instance;

    @Column(name = "step_order", nullable = false)
    private int stepOrder;

    @Column(name = "step_name", nullable = false, length = 150)
    private String stepName;

    @Column(name = "approver_role", nullable = false, length = 50)
    private String approverRole;

    @Column(name = "assigned_user_id")
    private UUID assignedUserId;

    @Column(name = "financial_limit", precision = 15, scale = 2)
    private BigDecimal financialLimit;

    @Column(nullable = false, length = 30)
    private String status = "PENDING"; // PENDING, IN_PROGRESS, APPROVED, REJECTED, RETURNED, SKIPPED

    @Column(name = "due_date", nullable = false)
    private Instant dueDate;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "step", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<ApprovalDecision> decisions = new ArrayList<>();

    public ApprovalStep() {
    }

    public ApprovalStep(int stepOrder, String stepName, String approverRole, UUID assignedUserId,
                        BigDecimal financialLimit, Instant dueDate) {
        this.stepOrder = stepOrder;
        this.stepName = stepName;
        this.approverRole = approverRole;
        this.assignedUserId = assignedUserId;
        this.financialLimit = financialLimit;
        this.dueDate = dueDate;
        this.status = stepOrder == 1 ? "IN_PROGRESS" : "PENDING";
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public ApprovalInstance getInstance() {
        return instance;
    }

    public void setInstance(ApprovalInstance instance) {
        this.instance = instance;
    }

    public int getStepOrder() {
        return stepOrder;
    }

    public void setStepOrder(int stepOrder) {
        this.stepOrder = stepOrder;
    }

    public String getStepName() {
        return stepName;
    }

    public void setStepName(String stepName) {
        this.stepName = stepName;
    }

    public String getApproverRole() {
        return approverRole;
    }

    public void setApproverRole(String approverRole) {
        this.approverRole = approverRole;
    }

    public UUID getAssignedUserId() {
        return assignedUserId;
    }

    public void setAssignedUserId(UUID assignedUserId) {
        this.assignedUserId = assignedUserId;
    }

    public BigDecimal getFinancialLimit() {
        return financialLimit;
    }

    public void setFinancialLimit(BigDecimal financialLimit) {
        this.financialLimit = financialLimit;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getDueDate() {
        return dueDate;
    }

    public void setDueDate(Instant dueDate) {
        this.dueDate = dueDate;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<ApprovalDecision> getDecisions() {
        return decisions;
    }

    public void addDecision(ApprovalDecision decision) {
        decisions.add(decision);
        decision.setStep(this);
    }
}
