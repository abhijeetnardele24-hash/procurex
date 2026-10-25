package com.procurex.audit.repository;

import com.procurex.audit.domain.AuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID>, JpaSpecificationExecutor<AuditEvent> {
    java.util.List<AuditEvent> findByEventTypeOrderByServerTimestampDesc(String eventType);
    java.util.List<AuditEvent> findByOrganizationIdOrderByServerTimestampDesc(UUID organizationId);
}
