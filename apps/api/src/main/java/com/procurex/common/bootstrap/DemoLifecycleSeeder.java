package com.procurex.common.bootstrap;

import com.procurex.approval.domain.ApprovalStep;
import com.procurex.approval.repository.ApprovalStepRepository;
import com.procurex.audit.service.AuditService;
import com.procurex.catalog.domain.Category;
import com.procurex.catalog.domain.UnitOfMeasure;
import com.procurex.catalog.repository.CategoryRepository;
import com.procurex.catalog.repository.UnitOfMeasureRepository;
import com.procurex.common.context.TenantContext;
import com.procurex.evaluation.domain.AwardType;
import com.procurex.evaluation.dto.EvaluationDtos.AwardRequest;
import com.procurex.evaluation.dto.EvaluationDtos.EvaluationScoreInput;
import com.procurex.evaluation.service.EvaluationService;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.UserRepository;
import com.procurex.notification.service.NotificationService;
import com.procurex.order.domain.PoStatus;
import com.procurex.order.domain.PurchaseOrder;
import com.procurex.order.dto.PoDtos.CancelPoRequest;
import com.procurex.order.dto.PoDtos.CreatePoFromAwardRequest;
import com.procurex.order.dto.PoDtos.CreateStandalonePoRequest;
import com.procurex.order.dto.PoDtos.PoLineInput;
import com.procurex.order.dto.PoDtos.PurchaseOrderDetailResponse;
import com.procurex.order.dto.PoDtos.VendorAcknowledgeRequest;
import com.procurex.order.repository.PurchaseOrderRepository;
import com.procurex.order.service.PurchaseOrderService;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.Location;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.LocationRepository;
import com.procurex.performance.dto.PerformanceDtos.CreateReviewRequest;
import com.procurex.performance.dto.PerformanceDtos.VendorPerformanceReviewResponse;
import com.procurex.performance.repository.VendorPerformanceReviewRepository;
import com.procurex.performance.service.VendorPerformanceService;
import com.procurex.quotation.dto.QuotationDtos.CreateQuotationRequest;
import com.procurex.quotation.dto.QuotationDtos.QuotationLineInput;
import com.procurex.quotation.dto.QuotationDtos.QuotationResponse;
import com.procurex.quotation.service.QuotationService;
import com.procurex.receipt.domain.DiscrepancyType;
import com.procurex.receipt.dto.ReceiptDtos.CreateReceiptRequest;
import com.procurex.receipt.dto.ReceiptDtos.ReceiptDiscrepancyInput;
import com.procurex.receipt.dto.ReceiptDtos.ReceiptLineInput;
import com.procurex.receipt.service.ReceiptService;
import com.procurex.requisition.domain.Requisition;
import com.procurex.requisition.domain.RequisitionLine;
import com.procurex.requisition.repository.RequisitionRepository;
import com.procurex.sourcing.domain.RfqStatus;
import com.procurex.sourcing.dto.RfqDtos.CreateRfqFromRequisitionRequest;
import com.procurex.sourcing.dto.RfqDtos.CreateRfqRequest;
import com.procurex.sourcing.dto.RfqDtos.RfqDetailDto;
import com.procurex.sourcing.dto.RfqDtos.RfqLineRequest;
import com.procurex.sourcing.repository.RfqRepository;
import com.procurex.sourcing.service.RfqService;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.domain.VendorBankDetails;
import com.procurex.vendor.domain.VendorDocument;
import com.procurex.vendor.repository.VendorBankDetailsRepository;
import com.procurex.vendor.repository.VendorDocumentRepository;
import com.procurex.vendor.repository.VendorRepository;
import com.procurex.vendor.service.BankEncryptionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Idempotent development/demo-only lifecycle seeder that populates end-to-end
 * procurement workflows (RFQs, quotations, evaluations, awards, purchase orders
 * across all vendor-visible states, receipts with discrepancies, performance reviews,
 * vendor bank/compliance profile, notifications, and audit events).
 */
@Component
@Profile({"dev", "demo"})
public class DemoLifecycleSeeder {

    private static final Logger log = LoggerFactory.getLogger(DemoLifecycleSeeder.class);

    private final Environment environment;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final LocationRepository locationRepository;
    private final CategoryRepository categoryRepository;
    private final UnitOfMeasureRepository uomRepository;
    private final VendorRepository vendorRepository;
    private final VendorBankDetailsRepository vendorBankDetailsRepository;
    private final VendorDocumentRepository vendorDocumentRepository;
    private final BankEncryptionService bankEncryptionService;
    private final RequisitionRepository requisitionRepository;
    private final RfqRepository rfqRepository;
    private final RfqService rfqService;
    private final QuotationService quotationService;
    private final EvaluationService evaluationService;
    private final PurchaseOrderRepository poRepository;
    private final PurchaseOrderService purchaseOrderService;
    private final ReceiptService receiptService;
    private final VendorPerformanceReviewRepository reviewRepository;
    private final VendorPerformanceService vendorPerformanceService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final ApprovalStepRepository approvalStepRepository;
    private final JdbcTemplate jdbcTemplate;

    public DemoLifecycleSeeder(
            Environment environment,
            UserRepository userRepository,
            DepartmentRepository departmentRepository,
            LocationRepository locationRepository,
            CategoryRepository categoryRepository,
            UnitOfMeasureRepository uomRepository,
            VendorRepository vendorRepository,
            VendorBankDetailsRepository vendorBankDetailsRepository,
            VendorDocumentRepository vendorDocumentRepository,
            BankEncryptionService bankEncryptionService,
            RequisitionRepository requisitionRepository,
            RfqRepository rfqRepository,
            RfqService rfqService,
            QuotationService quotationService,
            EvaluationService evaluationService,
            PurchaseOrderRepository poRepository,
            PurchaseOrderService purchaseOrderService,
            ReceiptService receiptService,
            VendorPerformanceReviewRepository reviewRepository,
            VendorPerformanceService vendorPerformanceService,
            NotificationService notificationService,
            AuditService auditService,
            ApprovalStepRepository approvalStepRepository,
            JdbcTemplate jdbcTemplate
    ) {
        this.environment = environment;
        this.userRepository = userRepository;
        this.departmentRepository = departmentRepository;
        this.locationRepository = locationRepository;
        this.categoryRepository = categoryRepository;
        this.uomRepository = uomRepository;
        this.vendorRepository = vendorRepository;
        this.vendorBankDetailsRepository = vendorBankDetailsRepository;
        this.vendorDocumentRepository = vendorDocumentRepository;
        this.bankEncryptionService = bankEncryptionService;
        this.requisitionRepository = requisitionRepository;
        this.rfqRepository = rfqRepository;
        this.rfqService = rfqService;
        this.quotationService = quotationService;
        this.evaluationService = evaluationService;
        this.poRepository = poRepository;
        this.purchaseOrderService = purchaseOrderService;
        this.receiptService = receiptService;
        this.reviewRepository = reviewRepository;
        this.vendorPerformanceService = vendorPerformanceService;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.approvalStepRepository = approvalStepRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public void seedLifecycleIfMissing(UUID orgId) {
        if (environment != null && environment.acceptsProfiles(Profiles.of("prod"))) {
            log.error("CRITICAL SECURITY VIOLATION: DemoLifecycleSeeder attempted to run in production profile!");
            throw new IllegalStateException("DemoLifecycleSeeder is strictly forbidden from executing in prod profile.");
        }

        User admin = userRepository.findByNormalizedEmail("admin@procurex.io").orElse(null);
        User requester = userRepository.findByNormalizedEmail("requester@procurex.io").orElse(null);
        User approver = userRepository.findByNormalizedEmail("approver@procurex.io").orElse(null);
        User vendorUser = userRepository.findByNormalizedEmail("vendor@apexsupplies.com").orElse(null);
        Vendor vendor = vendorRepository.findByOrganizationIdAndVendorCode(orgId, "VND-000101").orElse(null);

        if (admin == null || requester == null || approver == null || vendorUser == null || vendor == null) {
            log.warn("Skipping lifecycle demo seed: canonical users or Apex Supplies vendor missing for org {}", orgId);
            return;
        }

        TenantContext.setCurrentTenant(orgId);
        try {
            cleanupE2eArtifactsIfPresent(orgId);
            ensureVendorProfileDetails(vendor, admin);

            Category serverCat = categoryRepository.findByOrgIdAndCode(orgId, "SUB_SERVER")
                    .or(() -> categoryRepository.findByOrgIdAndCode(orgId, "CAT-IT"))
                    .orElse(null);
            Category laptopCat = categoryRepository.findByOrgIdAndCode(orgId, "SUB_LAPTOP")
                    .or(() -> categoryRepository.findByOrgIdAndCode(orgId, "CAT-IT"))
                    .orElse(null);
            UnitOfMeasure eaUom = uomRepository.findByOrgIdAndCode(orgId, "EA").orElse(null);
            Department itDept = departmentRepository.findByOrganizationIdAndCode(orgId, "DEPT-IT").orElse(null);
            Location hq = locationRepository.findByOrganizationIdAndCode(orgId, "HQ-SFO").orElse(null);

            Requisition approvedReq = ensureApprovedRequisition(orgId, requester, itDept, hq, serverCat, eaUom);

            if (rfqRepository.findByOrgId(orgId, PageRequest.of(0, 1)).isEmpty()) {
                seedRfqsAndQuotations(orgId, admin, approver, vendorUser, vendor, approvedReq, laptopCat, serverCat);
            }

            seedAdditionalPurchaseOrders(orgId, admin, approver, vendorUser, vendor, laptopCat, serverCat);
            seedPerformanceReviews(orgId, admin, vendorUser, vendor);
            ensureApproverPendingNotifications(orgId, approver);

            log.info("Demo lifecycle seeding verified/completed for org {}", orgId);
        } finally {
            TenantContext.clear();
        }
    }

    private void ensureVendorProfileDetails(Vendor vendor, User admin) {
        if (vendorBankDetailsRepository.findByVendorId(vendor.getId()).isEmpty()) {
            String rawAccount = "409288119904";
            VendorBankDetails bank = new VendorBankDetails(
                    vendor.getId(),
                    "Silicon Valley Commercial Bank",
                    bankEncryptionService.encrypt(rawAccount),
                    bankEncryptionService.maskAccountNumber(rawAccount),
                    "121000358",
                    "San Jose Corporate Branch",
                    "CURRENT"
            );
            vendorBankDetailsRepository.save(bank);
        }

        if (vendorDocumentRepository.findByVendorIdOrderByCreatedAtDesc(vendor.getId()).isEmpty()) {
            VendorDocument w9 = new VendorDocument(
                    vendor.getId(),
                    "TAX_REGISTRATION",
                    "apex-supplies-w9-2026.pdf",
                    "seed/vendors/" + vendor.getId() + "/apex-supplies-w9-2026.pdf",
                    148200L,
                    "application/pdf",
                    sha256("apex-supplies-w9-2026"),
                    LocalDate.now().minusMonths(3),
                    LocalDate.now().plusYears(2)
            );
            w9.setVerificationStatus("VERIFIED");
            w9.setVerificationComments("Verified US-EIN tax registration certificate");
            w9.setVerifiedByUserId(admin.getId());
            w9.setVerifiedAt(Instant.now().minus(15, ChronoUnit.DAYS));
            vendorDocumentRepository.save(w9);

            VendorDocument insurance = new VendorDocument(
                    vendor.getId(),
                    "INSURANCE_CERTIFICATE",
                    "apex-supplies-liability-2026.pdf",
                    "seed/vendors/" + vendor.getId() + "/apex-supplies-liability-2026.pdf",
                    214500L,
                    "application/pdf",
                    sha256("apex-supplies-liability-2026"),
                    LocalDate.now().minusMonths(1),
                    LocalDate.now().plusMonths(11)
            );
            insurance.setVerificationStatus("VERIFIED");
            insurance.setVerificationComments("General commercial liability coverage verified");
            insurance.setVerifiedByUserId(admin.getId());
            insurance.setVerifiedAt(Instant.now().minus(10, ChronoUnit.DAYS));
            vendorDocumentRepository.save(insurance);
        }
    }

    private Requisition ensureApprovedRequisition(
            UUID orgId,
            User requester,
            Department itDept,
            Location hq,
            Category serverCat,
            UnitOfMeasure eaUom
    ) {
        return requisitionRepository.findByOrgIdAndRequisitionNumber(orgId, "REQ-2026-00003")
                .orElseGet(() -> {
                    Requisition req3 = new Requisition();
                    req3.setOrgId(orgId);
                    req3.setRequisitionNumber("REQ-2026-00003");
                    req3.setTitle("Enterprise Network Switches & Rack Hardware");
                    req3.setRequesterId(requester.getId());
                    if (itDept != null) req3.setDepartmentId(itDept.getId());
                    if (hq != null) req3.setLocationId(hq.getId());
                    req3.setRequiredByDate(LocalDate.now().plusDays(18));
                    req3.setJustification("Core data center network redundancy upgrade");
                    req3.setCurrency("USD");
                    req3.setTotalAmount(new BigDecimal("14500.00"));
                    req3.setStatus("APPROVED");
                    req3.setVersion(1);

                    if (serverCat != null && eaUom != null) {
                        RequisitionLine line = new RequisitionLine();
                        line.setRequisition(req3);
                        line.setLineNumber(1);
                        line.setCategoryId(serverCat.getId());
                        line.setDescription("48-Port 25GbE Top-of-Rack Managed Switch");
                        line.setQuantity(new BigDecimal("5.00"));
                        line.setUomId(eaUom.getId());
                        line.setEstimatedUnitPrice(new BigDecimal("2900.00"));
                        line.setLineTotal(new BigDecimal("14500.00"));
                        line.setSpecifications(Map.of("ports", "48x25GbE + 8x100GbE", "redundancy", "Dual Hot-Swap PSU"));
                        req3.setLines(List.of(line));
                    }
                    return requisitionRepository.save(req3);
                });
    }

    private void seedRfqsAndQuotations(
            UUID orgId,
            User admin,
            User approver,
            User vendorUser,
            Vendor vendor,
            Requisition approvedReq,
            Category laptopCat,
            Category serverCat
    ) {
        // 1. OPEN RFQ with a DRAFT quotation from Apex Supplies
        RfqDetailDto openWithDraft = rfqService.createStandaloneRfq(
                orgId,
                new CreateRfqRequest(
                        "Q1 Data Center Networking & Fiber Optics",
                        "Supply and delivery of enterprise fiber transceivers and rack patch panels.",
                        Instant.now().plus(14, ChronoUnit.DAYS),
                        "USD",
                        "Deliver to San Francisco HQ Receiving Dock",
                        "Net 30 upon inspection",
                        "Procurement Administrator",
                        "admin@procurex.io",
                        List.of(
                                new RfqLineRequest(
                                        "100GBASE-SR4 QSFP28 Optical Transceiver",
                                        new BigDecimal("20"),
                                        "EA",
                                        serverCat != null ? serverCat.getId() : null,
                                        new BigDecimal("320.00"),
                                        "MSA compliant, 3-year warranty"
                                ),
                                new RfqLineRequest(
                                        "OM4 LC-LC Armored Fiber Patch Cable (5m)",
                                        new BigDecimal("40"),
                                        "EA",
                                        serverCat != null ? serverCat.getId() : null,
                                        new BigDecimal("45.00"),
                                        "Low-smoke zero-halogen jacket"
                                )
                        ),
                        List.of(vendor.getId())
                ),
                admin.getId()
        );
        openWithDraft = rfqService.publishRfq(orgId, openWithDraft.id(), admin.getId());

        quotationService.createDraft(
                vendorUser,
                new CreateQuotationRequest(
                        openWithDraft.id(),
                        "USD",
                        LocalDate.now().plusDays(30),
                        7,
                        "Net 30",
                        "36-month advance replacement warranty",
                        "Draft pricing prepared for Q1 fiber optics package",
                        BigDecimal.ZERO,
                        new BigDecimal("150.00"),
                        openWithDraft.lines().stream()
                                .map(l -> new QuotationLineInput(
                                        l.id(),
                                        l.targetUnitPrice() != null ? l.targetUnitPrice().subtract(new BigDecimal("10.00")) : new BigDecimal("100.00"),
                                        l.quantity(),
                                        7,
                                        "APX-" + l.lineNumber(),
                                        "Apex Optics",
                                        "In stock for immediate dispatch"
                                ))
                                .toList()
                )
        );

        // 2. Second OPEN RFQ awaiting vendor bid (no quotation yet)
        RfqDetailDto openAwaitingBid = rfqService.createStandaloneRfq(
                orgId,
                new CreateRfqRequest(
                        "2026 Enterprise Workstation Refresh",
                        "Annual developer laptop and docking station refresh for engineering teams.",
                        Instant.now().plus(21, ChronoUnit.DAYS),
                        "USD",
                        "San Francisco HQ & London Hub split shipment",
                        "Net 30",
                        "Procurement Administrator",
                        "admin@procurex.io",
                        List.of(
                                new RfqLineRequest(
                                        "Enterprise Developer Laptop (Core Ultra 9 / 64GB / 2TB)",
                                        new BigDecimal("10"),
                                        "EA",
                                        laptopCat != null ? laptopCat.getId() : null,
                                        new BigDecimal("2400.00"),
                                        "3-year onsite ProSupport"
                                )
                        ),
                        List.of(vendor.getId())
                ),
                admin.getId()
        );
        rfqService.publishRfq(orgId, openAwaitingBid.id(), admin.getId());

        // 3. Evaluated & Awarded RFQ from Approved Requisition -> ISSUED PO
        RfqDetailDto awardedRfq = rfqService.createRfqFromRequisition(
                orgId,
                new CreateRfqFromRequisitionRequest(
                        approvedReq.getId(),
                        "Enterprise Network Switches & Rack Hardware Sourcing",
                        Instant.now().plus(10, ChronoUnit.DAYS),
                        "San Francisco HQ Data Center Cage B",
                        "Net 30",
                        List.of(vendor.getId())
                ),
                admin.getId()
        );
        awardedRfq = rfqService.publishRfq(orgId, awardedRfq.id(), admin.getId());

        QuotationResponse submittedQuote = quotationService.createDraft(
                vendorUser,
                new CreateQuotationRequest(
                        awardedRfq.id(),
                        "USD",
                        LocalDate.now().plusDays(45),
                        10,
                        "Net 30",
                        "5-year hardware replacement warranty",
                        "Full compliance with 25GbE/100GbE rack switch specification",
                        BigDecimal.ZERO,
                        new BigDecimal("250.00"),
                        awardedRfq.lines().stream()
                                .map(l -> new QuotationLineInput(
                                        l.id(),
                                        new BigDecimal("2750.00"),
                                        l.quantity(),
                                        10,
                                        "APX-SW-48X",
                                        "Apex Networking",
                                        "Includes rack mounting rails"
                                ))
                                .toList()
                )
        );
        submittedQuote = quotationService.submitQuotation(submittedQuote.id(), vendorUser);

        rfqService.updateRfqStatus(orgId, awardedRfq.id(), RfqStatus.CLOSED, "Demo lifecycle evaluation cycle closed", admin.getId());
        rfqService.unsealBids(orgId, awardedRfq.id(), admin);

        evaluationService.scoreQuotation(
                awardedRfq.id(),
                admin,
                new EvaluationScoreInput(
                        submittedQuote.id(),
                        new BigDecimal("94.0"),
                        new BigDecimal("92.0"),
                        new BigDecimal("90.0"),
                        new BigDecimal("95.0"),
                        "Strong technical compliance and competitive unit pricing below target budget."
                )
        );

        evaluationService.authorizeAward(
                awardedRfq.id(),
                admin,
                new AwardRequest(
                        AwardType.FULL_AWARD,
                        submittedQuote.id(),
                        "Awarded to Apex Supplies Global based on highest composite score and verified SLA terms.",
                        null
                )
        );

        // Create ISSUED PO from the award (ready for vendor acknowledgement)
        PurchaseOrderDetailResponse issuedPo = purchaseOrderService.createPoFromAward(
                orgId,
                new CreatePoFromAwardRequest(
                        awardedRfq.id(),
                        "San Francisco HQ Data Center Cage B",
                        "Accounts Payable, Apex Global Enterprise",
                        "FOB Destination",
                        LocalDate.now().plusDays(12),
                        approver.getId()
                ),
                admin
        );
        purchaseOrderService.submitForApproval(orgId, issuedPo.id(), approver.getId(), admin);
        purchaseOrderService.approvePo(orgId, issuedPo.id(), approver);
        purchaseOrderService.issuePo(orgId, issuedPo.id(), admin);

        notificationService.sendInAppNotification(
                orgId,
                vendorUser.getId(),
                "New Purchase Order Issued: " + issuedPo.poNumber(),
                "Purchase order " + issuedPo.poNumber() + " has been issued and is awaiting vendor acknowledgement.",
                "PO_ISSUED",
                "PURCHASE_ORDER",
                issuedPo.id().toString()
        );
    }

    private void seedAdditionalPurchaseOrders(
            UUID orgId,
            User admin,
            User approver,
            User vendorUser,
            Vendor vendor,
            Category laptopCat,
            Category serverCat
    ) {
        List<PurchaseOrder> existingPos = poRepository.findByOrgIdOrderByCreatedAtDesc(orgId);
        boolean hasIssued = existingPos.stream().anyMatch(p -> p.getStatus() == PoStatus.ISSUED);
        boolean hasAcknowledged = existingPos.stream().anyMatch(p -> p.getStatus() == PoStatus.ACKNOWLEDGED);
        boolean hasPartial = existingPos.stream().anyMatch(p -> p.getStatus() == PoStatus.PARTIALLY_RECEIVED);
        boolean hasCompleted = existingPos.stream().anyMatch(p -> p.getStatus() == PoStatus.COMPLETED);
        boolean hasCancelled = existingPos.stream().anyMatch(p -> p.getStatus() == PoStatus.CANCELLED);

        if (!hasIssued) {
            createApprovedIssuedPo(
                    orgId, admin, approver, vendor,
                    serverCat != null ? serverCat.getId() : null,
                    "Enterprise 25GbE Rack Switch Package",
                    new BigDecimal("5"),
                    new BigDecimal("2750.00"),
                    LocalDate.now().plusDays(12)
            );
        }

        if (!hasAcknowledged) {
            PurchaseOrderDetailResponse po = createApprovedIssuedPo(
                    orgId, admin, approver, vendor,
                    serverCat != null ? serverCat.getId() : null,
                    "NVMe Enterprise Storage Array Expansion Shelf",
                    new BigDecimal("4"),
                    new BigDecimal("1850.00"),
                    LocalDate.now().plusDays(15)
            );
            purchaseOrderService.acknowledgePo(
                    po.id(),
                    new VendorAcknowledgeRequest("ACK-APX-2026-101", LocalDate.now().plusDays(14)),
                    vendorUser
            );
        }

        if (!hasPartial) {
            PurchaseOrderDetailResponse po = createApprovedIssuedPo(
                    orgId, admin, approver, vendor,
                    laptopCat != null ? laptopCat.getId() : null,
                    "Thunderbolt 4 Enterprise Docking Station",
                    new BigDecimal("10"),
                    new BigDecimal("280.00"),
                    LocalDate.now().plusDays(7)
            );
            po = purchaseOrderService.acknowledgePo(
                    po.id(),
                    new VendorAcknowledgeRequest("ACK-APX-2026-102", LocalDate.now().plusDays(6)),
                    vendorUser
            );
            UUID lineId = po.lines().get(0).id();
            receiptService.createReceipt(
                    orgId,
                    new CreateReceiptRequest(
                            po.id(),
                            "DN-APX-8841",
                            "FedEx Freight",
                            "FX-77901234",
                            Instant.now().minus(2, ChronoUnit.DAYS),
                            "First shipment arrived; 2 units held due to damaged outer packaging",
                            List.of(new ReceiptLineInput(lineId, new BigDecimal("6"), new BigDecimal("1"), "6 accepted, 1 damaged in transit")),
                            List.of(new ReceiptDiscrepancyInput(
                                    lineId,
                                    DiscrepancyType.DAMAGED,
                                    new BigDecimal("1"),
                                    "1 docking station arrived with cracked power adapter housing; 3 remaining on backorder"
                            ))
                    ),
                    admin
            );
        }

        if (!hasCompleted) {
            PurchaseOrderDetailResponse po = createApprovedIssuedPo(
                    orgId, admin, approver, vendor,
                    laptopCat != null ? laptopCat.getId() : null,
                    "27-inch 4K USB-C Calibrated Engineering Monitor",
                    new BigDecimal("6"),
                    new BigDecimal("540.00"),
                    LocalDate.now().minusDays(2)
            );
            po = purchaseOrderService.acknowledgePo(
                    po.id(),
                    new VendorAcknowledgeRequest("ACK-APX-2026-103", LocalDate.now().minusDays(3)),
                    vendorUser
            );
            UUID lineId = po.lines().get(0).id();
            receiptService.createReceipt(
                    orgId,
                    new CreateReceiptRequest(
                            po.id(),
                            "DN-APX-8810",
                            "UPS Priority",
                            "1Z999AA10123456784",
                            Instant.now().minus(4, ChronoUnit.DAYS),
                            "Complete shipment inspected and accepted without discrepancy",
                            List.of(new ReceiptLineInput(lineId, new BigDecimal("6"), BigDecimal.ZERO, "All 6 units verified")),
                            List.of()
                    ),
                    admin
            );
        }

        if (!hasCancelled) {
            PurchaseOrderDetailResponse po = createApprovedIssuedPo(
                    orgId, admin, approver, vendor,
                    serverCat != null ? serverCat.getId() : null,
                    "Legacy Rack UPS Battery Cartridge (Superseded Spec)",
                    new BigDecimal("4"),
                    new BigDecimal("420.00"),
                    LocalDate.now().plusDays(20)
            );
            purchaseOrderService.cancelPo(
                    orgId,
                    po.id(),
                    new CancelPoRequest("Superseded by lithium-ion UPS refresh standard; re-issued under new spec."),
                    admin
            );
        }
    }

    private PurchaseOrderDetailResponse createApprovedIssuedPo(
            UUID orgId,
            User admin,
            User approver,
            Vendor vendor,
            UUID categoryId,
            String description,
            BigDecimal quantity,
            BigDecimal unitPrice,
            LocalDate promisedDate
    ) {
        PurchaseOrderDetailResponse po = purchaseOrderService.createStandalonePo(
                orgId,
                new CreateStandalonePoRequest(
                        vendor.getId(),
                        null,
                        "USD",
                        "Net 30",
                        "FOB Destination",
                        "San Francisco HQ Receiving Dock",
                        "Accounts Payable, Apex Global Enterprise",
                        promisedDate,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        List.of(new PoLineInput(categoryId, description, quantity, "EA", unitPrice))
                ),
                admin
        );
        purchaseOrderService.submitForApproval(orgId, po.id(), approver.getId(), admin);
        purchaseOrderService.approvePo(orgId, po.id(), approver);
        return purchaseOrderService.issuePo(orgId, po.id(), admin);
    }

    private void seedPerformanceReviews(UUID orgId, User admin, User vendorUser, Vendor vendor) {
        if (!reviewRepository.existsByOrgIdAndVendorIdAndReviewPeriod(orgId, vendor.getId(), "2025-Q4")) {
            VendorPerformanceReviewResponse r1 = vendorPerformanceService.createReview(
                    orgId,
                    new CreateReviewRequest(
                            vendor.getId(),
                            "2025-Q4",
                            new BigDecimal("88.00"),
                            new BigDecimal("92.00"),
                            new BigDecimal("86.00"),
                            new BigDecimal("90.00"),
                            new BigDecimal("95.00"),
                            "Consistent Q4 hardware fulfillment across SF and London hubs.",
                            "Strong delivery reliability and proactive RMA handling during peak Q4."
                    ),
                    admin
            );
            vendorPerformanceService.publishReview(orgId, r1.id(), admin);
        }

        if (!reviewRepository.existsByOrgIdAndVendorIdAndReviewPeriod(orgId, vendor.getId(), "2026-Q1")) {
            VendorPerformanceReviewResponse r2 = vendorPerformanceService.createReview(
                    orgId,
                    new CreateReviewRequest(
                            vendor.getId(),
                            "2026-Q1",
                            new BigDecimal("93.00"),
                            new BigDecimal("94.00"),
                            new BigDecimal("91.00"),
                            new BigDecimal("92.00"),
                            new BigDecimal("96.00"),
                            "Exceeded SLA targets on network switch and workstation packages.",
                            "Exemplary SLA responsiveness and 100% compliance documentation."
                    ),
                    admin
            );
            vendorPerformanceService.publishReview(orgId, r2.id(), admin);

            notificationService.sendInAppNotification(
                    orgId,
                    vendorUser.getId(),
                    "Q1 2026 Performance Scorecard Published",
                    "Your 2026-Q1 vendor performance scorecard has been published and is available in your portal.",
                    "VENDOR_SCORECARD_PUBLISHED",
                    "VENDOR_PERFORMANCE",
                    r2.id().toString()
            );
        }

        auditService.recordEvent(
                orgId,
                "DEMO_LIFECYCLE_VERIFIED",
                admin.getId(),
                admin.getEmail(),
                "ADMINISTRATOR",
                "SYSTEM",
                orgId.toString(),
                "SEED",
                "SUCCESS",
                "Verified deterministic development/demo procurement lifecycle dataset",
                "{\"vendorCode\":\"VND-000101\"}"
        );
    }

    private void ensureApproverPendingNotifications(UUID orgId, User approver) {
        List<ApprovalStep> pendingSteps = approvalStepRepository.findPendingStepsForUser(
                orgId,
                approver.getId(),
                List.of("APPROVER")
        );
        for (ApprovalStep step : pendingSteps) {
            if (step.getInstance() == null || step.getInstance().getRequisitionId() == null) {
                continue;
            }
            UUID reqId = step.getInstance().getRequisitionId();
            requisitionRepository.findByOrgIdAndId(orgId, reqId).ifPresent(req ->
                    notificationService.sendInAppNotificationIdempotent(
                            orgId,
                            approver.getId(),
                            "Approval Task Assigned: " + req.getRequisitionNumber(),
                            "Requisition " + req.getRequisitionNumber() + " (" + req.getTitle() + ") requires your approval.",
                            "APPROVAL_TASK_ASSIGNED",
                            "REQUISITION",
                            req.getId().toString()
                    )
            );
        }
    }

    /**
     * Dev/demo-only cleanup for E2E-prefixed records accidentally created against the dev database.
     * Strictly forbidden in production and skipped in automated test profile.
     */
    public void cleanupE2eArtifactsIfPresent(UUID orgId) {
        if (environment != null && environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException("E2E artifact cleanup is strictly forbidden in prod profile.");
        }
        if (environment == null || environment.acceptsProfiles(Profiles.of("test"))) {
            return;
        }

        List<UUID> e2eReqIds = jdbcTemplate.queryForList(
                "SELECT id FROM requisitions WHERE org_id = ? AND (title LIKE 'E2E %' OR title LIKE 'SelfApprove Audit Req %' OR title LIKE 'Playwright %')",
                UUID.class,
                orgId
        );
        List<UUID> e2eRfqIds = jdbcTemplate.queryForList(
                "SELECT id FROM rfqs WHERE org_id = ? AND (title LIKE 'E2E %' OR title LIKE 'Playwright %')",
                UUID.class,
                orgId
        );

        if (e2eReqIds.isEmpty() && e2eRfqIds.isEmpty()) {
            return;
        }

        if (!e2eRfqIds.isEmpty()) {
            String rfqIn = String.join(",", e2eRfqIds.stream().map(id -> "'" + id + "'").toList());
            List<UUID> e2ePoIds = jdbcTemplate.queryForList(
                    "SELECT id FROM purchase_orders WHERE org_id = ? AND rfq_id IN (" + rfqIn + ")",
                    UUID.class,
                    orgId
            );
            if (!e2ePoIds.isEmpty()) {
                String poIn = String.join(",", e2ePoIds.stream().map(id -> "'" + id + "'").toList());
                jdbcTemplate.update("DELETE FROM receipt_discrepancies WHERE receipt_id IN (SELECT id FROM receipts WHERE purchase_order_id IN (" + poIn + "))");
                jdbcTemplate.update("DELETE FROM receipt_lines WHERE receipt_id IN (SELECT id FROM receipts WHERE purchase_order_id IN (" + poIn + "))");
                jdbcTemplate.update("DELETE FROM receipts WHERE purchase_order_id IN (" + poIn + ")");
                jdbcTemplate.update("DELETE FROM purchase_order_revisions WHERE purchase_order_id IN (" + poIn + ")");
                jdbcTemplate.update("DELETE FROM purchase_order_lines WHERE purchase_order_id IN (" + poIn + ")");
                jdbcTemplate.update("DELETE FROM purchase_orders WHERE id IN (" + poIn + ")");
            }
            jdbcTemplate.update("DELETE FROM sourcing_awards WHERE rfq_id IN (" + rfqIn + ")");
            jdbcTemplate.update("DELETE FROM quotation_evaluations WHERE rfq_id IN (" + rfqIn + ")");
            jdbcTemplate.update("DELETE FROM quotation_versions WHERE quotation_id IN (SELECT id FROM quotations WHERE rfq_id IN (" + rfqIn + "))");
            jdbcTemplate.update("DELETE FROM quotation_attachments WHERE quotation_id IN (SELECT id FROM quotations WHERE rfq_id IN (" + rfqIn + "))");
            jdbcTemplate.update("DELETE FROM quotation_lines WHERE quotation_id IN (SELECT id FROM quotations WHERE rfq_id IN (" + rfqIn + "))");
            jdbcTemplate.update("DELETE FROM quotations WHERE rfq_id IN (" + rfqIn + ")");
            jdbcTemplate.update("DELETE FROM rfq_clarifications WHERE rfq_id IN (" + rfqIn + ")");
            jdbcTemplate.update("DELETE FROM rfq_deadline_extensions WHERE rfq_id IN (" + rfqIn + ")");
            jdbcTemplate.update("DELETE FROM rfq_vendor_invitations WHERE rfq_id IN (" + rfqIn + ")");
            jdbcTemplate.update("DELETE FROM rfq_lines WHERE rfq_id IN (" + rfqIn + ")");
            jdbcTemplate.update("DELETE FROM rfqs WHERE id IN (" + rfqIn + ")");
        }

        if (!e2eReqIds.isEmpty()) {
            String reqIn = String.join(",", e2eReqIds.stream().map(id -> "'" + id + "'").toList());
            jdbcTemplate.update("DELETE FROM approval_decisions WHERE step_id IN (SELECT id FROM approval_steps WHERE instance_id IN (SELECT id FROM approval_instances WHERE requisition_id IN (" + reqIn + ")))");
            jdbcTemplate.update("DELETE FROM approval_steps WHERE instance_id IN (SELECT id FROM approval_instances WHERE requisition_id IN (" + reqIn + "))");
            jdbcTemplate.update("DELETE FROM approval_instances WHERE requisition_id IN (" + reqIn + ")");
            jdbcTemplate.update("DELETE FROM requisition_attachments WHERE requisition_id IN (" + reqIn + ")");
            jdbcTemplate.update("DELETE FROM requisition_versions WHERE requisition_id IN (" + reqIn + ")");
            jdbcTemplate.update("DELETE FROM requisition_lines WHERE requisition_id IN (" + reqIn + ")");
            jdbcTemplate.update("DELETE FROM requisitions WHERE id IN (" + reqIn + ")");
        }

        log.info("Cleaned {} E2E requisitions and {} E2E RFQs from dev org {}", e2eReqIds.size(), e2eRfqIds.size(), orgId);
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return "0".repeat(64);
        }
    }
}
