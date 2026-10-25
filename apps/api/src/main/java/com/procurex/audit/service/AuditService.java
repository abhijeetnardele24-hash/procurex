package com.procurex.audit.service;

import com.procurex.audit.domain.AuditEvent;
import com.procurex.audit.repository.AuditEventRepository;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditEventRepository auditEventRepository;

    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper = new com.fasterxml.jackson.databind.ObjectMapper();

    public AuditService(AuditEventRepository auditEventRepository) {
        this.auditEventRepository = auditEventRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditEvent logEvent(UUID organizationId, String actorEmail, String eventType,
                              String targetType, String targetId, String outcome, Object payload) {
        String payloadJson = null;
        if (payload != null) {
            try {
                payloadJson = objectMapper.writeValueAsString(payload);
            } catch (Exception e) {
                payloadJson = payload.toString();
            }
        }
        return recordEvent(organizationId, eventType, null, actorEmail, null, targetType, targetId, eventType, outcome, eventType, payloadJson);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditEvent recordEvent(UUID organizationId, String eventType, UUID actorId, String actorEmail,
                                 String actingRole, String targetType, String targetId, String action,
                                 String outcome, String summary, String changePayload) {
        String correlationId = MDC.get("correlationId");
        if (correlationId == null) {
            correlationId = UUID.randomUUID().toString();
        }

        // Sanitize sensitive keywords (FR-AUD-003)
        String sanitizedPayload = sanitizePayload(changePayload);

        AuditEvent event = new AuditEvent(organizationId, eventType, actorId, actorEmail,
                actingRole, targetType, targetId, action, outcome, summary, correlationId);
        event.setChangePayload(sanitizedPayload);

        log.info("Audit [{}] target={}:{} actor={} outcome={}", eventType, targetType, targetId, actorEmail, outcome);
        return auditEventRepository.save(event);
    }

    @Transactional(readOnly = true)
    public Page<AuditEvent> searchEvents(UUID organizationId, String eventType, String targetType,
                                        String targetId, Instant fromTime, Instant toTime, Pageable pageable) {
        Specification<AuditEvent> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (organizationId != null) {
                predicates.add(cb.equal(root.get("organizationId"), organizationId));
            }
            if (eventType != null && !eventType.isBlank()) {
                predicates.add(cb.equal(root.get("eventType"), eventType));
            }
            if (targetType != null && !targetType.isBlank()) {
                predicates.add(cb.equal(root.get("targetType"), targetType));
            }
            if (targetId != null && !targetId.isBlank()) {
                predicates.add(cb.equal(root.get("targetId"), targetId));
            }
            if (fromTime != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("serverTimestamp"), fromTime));
            }
            if (toTime != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("serverTimestamp"), toTime));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return auditEventRepository.findAll(spec, pageable);
    }

    private String sanitizePayload(String payload) {
        if (payload == null || payload.isBlank()) {
            return null;
        }
        // Redact passwords, tokens, secrets, bank account numbers (FR-AUD-003)
        return payload.replaceAll("(?i)\"(password|token|secret|secretKey|accountNumber|bankDetails)\"\\s*:\\s*\"[^\"]+\"", "\"$1\":\"[REDACTED]\"");
    }
}
