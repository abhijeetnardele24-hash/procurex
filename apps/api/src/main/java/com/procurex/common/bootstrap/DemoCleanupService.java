package com.procurex.common.bootstrap;

import com.procurex.approval.domain.ApprovalRule;
import com.procurex.approval.repository.ApprovalRuleRepository;
import com.procurex.catalog.domain.UnitOfMeasure;
import com.procurex.catalog.repository.UnitOfMeasureRepository;
import com.procurex.organization.domain.NumberingSequence;
import com.procurex.organization.repository.NumberingSequenceRepository;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.domain.VendorDocument;
import com.procurex.vendor.repository.VendorDocumentRepository;
import com.procurex.vendor.repository.VendorRepository;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Idempotent, transaction-safe development/demo database cleaner and baseline normalizer.
 * Never runs in production.
 */
@Service
@Profile({"dev", "demo"})
public class DemoCleanupService {

    private static final Logger log = LoggerFactory.getLogger(DemoCleanupService.class);

    private final Environment environment;
    private final EntityManager entityManager;
    private final NumberingSequenceRepository numberingSequenceRepository;
    private final UnitOfMeasureRepository uomRepository;
    private final ApprovalRuleRepository approvalRuleRepository;
    private final VendorRepository vendorRepository;
    private final VendorDocumentRepository vendorDocumentRepository;

    public DemoCleanupService(
            Environment environment,
            EntityManager entityManager,
            NumberingSequenceRepository numberingSequenceRepository,
            UnitOfMeasureRepository uomRepository,
            ApprovalRuleRepository approvalRuleRepository,
            VendorRepository vendorRepository,
            VendorDocumentRepository vendorDocumentRepository
    ) {
        this.environment = environment;
        this.entityManager = entityManager;
        this.numberingSequenceRepository = numberingSequenceRepository;
        this.uomRepository = uomRepository;
        this.approvalRuleRepository = approvalRuleRepository;
        this.vendorRepository = vendorRepository;
        this.vendorDocumentRepository = vendorDocumentRepository;
    }

    @Transactional
    public CleanupSummary cleanupE2eArtifacts() {
        if (environment != null && environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException("DemoCleanupService is strictly forbidden from executing in prod profile.");
        }

        // 1. Identify polluted requisitions and RFQs
        @SuppressWarnings("unchecked")
        List<UUID> pollutedReqIds = entityManager.createNativeQuery(
                "SELECT id FROM requisitions WHERE LOWER(title) LIKE 'e2e%' " +
                "OR LOWER(title) LIKE 'selfapprove audit%' " +
                "OR LOWER(title) LIKE 'playwright%'"
        ).getResultList();

        @SuppressWarnings("unchecked")
        List<UUID> pollutedRfqIds = entityManager.createNativeQuery(
                "SELECT id FROM rfqs WHERE LOWER(title) LIKE 'e2e%' " +
                "OR LOWER(title) LIKE 'playwright%' " +
                "OR LOWER(title) LIKE 'rfq for e2e%'"
        ).getResultList();

        if (!pollutedReqIds.isEmpty()) {
            @SuppressWarnings("unchecked")
            List<UUID> linkedRfqIds = entityManager.createNativeQuery(
                    "SELECT id FROM rfqs WHERE requisition_id IN (:reqIds)"
            ).setParameter("reqIds", pollutedReqIds).getResultList();
            for (UUID rfqId : linkedRfqIds) {
                if (!pollutedRfqIds.contains(rfqId)) {
                    pollutedRfqIds.add(rfqId);
                }
            }
        }

        int deletedPos = 0;
        int deletedRfqs = 0;
        int deletedReqs = 0;

        if (!pollutedRfqIds.isEmpty()) {
            @SuppressWarnings("unchecked")
            List<UUID> pollutedPoIds = entityManager.createNativeQuery(
                    "SELECT id FROM purchase_orders WHERE rfq_id IN (:rfqIds)"
            ).setParameter("rfqIds", pollutedRfqIds).getResultList();

            if (!pollutedPoIds.isEmpty()) {
                entityManager.createNativeQuery(
                        "DELETE FROM receipt_discrepancies WHERE receipt_id IN (SELECT id FROM receipts WHERE po_id IN (:poIds))"
                ).setParameter("poIds", pollutedPoIds).executeUpdate();
                entityManager.createNativeQuery(
                        "DELETE FROM receipt_lines WHERE receipt_id IN (SELECT id FROM receipts WHERE po_id IN (:poIds))"
                ).setParameter("poIds", pollutedPoIds).executeUpdate();
                entityManager.createNativeQuery(
                        "DELETE FROM receipts WHERE po_id IN (:poIds)"
                ).setParameter("poIds", pollutedPoIds).executeUpdate();
                entityManager.createNativeQuery(
                        "DELETE FROM purchase_order_revisions WHERE po_id IN (:poIds)"
                ).setParameter("poIds", pollutedPoIds).executeUpdate();
                entityManager.createNativeQuery(
                        "DELETE FROM purchase_order_lines WHERE po_id IN (:poIds)"
                ).setParameter("poIds", pollutedPoIds).executeUpdate();
                deletedPos = entityManager.createNativeQuery(
                        "DELETE FROM purchase_orders WHERE id IN (:poIds)"
                ).setParameter("poIds", pollutedPoIds).executeUpdate();
            }

            entityManager.createNativeQuery("DELETE FROM sourcing_awards WHERE rfq_id IN (:rfqIds)")
                    .setParameter("rfqIds", pollutedRfqIds).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM quotation_evaluations WHERE rfq_id IN (:rfqIds)")
                    .setParameter("rfqIds", pollutedRfqIds).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM quotation_versions WHERE quotation_id IN (SELECT id FROM quotations WHERE rfq_id IN (:rfqIds))"
            ).setParameter("rfqIds", pollutedRfqIds).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM quotation_attachments WHERE quotation_id IN (SELECT id FROM quotations WHERE rfq_id IN (:rfqIds))"
            ).setParameter("rfqIds", pollutedRfqIds).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM quotation_lines WHERE quotation_id IN (SELECT id FROM quotations WHERE rfq_id IN (:rfqIds))"
            ).setParameter("rfqIds", pollutedRfqIds).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM quotations WHERE rfq_id IN (:rfqIds)")
                    .setParameter("rfqIds", pollutedRfqIds).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM rfq_deadline_extensions WHERE rfq_id IN (:rfqIds)")
                    .setParameter("rfqIds", pollutedRfqIds).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM rfq_clarifications WHERE rfq_id IN (:rfqIds)")
                    .setParameter("rfqIds", pollutedRfqIds).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM rfq_vendor_invitations WHERE rfq_id IN (:rfqIds)")
                    .setParameter("rfqIds", pollutedRfqIds).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM rfq_lines WHERE rfq_id IN (:rfqIds)")
                    .setParameter("rfqIds", pollutedRfqIds).executeUpdate();
            deletedRfqs = entityManager.createNativeQuery("DELETE FROM rfqs WHERE id IN (:rfqIds)")
                    .setParameter("rfqIds", pollutedRfqIds).executeUpdate();
        }

        if (!pollutedReqIds.isEmpty()) {
            entityManager.createNativeQuery(
                    "DELETE FROM approval_decisions WHERE step_id IN (SELECT id FROM approval_steps WHERE instance_id IN (SELECT id FROM approval_instances WHERE requisition_id IN (:reqIds)))"
            ).setParameter("reqIds", pollutedReqIds).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM approval_steps WHERE instance_id IN (SELECT id FROM approval_instances WHERE requisition_id IN (:reqIds))"
            ).setParameter("reqIds", pollutedReqIds).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM approval_instances WHERE requisition_id IN (:reqIds)")
                    .setParameter("reqIds", pollutedReqIds).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM requisition_versions WHERE requisition_id IN (:reqIds)")
                    .setParameter("reqIds", pollutedReqIds).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM requisition_attachments WHERE requisition_id IN (:reqIds)")
                    .setParameter("reqIds", pollutedReqIds).executeUpdate();
            entityManager.createNativeQuery("DELETE FROM requisition_lines WHERE requisition_id IN (:reqIds)")
                    .setParameter("reqIds", pollutedReqIds).executeUpdate();
            deletedReqs = entityManager.createNativeQuery("DELETE FROM requisitions WHERE id IN (:reqIds)")
                    .setParameter("reqIds", pollutedReqIds).executeUpdate();
        }

        // 2. Clean E2E catalog categories and UOMs (only unreferenced or E2E-prefixed)
        int deletedCats = entityManager.createNativeQuery(
                "DELETE FROM categories WHERE (LOWER(code) LIKE 'e2e%' OR LOWER(name) LIKE 'e2e%' " +
                "OR LOWER(code) LIKE 'playwright%' OR LOWER(name) LIKE 'playwright%') " +
                "AND id NOT IN (SELECT DISTINCT category_id FROM requisition_lines WHERE category_id IS NOT NULL)"
        ).executeUpdate();

        int deletedUoms = entityManager.createNativeQuery(
                "DELETE FROM units_of_measure WHERE (LOWER(code) LIKE 'e2e%' OR LOWER(name) LIKE 'e2e%' " +
                "OR LOWER(code) LIKE 'playwright%' OR LOWER(name) LIKE 'playwright%') " +
                "AND id NOT IN (SELECT DISTINCT uom_id FROM requisition_lines WHERE uom_id IS NOT NULL)"
        ).executeUpdate();

        // 3. Clean E2E/test invitation artifacts
        entityManager.createNativeQuery(
                "DELETE FROM user_invitation_roles WHERE invitation_id IN (SELECT id FROM user_invitations WHERE email LIKE 'invited.user.%')"
        ).executeUpdate();
        entityManager.createNativeQuery("DELETE FROM user_invitations WHERE email LIKE 'invited.user.%'").executeUpdate();
        entityManager.createNativeQuery("DELETE FROM vendor_invitations WHERE email LIKE 'invited.vendor.%'").executeUpdate();
        entityManager.createNativeQuery(
                "DELETE FROM notifications WHERE LOWER(title) LIKE '%e2e%' OR LOWER(message) LIKE '%e2e%' " +
                "OR LOWER(title) LIKE '%playwright%' OR LOWER(message) LIKE '%playwright%'"
        ).executeUpdate();
        entityManager.createNativeQuery(
                "DELETE FROM notification_outbox WHERE recipient_email LIKE 'invited.user.%' OR recipient_email LIKE 'invited.vendor.%'"
        ).executeUpdate();

        if (deletedPos > 0 || deletedRfqs > 0 || deletedReqs > 0 || deletedCats > 0 || deletedUoms > 0) {
            log.info("Cleaned E2E test artifacts: requisitions={}, rfqs={}, pos={}, categories={}, uoms={}",
                    deletedReqs, deletedRfqs, deletedPos, deletedCats, deletedUoms);
        }

        return new CleanupSummary(deletedReqs, deletedRfqs, deletedPos, deletedCats, deletedUoms);
    }

    @Transactional
    public void normalizeDemoBaseline(UUID orgId, UUID adminUserId) {
        if (environment != null && environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException("DemoCleanupService is strictly forbidden from executing in prod profile.");
        }

        // 1. Normalize Numbering Sequences (REQ-YYYY-NNNNN, RFQ-YYYY-NNNNN, PO-YYYY-NNNNN)
        Map<String, String> expectedPrefixes = Map.of(
                "REQUISITION", "REQ-",
                "RFQ", "RFQ-",
                "PURCHASE_ORDER", "PO-",
                "QUOTATION", "QUO-",
                "RECEIPT", "REC-",
                "VENDOR", "VND-"
        );
        for (Map.Entry<String, String> entry : expectedPrefixes.entrySet()) {
            Optional<NumberingSequence> opt = numberingSequenceRepository.findByOrganizationIdAndSequenceType(orgId, entry.getKey());
            if (opt.isPresent()) {
                NumberingSequence seq = opt.get();
                if (!entry.getValue().equals(seq.getPrefix()) || seq.getPaddingZeros() != 5) {
                    seq.setPrefix(entry.getValue());
                    if (!"VENDOR".equals(entry.getKey())) {
                        seq.setPaddingZeros(5);
                    }
                    numberingSequenceRepository.save(seq);
                }
            } else {
                NumberingSequence seq = new NumberingSequence(orgId, entry.getKey(), entry.getValue());
                seq.setPaddingZeros("VENDOR".equals(entry.getKey()) ? 6 : 5);
                seq.setCurrentNumber("VENDOR".equals(entry.getKey()) ? 101L : 3L);
                seq.setFiscalYear(Year.now().getValue());
                numberingSequenceRepository.save(seq);
            }
        }

        // 2. Normalize Units of Measure (discrete vs continuous)
        upsertUom(orgId, "EA", "Each / Unit", "Discrete countable unit", false);
        upsertUom(orgId, "BOX", "Standard Box", "Discrete box quantity", false);
        upsertUom(orgId, "PCS", "Pieces", "Discrete individual pieces", false);
        upsertUom(orgId, "KG", "Kilogram", "Continuous weight in kilograms", true);
        upsertUom(orgId, "M", "Meter", "Continuous length in meters", true);
        upsertUom(orgId, "L", "Liter", "Continuous volume in liters", true);
        upsertUom(orgId, "HOUR", "Hour", "Continuous service duration in hours", true);

        // 3. Normalize Cumulative Approval Rules
        List<ApprovalRule> existingRules = approvalRuleRepository.findByOrgIdOrderByStepOrderAsc(orgId);
        if (existingRules.isEmpty()) {
            createCumulativeRules(orgId);
        } else {
            boolean needsCumulativeNormalization = existingRules.stream()
                    .anyMatch(r -> r.getMaxAmount() != null
                            && (r.getStepOrder() == 1 || r.getStepOrder() == 2)
                            && ("APPROVER".equals(r.getApproverRole())));
            if (needsCumulativeNormalization && existingRules.size() <= 3) {
                for (ApprovalRule r : existingRules) {
                    if (r.getStepOrder() == 1) {
                        r.setName("Department Review");
                        r.setDescription("Department-level operational review for all requisitions ($0 upward)");
                        r.setMinAmount(BigDecimal.ZERO);
                        r.setMaxAmount(null);
                        r.setApproverRole("APPROVER");
                        r.setStatus("ACTIVE");
                        approvalRuleRepository.save(r);
                    } else if (r.getStepOrder() == 2) {
                        r.setName("Finance Review");
                        r.setDescription("Finance expenditure review added for amounts >= $1,000");
                        r.setMinAmount(new BigDecimal("1000.00"));
                        r.setMaxAmount(null);
                        r.setApproverRole("APPROVER");
                        r.setStatus("ACTIVE");
                        approvalRuleRepository.save(r);
                    } else if (r.getStepOrder() == 3) {
                        r.setName("Executive Review");
                        r.setDescription("Executive sign-off added for strategic spend >= $10,000");
                        r.setMinAmount(new BigDecimal("10000.00"));
                        r.setMaxAmount(null);
                        r.setApproverRole("APPROVER");
                        r.setStatus("ACTIVE");
                        approvalRuleRepository.save(r);
                    }
                }
            }
        }

        // 4. Seed valid, verified, non-expired compliance documents for approved demo vendor
        vendorRepository.findByOrganizationIdAndVendorCode(orgId, "VND-000101")
                .ifPresent(vendor -> ensureDemoVendorComplianceDocuments(vendor, adminUserId));
    }

    private void upsertUom(UUID orgId, String code, String name, String description, boolean allowFractions) {
        UnitOfMeasure uom = uomRepository.findByOrgIdAndCode(orgId, code).orElseGet(() -> {
            UnitOfMeasure created = new UnitOfMeasure(orgId, code, name, description, allowFractions);
            created.setStatus("ACTIVE");
            return created;
        });
        if (uom.isAllowFractions() != allowFractions || !"ACTIVE".equals(uom.getStatus())) {
            uom.setAllowFractions(allowFractions);
            uom.setStatus("ACTIVE");
        }
        if (uom.getDescription() == null || uom.getDescription().isBlank()) {
            uom.setDescription(description);
        }
        uomRepository.save(uom);
    }

    private void createCumulativeRules(UUID orgId) {
        ApprovalRule deptRule = new ApprovalRule();
        deptRule.setOrgId(orgId);
        deptRule.setName("Department Review");
        deptRule.setDescription("Department-level operational review for all requisitions ($0 upward)");
        deptRule.setMinAmount(BigDecimal.ZERO);
        deptRule.setMaxAmount(null);
        deptRule.setStepOrder(1);
        deptRule.setApproverRole("APPROVER");
        deptRule.setDueDays(2);
        deptRule.setStatus("ACTIVE");
        approvalRuleRepository.save(deptRule);

        ApprovalRule financeRule = new ApprovalRule();
        financeRule.setOrgId(orgId);
        financeRule.setName("Finance Review");
        financeRule.setDescription("Finance expenditure review added for amounts >= $1,000");
        financeRule.setMinAmount(new BigDecimal("1000.00"));
        financeRule.setMaxAmount(null);
        financeRule.setStepOrder(2);
        financeRule.setApproverRole("APPROVER");
        financeRule.setDueDays(3);
        financeRule.setStatus("ACTIVE");
        approvalRuleRepository.save(financeRule);

        ApprovalRule execRule = new ApprovalRule();
        execRule.setOrgId(orgId);
        execRule.setName("Executive Review");
        execRule.setDescription("Executive sign-off added for strategic spend >= $10,000");
        execRule.setMinAmount(new BigDecimal("10000.00"));
        execRule.setMaxAmount(null);
        execRule.setStepOrder(3);
        execRule.setApproverRole("APPROVER");
        execRule.setDueDays(5);
        execRule.setStatus("ACTIVE");
        approvalRuleRepository.save(execRule);
    }

    private void ensureDemoVendorComplianceDocuments(Vendor vendor, UUID adminUserId) {
        List<VendorDocument> existing = vendorDocumentRepository.findByVendorIdOrderByCreatedAtDesc(vendor.getId());
        LocalDate issueDate = LocalDate.now().minusMonths(2);
        LocalDate expirationDate = LocalDate.now().plusYears(1);

        ensureDoc(vendor.getId(), existing, "TAX_CERTIFICATE", "apex-supplies-w9-2026.pdf",
                issueDate, expirationDate, adminUserId);
        ensureDoc(vendor.getId(), existing, "BUSINESS_LICENSE", "apex-supplies-business-license.pdf",
                issueDate, expirationDate, adminUserId);
        ensureDoc(vendor.getId(), existing, "INSURANCE_CERTIFICATE", "apex-supplies-coi-2026.pdf",
                issueDate, expirationDate, adminUserId);
    }

    private void ensureDoc(UUID vendorId, List<VendorDocument> existing, String docType, String fileName,
                           LocalDate issueDate, LocalDate expirationDate, UUID adminUserId) {
        List<VendorDocument> matching = existing.stream()
                .filter(d -> docType.equalsIgnoreCase(d.getDocumentType())
                        || fileName.equalsIgnoreCase(d.getFileName()))
                .toList();
        if (!matching.isEmpty()) {
            VendorDocument primary = matching.get(0);
            primary.setVerificationStatus("VERIFIED");
            primary.setVerificationComments("Verified baseline compliance document");
            primary.setVerifiedByUserId(adminUserId);
            primary.setVerifiedAt(Instant.now());
            if (primary.getExpirationDate() == null || primary.getExpirationDate().isBefore(LocalDate.now())) {
                primary.setExpirationDate(expirationDate);
            }
            vendorDocumentRepository.save(primary);
            for (int i = 1; i < matching.size(); i++) {
                vendorDocumentRepository.delete(matching.get(i));
            }
            return;
        }
        VendorDocument doc = new VendorDocument(
                vendorId,
                docType,
                fileName,
                "demo/vendors/" + vendorId + "/" + fileName,
                1024L,
                "application/pdf",
                "0000000000000000000000000000000000000000000000000000000000000000",
                issueDate,
                expirationDate
        );
        doc.setVerificationStatus("VERIFIED");
        doc.setVerificationComments("Verified baseline compliance document");
        doc.setVerifiedByUserId(adminUserId);
        doc.setVerifiedAt(Instant.now());
        vendorDocumentRepository.save(doc);
    }

    public record CleanupSummary(
            int deletedRequisitions,
            int deletedRfqs,
            int deletedPurchaseOrders,
            int deletedCategories,
            int deletedUoms
    ) {}
}
