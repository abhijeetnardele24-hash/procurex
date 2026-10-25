package com.procurex.approval.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "approval_decisions")
public class ApprovalDecision {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "step_id", nullable = false)
    @JsonIgnore
    private ApprovalStep step;

    @Column(name = "actor_id", nullable = false)
    private UUID actorId;

    @Column(name = "acting_role", nullable = false, length = 50)
    private String actingRole;

    @Column(name = "on_behalf_of_id")
    private UUID onBehalfOfId;

    @Column(nullable = false, length = 20)
    private String decision; // APPROVE, REJECT, RETURN

    @Column(columnDefinition = "TEXT")
    private String comment;

    @Column(name = "requisition_version", nullable = false)
    private int requisitionVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "data_snapshot", columnDefinition = "jsonb", nullable = false)
    private String dataSnapshot;

    @Column(name = "decided_at", nullable = false, updatable = false)
    private Instant decidedAt = Instant.now();

    public ApprovalDecision() {
    }

    public ApprovalDecision(UUID actorId, String actingRole, UUID onBehalfOfId,
                            String decision, String comment, int requisitionVersion, String dataSnapshot) {
        this.actorId = actorId;
        this.actingRole = actingRole;
        this.onBehalfOfId = onBehalfOfId;
        this.decision = decision;
        this.comment = comment;
        this.requisitionVersion = requisitionVersion;
        this.dataSnapshot = dataSnapshot;
        this.decidedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public ApprovalStep getStep() {
        return step;
    }

    public void setStep(ApprovalStep step) {
        this.step = step;
    }

    public UUID getActorId() {
        return actorId;
    }

    public void setActorId(UUID actorId) {
        this.actorId = actorId;
    }

    public String getActingRole() {
        return actingRole;
    }

    public void setActingRole(String actingRole) {
        this.actingRole = actingRole;
    }

    public UUID getOnBehalfOfId() {
        return onBehalfOfId;
    }

    public void setOnBehalfOfId(UUID onBehalfOfId) {
        this.onBehalfOfId = onBehalfOfId;
    }

    public String getDecision() {
        return decision;
    }

    public void setDecision(String decision) {
        this.decision = decision;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public int getRequisitionVersion() {
        return requisitionVersion;
    }

    public void setRequisitionVersion(int requisitionVersion) {
        this.requisitionVersion = requisitionVersion;
    }

    public String getDataSnapshot() {
        return dataSnapshot;
    }

    public void setDataSnapshot(String dataSnapshot) {
        this.dataSnapshot = dataSnapshot;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
