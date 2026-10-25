package com.procurex.audit;

import com.procurex.audit.domain.AuditEvent;
import com.procurex.audit.repository.AuditEventRepository;
import com.procurex.audit.service.AuditService;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.OrganizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class AuditTrailIntegrationTest {

    @Autowired
    private AuditService auditService;

    @Autowired
    private AuditEventRepository auditEventRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    private UUID testOrgId;

    @BeforeEach
    void setUp() {
        Organization org = new Organization("TEST_ORG_" + UUID.randomUUID().toString().substring(0, 8), "Test Organization", "INR");
        org = organizationRepository.save(org);
        testOrgId = org.getId();
    }

    @Test
    @Transactional
    @DisplayName("FR-AUD-001 & FR-AUD-002: Audit event records all fields and persists to PostgreSQL")
    void testRecordAuditEvent() {
        UUID actorId = UUID.randomUUID();

        AuditEvent event = auditService.recordEvent(
                testOrgId,
                "USER_LOGIN",
                actorId,
                "auditor@procurex.io",
                "AUDITOR",
                "USER",
                actorId.toString(),
                "LOGIN",
                "SUCCESS",
                "Auditor logged in successfully",
                "{\"ip\":\"127.0.0.1\"}"
        );

        assertThat(event.getId()).isNotNull();
        assertThat(event.getServerTimestamp()).isNotNull();
        assertThat(event.getOutcome()).isEqualTo("SUCCESS");

        Page<AuditEvent> results = auditService.searchEvents(
                testOrgId, "USER_LOGIN", "USER", actorId.toString(), null, null, PageRequest.of(0, 10));

        assertThat(results.getContent()).hasSize(1);
        assertThat(results.getContent().get(0).getSummary()).isEqualTo("Auditor logged in successfully");
    }

    @Test
    @Transactional
    @DisplayName("FR-AUD-003: Sensitive tokens and passwords are redacted from audit payloads")
    void testSensitivePayloadRedaction() {
        String sensitivePayload = "{\"username\":\"admin\",\"password\":\"SecretPassword123!\",\"token\":\"abc-xyz-token\"}";

        AuditEvent event = auditService.recordEvent(
                testOrgId,
                "SECURITY_CHANGE",
                UUID.randomUUID(),
                "admin@procurex.io",
                "ADMINISTRATOR",
                "USER",
                "user-123",
                "UPDATE",
                "SUCCESS",
                "User password updated",
                sensitivePayload
        );

        assertThat(event.getChangePayload()).doesNotContain("SecretPassword123!");
        assertThat(event.getChangePayload()).doesNotContain("abc-xyz-token");
        assertThat(event.getChangePayload()).contains("\"password\":\"[REDACTED]\"");
        assertThat(event.getChangePayload()).contains("\"token\":\"[REDACTED]\"");
    }

    @Test
    @DisplayName("FR-AUD-005: Audit events are immutable; update and delete throw UnsupportedOperationException")
    void testAuditEventsImmutable() {
        AuditEvent event = new AuditEvent();

        assertThatThrownBy(event::preventUpdate)
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining("immutable");

        assertThatThrownBy(event::preventDelete)
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining("immutable");
    }
}
