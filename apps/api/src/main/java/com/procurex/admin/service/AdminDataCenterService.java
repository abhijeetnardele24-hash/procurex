package com.procurex.admin.service;

import com.procurex.admin.dto.AdminDataDtos.*;
import com.procurex.audit.domain.AuditEvent;
import com.procurex.common.context.TenantContext;
import com.procurex.common.error.ApiException;
import com.procurex.document.domain.Document;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.notification.domain.NotificationOutbox;
import com.procurex.order.domain.PurchaseOrder;
import com.procurex.requisition.domain.Requisition;
import com.procurex.sourcing.domain.Rfq;
import com.procurex.vendor.domain.Vendor;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AdminDataCenterService {

    public enum EntityType {
        USERS("Users"),
        VENDORS("Vendors"),
        REQUISITIONS("Requisitions"),
        RFQS("RFQs"),
        PURCHASE_ORDERS("Purchase Orders"),
        DOCUMENTS("Documents"),
        NOTIFICATION_OUTBOX("Email Outbox"),
        AUDIT_EVENTS("Audit Events");

        private final String label;

        EntityType(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public static EntityType fromParam(String raw) {
            if (raw == null || raw.isBlank()) {
                return USERS;
            }
            try {
                return EntityType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATA_ENTITY",
                        "Unsupported data center entity: " + raw);
            }
        }
    }

    private final EntityManager entityManager;

    public AdminDataCenterService(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    private UUID requireOrgId() {
        UUID orgId = TenantContext.getCurrentTenant();
        if (orgId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ORG_CONTEXT_REQUIRED", "Organization context is required.");
        }
        return orgId;
    }

    @Transactional(readOnly = true)
    public DataCenterSummaryResponse getSummary() {
        UUID orgId = requireOrgId();
        List<EntitySummary> summaries = List.of(
                new EntitySummary("USERS", EntityType.USERS.label(), countByOrg("User", "organizationId", orgId)),
                new EntitySummary("VENDORS", EntityType.VENDORS.label(), countByOrg("Vendor", "organizationId", orgId)),
                new EntitySummary("REQUISITIONS", EntityType.REQUISITIONS.label(), countByOrg("Requisition", "orgId", orgId)),
                new EntitySummary("RFQS", EntityType.RFQS.label(), countByOrg("Rfq", "orgId", orgId)),
                new EntitySummary("PURCHASE_ORDERS", EntityType.PURCHASE_ORDERS.label(), countByOrg("PurchaseOrder", "orgId", orgId)),
                new EntitySummary("DOCUMENTS", EntityType.DOCUMENTS.label(), countByOrg("Document", "organizationId", orgId)),
                new EntitySummary("NOTIFICATION_OUTBOX", EntityType.NOTIFICATION_OUTBOX.label(), countByOrg("NotificationOutbox", "orgId", orgId)),
                new EntitySummary("AUDIT_EVENTS", EntityType.AUDIT_EVENTS.label(), countByOrg("AuditEvent", "organizationId", orgId))
        );
        return new DataCenterSummaryResponse(summaries);
    }

    @Transactional(readOnly = true)
    public AdminDataPageResponse getRecords(String entityParam, String query, int page, int size) {
        UUID orgId = requireOrgId();
        EntityType entity = EntityType.fromParam(entityParam);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        String pattern = (query != null && !query.isBlank())
                ? "%" + query.trim().toLowerCase(Locale.ROOT) + "%"
                : null;

        return switch (entity) {
            case USERS -> queryUsers(orgId, pattern, safePage, safeSize);
            case VENDORS -> queryVendors(orgId, pattern, safePage, safeSize);
            case REQUISITIONS -> queryRequisitions(orgId, pattern, safePage, safeSize);
            case RFQS -> queryRfqs(orgId, pattern, safePage, safeSize);
            case PURCHASE_ORDERS -> queryPurchaseOrders(orgId, pattern, safePage, safeSize);
            case DOCUMENTS -> queryDocuments(orgId, pattern, safePage, safeSize);
            case NOTIFICATION_OUTBOX -> queryNotificationOutbox(orgId, pattern, safePage, safeSize);
            case AUDIT_EVENTS -> queryAuditEvents(orgId, pattern, safePage, safeSize);
        };
    }

    private long countByOrg(String entityName, String orgField, UUID orgId) {
        return entityManager.createQuery(
                        "SELECT COUNT(e) FROM " + entityName + " e WHERE e." + orgField + " = :orgId", Long.class)
                .setParameter("orgId", orgId)
                .getSingleResult();
    }

    private AdminDataPageResponse queryUsers(UUID orgId, String pattern, int page, int size) {
        String filter = pattern == null ? "" :
                " AND (LOWER(u.email) LIKE :q OR LOWER(u.firstName) LIKE :q OR LOWER(u.lastName) LIKE :q)";
        long total = countFiltered("SELECT COUNT(u) FROM User u WHERE u.organizationId = :orgId" + filter, orgId, pattern);
        TypedQuery<User> q = entityManager.createQuery(
                "SELECT u FROM User u WHERE u.organizationId = :orgId" + filter + " ORDER BY u.createdAt DESC", User.class);
        bind(q, orgId, pattern, page, size);
        List<AdminDataRecord> rows = q.getResultList().stream()
                .map(u -> new AdminDataRecord(
                        u.getId().toString(),
                        u.getEmail(),
                        u.getFirstName() + " " + u.getLastName(),
                        u.getRoles().stream().map(Role::name).sorted().collect(Collectors.joining(", ")),
                        u.getStatus(),
                        u.getCreatedAt(),
                        Map.of("mfaEnabled", Boolean.toString(u.isMfaEnabled()))
                ))
                .toList();
        return pageResult("USERS", page, size, total, rows);
    }

    private AdminDataPageResponse queryVendors(UUID orgId, String pattern, int page, int size) {
        String filter = pattern == null ? "" :
                " AND (LOWER(v.name) LIKE :q OR LOWER(v.vendorCode) LIKE :q OR LOWER(COALESCE(v.primaryContactEmail, '')) LIKE :q)";
        long total = countFiltered("SELECT COUNT(v) FROM Vendor v WHERE v.organizationId = :orgId" + filter, orgId, pattern);
        TypedQuery<Vendor> q = entityManager.createQuery(
                "SELECT v FROM Vendor v WHERE v.organizationId = :orgId" + filter + " ORDER BY v.createdAt DESC", Vendor.class);
        bind(q, orgId, pattern, page, size);
        List<AdminDataRecord> rows = q.getResultList().stream()
                .map(v -> new AdminDataRecord(
                        v.getId().toString(),
                        v.getVendorCode(),
                        v.getName(),
                        v.getPrimaryContactEmail() != null ? v.getPrimaryContactEmail() : v.getCountry(),
                        v.getStatus(),
                        v.getCreatedAt(),
                        Map.of("businessType", v.getBusinessType() != null ? v.getBusinessType() : "CORPORATION")
                ))
                .toList();
        return pageResult("VENDORS", page, size, total, rows);
    }

    private AdminDataPageResponse queryRequisitions(UUID orgId, String pattern, int page, int size) {
        String filter = pattern == null ? "" :
                " AND (LOWER(r.requisitionNumber) LIKE :q OR LOWER(r.title) LIKE :q OR LOWER(r.status) LIKE :q)";
        long total = countFiltered("SELECT COUNT(r) FROM Requisition r WHERE r.orgId = :orgId" + filter, orgId, pattern);
        TypedQuery<Requisition> q = entityManager.createQuery(
                "SELECT r FROM Requisition r WHERE r.orgId = :orgId" + filter + " ORDER BY r.createdAt DESC", Requisition.class);
        bind(q, orgId, pattern, page, size);
        List<AdminDataRecord> rows = q.getResultList().stream()
                .map(r -> new AdminDataRecord(
                        r.getId().toString(),
                        r.getRequisitionNumber(),
                        r.getTitle(),
                        r.getCurrency() + " " + (r.getTotalAmount() != null ? r.getTotalAmount().toPlainString() : "0"),
                        r.getStatus(),
                        r.getCreatedAt(),
                        Map.of("currency", r.getCurrency())
                ))
                .toList();
        return pageResult("REQUISITIONS", page, size, total, rows);
    }

    private AdminDataPageResponse queryRfqs(UUID orgId, String pattern, int page, int size) {
        String filter = pattern == null ? "" :
                " AND (LOWER(f.rfqNumber) LIKE :q OR LOWER(f.title) LIKE :q)";
        long total = countFiltered("SELECT COUNT(f) FROM Rfq f WHERE f.orgId = :orgId" + filter, orgId, pattern);
        TypedQuery<Rfq> q = entityManager.createQuery(
                "SELECT f FROM Rfq f WHERE f.orgId = :orgId" + filter + " ORDER BY f.createdAt DESC", Rfq.class);
        bind(q, orgId, pattern, page, size);
        List<AdminDataRecord> rows = q.getResultList().stream()
                .map(f -> new AdminDataRecord(
                        f.getId().toString(),
                        f.getRfqNumber(),
                        f.getTitle(),
                        f.getCurrency(),
                        f.getStatus().name(),
                        f.getCreatedAt(),
                        Map.of("currency", f.getCurrency())
                ))
                .toList();
        return pageResult("RFQS", page, size, total, rows);
    }

    private AdminDataPageResponse queryPurchaseOrders(UUID orgId, String pattern, int page, int size) {
        String filter = pattern == null ? "" :
                " AND (LOWER(p.poNumber) LIKE :q OR LOWER(p.currency) LIKE :q)";
        long total = countFiltered("SELECT COUNT(p) FROM PurchaseOrder p WHERE p.orgId = :orgId" + filter, orgId, pattern);
        TypedQuery<PurchaseOrder> q = entityManager.createQuery(
                "SELECT p FROM PurchaseOrder p WHERE p.orgId = :orgId" + filter + " ORDER BY p.createdAt DESC", PurchaseOrder.class);
        bind(q, orgId, pattern, page, size);
        List<AdminDataRecord> rows = q.getResultList().stream()
                .map(p -> new AdminDataRecord(
                        p.getId().toString(),
                        p.getPoNumber(),
                        p.getVendor() != null ? p.getVendor().getName() : "Purchase Order " + p.getPoNumber(),
                        p.getCurrency() + " " + (p.getTotalAmount() != null ? p.getTotalAmount().toPlainString() : "0"),
                        p.getStatus().name(),
                        p.getCreatedAt(),
                        Map.of("currency", p.getCurrency())
                ))
                .toList();
        return pageResult("PURCHASE_ORDERS", page, size, total, rows);
    }

    private AdminDataPageResponse queryDocuments(UUID orgId, String pattern, int page, int size) {
        String filter = pattern == null ? "" :
                " AND (LOWER(d.originalFileName) LIKE :q OR LOWER(d.entityType) LIKE :q OR LOWER(d.status) LIKE :q)";
        long total = countFiltered("SELECT COUNT(d) FROM Document d WHERE d.organizationId = :orgId" + filter, orgId, pattern);
        TypedQuery<Document> q = entityManager.createQuery(
                "SELECT d FROM Document d WHERE d.organizationId = :orgId" + filter + " ORDER BY d.createdAt DESC", Document.class);
        bind(q, orgId, pattern, page, size);
        List<AdminDataRecord> rows = q.getResultList().stream()
                .map(d -> new AdminDataRecord(
                        d.getId().toString(),
                        d.getEntityType(),
                        d.getOriginalFileName(),
                        d.getContentType() + " (" + d.getFileSizeBytes() + " bytes)",
                        d.getStatus(),
                        d.getCreatedAt(),
                        Map.of("version", Integer.toString(d.getCurrentVersion()))
                ))
                .toList();
        return pageResult("DOCUMENTS", page, size, total, rows);
    }

    private AdminDataPageResponse queryNotificationOutbox(UUID orgId, String pattern, int page, int size) {
        String filter = pattern == null ? "" :
                " AND (LOWER(o.recipientEmail) LIKE :q OR LOWER(o.eventType) LIKE :q OR LOWER(o.subject) LIKE :q OR LOWER(o.status) LIKE :q)";
        long total = countFiltered("SELECT COUNT(o) FROM NotificationOutbox o WHERE o.orgId = :orgId" + filter, orgId, pattern);
        TypedQuery<NotificationOutbox> q = entityManager.createQuery(
                "SELECT o FROM NotificationOutbox o WHERE o.orgId = :orgId" + filter + " ORDER BY o.createdAt DESC", NotificationOutbox.class);
        bind(q, orgId, pattern, page, size);
        List<AdminDataRecord> rows = q.getResultList().stream()
                .map(o -> new AdminDataRecord(
                        o.getId().toString(),
                        o.getEventType(),
                        o.getSubject(),
                        o.getRecipientEmail() + " (attempts: " + o.getAttempts() + "/" + o.getMaxAttempts() + ")",
                        o.getStatus(),
                        o.getCreatedAt(),
                        Map.of(
                                "channel", o.getChannel(),
                                "lastError", o.getLastError() != null ? o.getLastError() : ""
                        )
                ))
                .toList();
        return pageResult("NOTIFICATION_OUTBOX", page, size, total, rows);
    }

    private AdminDataPageResponse queryAuditEvents(UUID orgId, String pattern, int page, int size) {
        String filter = pattern == null ? "" :
                " AND (LOWER(a.eventType) LIKE :q OR LOWER(COALESCE(a.actorEmail, '')) LIKE :q OR LOWER(COALESCE(a.targetType, '')) LIKE :q)";
        long total = countFiltered("SELECT COUNT(a) FROM AuditEvent a WHERE a.organizationId = :orgId" + filter, orgId, pattern);
        TypedQuery<AuditEvent> q = entityManager.createQuery(
                "SELECT a FROM AuditEvent a WHERE a.organizationId = :orgId" + filter + " ORDER BY a.serverTimestamp DESC", AuditEvent.class);
        bind(q, orgId, pattern, page, size);
        List<AdminDataRecord> rows = q.getResultList().stream()
                .map(a -> new AdminDataRecord(
                        a.getId().toString(),
                        a.getEventType(),
                        (a.getTargetType() != null ? a.getTargetType() : "SYSTEM") + ":" + (a.getTargetId() != null ? a.getTargetId() : ""),
                        a.getActorEmail() != null ? a.getActorEmail() : "SYSTEM",
                        a.getOutcome(),
                        a.getServerTimestamp(),
                        Map.of("action", a.getAction() != null ? a.getAction() : "")
                ))
                .toList();
        return pageResult("AUDIT_EVENTS", page, size, total, rows);
    }

    private long countFiltered(String jpql, UUID orgId, String pattern) {
        TypedQuery<Long> q = entityManager.createQuery(jpql, Long.class)
                .setParameter("orgId", orgId);
        if (pattern != null) {
            q.setParameter("q", pattern);
        }
        return q.getSingleResult();
    }

    private void bind(TypedQuery<?> q, UUID orgId, String pattern, int page, int size) {
        q.setParameter("orgId", orgId);
        if (pattern != null) {
            q.setParameter("q", pattern);
        }
        q.setFirstResult(page * size);
        q.setMaxResults(size);
    }

    private AdminDataPageResponse pageResult(String entity, int page, int size, long total, List<AdminDataRecord> rows) {
        int totalPages = (int) Math.ceil(total / (double) size);
        return new AdminDataPageResponse(entity, page, size, total, totalPages, rows);
    }
}
