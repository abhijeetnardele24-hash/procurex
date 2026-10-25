package com.procurex.audit.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "audit_events")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id")
    private UUID organizationId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(name = "actor_id")
    private UUID actorId;

    @Column(name = "actor_email", length = 255)
    private String actorEmail;

    @Column(name = "acting_role", length = 50)
    private String actingRole;

    @Column(name = "on_behalf_of_user_id")
    private UUID onBehalfOfUserId;

    @Column(name = "target_type", nullable = false, length = 100)
    private String targetType;

    @Column(name = "target_id", nullable = false, length = 100)
    private String targetId;

    @Column(nullable = false, length = 50)
    private String action;

    @Column(nullable = false, length = 20)
    private String outcome; // 'SUCCESS', 'FAILURE', 'DENIED'

    @Column(name = "correlation_id", length = 100)
    private String correlationId;

    @Column(name = "ip_address", length = 50)
    private String ipAddress;

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    @Column(columnDefinition = "TEXT")
    private String summary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "change_payload", columnDefinition = "jsonb")
    private String changePayload;

    @Column(name = "server_timestamp", nullable = false, updatable = false)
    private Instant serverTimestamp = Instant.now();

    public AuditEvent() {}

    public AuditEvent(UUID organizationId, String eventType, UUID actorId, String actorEmail,
                      String actingRole, String targetType, String targetId, String action,
                      String outcome, String summary, String correlationId) {
        this.organizationId = organizationId;
        this.eventType = eventType;
        this.actorId = actorId;
        this.actorEmail = actorEmail;
        this.actingRole = actingRole;
        this.targetType = targetType;
        this.targetId = targetId;
        this.action = action;
        this.outcome = outcome;
        this.summary = summary;
        this.correlationId = correlationId;
        this.serverTimestamp = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }

    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }

    public UUID getActorId() { return actorId; }
    public void setActorId(UUID actorId) { this.actorId = actorId; }

    public String getActorEmail() { return actorEmail; }
    public void setActorEmail(String actorEmail) { this.actorEmail = actorEmail; }

    public String getActingRole() { return actingRole; }
    public void setActingRole(String actingRole) { this.actingRole = actingRole; }

    public UUID getOnBehalfOfUserId() { return onBehalfOfUserId; }
    public void setOnBehalfOfUserId(UUID onBehalfOfUserId) { this.onBehalfOfUserId = onBehalfOfUserId; }

    public String getTargetType() { return targetType; }
    public void setTargetType(String targetType) { this.targetType = targetType; }

    public String getTargetId() { return targetId; }
    public void setTargetId(String targetId) { this.targetId = targetId; }

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public String getOutcome() { return outcome; }
    public void setOutcome(String outcome) { this.outcome = outcome; }

    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }

    public String getIpAddress() { return ipAddress; }
    public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }

    public String getUserAgent() { return userAgent; }
    public void setUserAgent(String userAgent) { this.userAgent = userAgent; }

    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }

    public String getChangePayload() { return changePayload; }
    public void setChangePayload(String changePayload) { this.changePayload = changePayload; }

    public Instant getServerTimestamp() { return serverTimestamp; }

    @PreUpdate
    public void preventUpdate() {
        throw new UnsupportedOperationException("Audit events are immutable and cannot be updated.");
    }

    @PreRemove
    public void preventDelete() {
        throw new UnsupportedOperationException("Audit events are immutable and cannot be deleted.");
    }
}
