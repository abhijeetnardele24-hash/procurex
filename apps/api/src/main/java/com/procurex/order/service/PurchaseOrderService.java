package com.procurex.order.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.evaluation.domain.AwardType;
import com.procurex.evaluation.domain.SourcingAward;
import com.procurex.evaluation.repository.SourcingAwardRepository;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.organization.service.NumberingSequenceService;
import com.procurex.order.domain.PoStatus;
import com.procurex.order.domain.PurchaseOrder;
import com.procurex.order.domain.PurchaseOrderLine;
import com.procurex.order.domain.PurchaseOrderRevision;
import com.procurex.order.dto.PoDtos.*;
import com.procurex.order.repository.PurchaseOrderLineRepository;
import com.procurex.order.repository.PurchaseOrderRepository;
import com.procurex.order.repository.PurchaseOrderRevisionRepository;
import com.procurex.quotation.domain.Quotation;
import com.procurex.quotation.domain.QuotationLine;
import com.procurex.sourcing.domain.Rfq;
import com.procurex.sourcing.domain.RfqStatus;
import com.procurex.sourcing.repository.RfqRepository;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.domain.VendorUser;
import com.procurex.vendor.repository.VendorRepository;
import com.procurex.vendor.repository.VendorUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
public class PurchaseOrderService {

    private final PurchaseOrderRepository poRepository;
    private final PurchaseOrderLineRepository poLineRepository;
    private final PurchaseOrderRevisionRepository poRevisionRepository;
    private final RfqRepository rfqRepository;
    private final SourcingAwardRepository awardRepository;
    private final VendorRepository vendorRepository;
    private final VendorUserRepository vendorUserRepository;
    private final OrganizationRepository organizationRepository;
    private final NumberingSequenceService numberingSequenceService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final com.procurex.identity.repository.UserRepository userRepository;
    private final com.procurex.notification.service.NotificationService notificationService;

    @org.springframework.beans.factory.annotation.Autowired
    public PurchaseOrderService(
            PurchaseOrderRepository poRepository,
            PurchaseOrderLineRepository poLineRepository,
            PurchaseOrderRevisionRepository poRevisionRepository,
            RfqRepository rfqRepository,
            SourcingAwardRepository awardRepository,
            VendorRepository vendorRepository,
            VendorUserRepository vendorUserRepository,
            OrganizationRepository organizationRepository,
            NumberingSequenceService numberingSequenceService,
            AuditService auditService,
            ObjectMapper objectMapper,
            com.procurex.identity.repository.UserRepository userRepository,
            com.procurex.notification.service.NotificationService notificationService
    ) {
        this.poRepository = poRepository;
        this.poLineRepository = poLineRepository;
        this.poRevisionRepository = poRevisionRepository;
        this.rfqRepository = rfqRepository;
        this.awardRepository = awardRepository;
        this.vendorRepository = vendorRepository;
        this.vendorUserRepository = vendorUserRepository;
        this.organizationRepository = organizationRepository;
        this.numberingSequenceService = numberingSequenceService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.procurex.notification.service.NotificationService notificationService;

    public PurchaseOrderService(
            PurchaseOrderRepository poRepository,
            PurchaseOrderLineRepository poLineRepository,
            PurchaseOrderRevisionRepository poRevisionRepository,
            RfqRepository rfqRepository,
            SourcingAwardRepository awardRepository,
            VendorRepository vendorRepository,
            VendorUserRepository vendorUserRepository,
            OrganizationRepository organizationRepository,
            NumberingSequenceService numberingSequenceService,
            AuditService auditService,
            ObjectMapper objectMapper
    ) {
        this(poRepository, poLineRepository, poRevisionRepository, rfqRepository, awardRepository,
                vendorRepository, vendorUserRepository, organizationRepository, numberingSequenceService,
                auditService, objectMapper, null, null);
    }

    // FR-PO-001, FR-PO-002, FR-PO-003, FR-PO-004: Create PO from Sourcing Award
    @Transactional
    public PurchaseOrderDetailResponse createPoFromAward(UUID orgId, CreatePoFromAwardRequest req, User user) {
        enforceAdmin(user);

        Rfq rfq = rfqRepository.findByIdAndOrgId(req.rfqId(), orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RFQ not found: " + req.rfqId()));

        if (rfq.getStatus() != RfqStatus.AWARDED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PO can only be generated from AWARDED RFQs");
        }

        if (poRepository.existsByRfqId(rfq.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "A Purchase Order has already been generated for this RFQ");
        }

        SourcingAward award = awardRepository.findByRfqId(rfq.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "No award record found for RFQ"));

        if (award.getAwardType() != AwardType.FULL_AWARD || award.getQuotation() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot generate PO from a NO_AWARD sourcing resolution");
        }

        Quotation quote = award.getQuotation();
        Vendor vendor = award.getVendor();

        // FR-PO-003: Monotonic gapless sequence number
        String poNumber = numberingSequenceService.nextFormattedNumber(orgId, "PURCHASE_ORDER");

        PurchaseOrder po = new PurchaseOrder(orgId, poNumber, vendor, quote.getCurrency(), user.getId());
        po.setRfq(rfq);
        po.setQuotation(quote);
        po.setRequisitionId(rfq.getRequisitionId());
        po.setStatus(PoStatus.PENDING_APPROVAL); // Ready for internal review
        po.setPaymentTerms(quote.getPaymentTerms() != null ? quote.getPaymentTerms() : "Net 30");
        po.setDeliveryTerms(req.deliveryTerms() != null ? req.deliveryTerms() : rfq.getDeliveryRequirements());
        po.setShippingAddress(req.shippingAddress() != null ? req.shippingAddress() : "Primary Headquarters Receiving Dock");
        po.setBillingAddress(req.billingAddress() != null ? req.billingAddress() : "Accounts Payable Dept");
        po.setPromisedDeliveryDate(req.promisedDeliveryDate() != null ? req.promisedDeliveryDate() : LocalDate.now().plusDays(quote.getLeadTimeDays() != null ? quote.getLeadTimeDays() : 14));
        po.setTaxAmount(quote.getTaxAmount());
        po.setShippingAmount(quote.getShippingAmount());
        if (req.assignedApproverId() != null) {
            po.setAssignedApproverId(req.assignedApproverId());
        }

        // FR-PO-002: Line items copied exactly
        int lineNum = 1;
        for (QuotationLine ql : quote.getLines()) {
            PurchaseOrderLine pol = new PurchaseOrderLine(
                    po,
                    lineNum++,
                    ql.getRfqLine().getDescription(),
                    ql.getQuantity(),
                    ql.getRfqLine().getUnitOfMeasure(),
                    ql.getUnitPrice()
            );
            pol.setCategoryId(ql.getRfqLine().getCategoryId());
            po.getLines().add(pol);
        }

        po.recalculateTotals();
        PurchaseOrder saved = poRepository.save(po);
        recordRevisionSnapshot(saved, "Initial PO creation from Sourcing Award", user);

        auditService.recordEvent(
                orgId,
                "PO_CREATED_FROM_AWARD",
                user.getId(),
                user.getEmail(),
                "ADMINISTRATOR",
                "PURCHASE_ORDER",
                saved.getId().toString(),
                "CREATE",
                "SUCCESS",
                "PO " + saved.getPoNumber() + " generated from RFQ " + rfq.getRfqNumber() + " award to " + vendor.getLegalName(),
                "{\"poNumber\":\"" + saved.getPoNumber() + "\",\"totalAmount\":" + saved.getTotalAmount() + "}"
        );

        return toDetailResponse(saved);
    }

    // FR-PO-001, FR-PO-003, FR-PO-004: Create Standalone PO
    @Transactional
    public PurchaseOrderDetailResponse createStandalonePo(UUID orgId, CreateStandalonePoRequest req, User user) {
        enforceAdmin(user);

        Vendor vendor = vendorRepository.findByIdAndOrganizationId(req.vendorId(), orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor not found in organization"));

        if (!"APPROVED".equalsIgnoreCase(vendor.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Purchase Orders can only be issued to APPROVED vendors");
        }

        String poNumber = numberingSequenceService.nextFormattedNumber(orgId, "PURCHASE_ORDER");

        PurchaseOrder po = new PurchaseOrder(orgId, poNumber, vendor, req.currency() != null ? req.currency() : "USD", user.getId());
        po.setRequisitionId(req.requisitionId());
        po.setStatus(PoStatus.PENDING_APPROVAL);
        po.setPaymentTerms(req.paymentTerms() != null ? req.paymentTerms() : "Net 30");
        po.setDeliveryTerms(req.deliveryTerms());
        po.setShippingAddress(req.shippingAddress() != null ? req.shippingAddress() : "Primary Receiving Dock");
        po.setBillingAddress(req.billingAddress() != null ? req.billingAddress() : "Accounts Payable");
        po.setPromisedDeliveryDate(req.promisedDeliveryDate() != null ? req.promisedDeliveryDate() : LocalDate.now().plusDays(14));
        po.setTaxAmount(req.taxAmount() != null ? req.taxAmount() : BigDecimal.ZERO);
        po.setShippingAmount(req.shippingAmount() != null ? req.shippingAmount() : BigDecimal.ZERO);

        int lineNum = 1;
        for (PoLineInput lineInput : req.lines()) {
            PurchaseOrderLine line = new PurchaseOrderLine(
                    po,
                    lineNum++,
                    lineInput.description(),
                    lineInput.quantity(),
                    lineInput.unitOfMeasure() != null ? lineInput.unitOfMeasure() : "UNIT",
                    lineInput.unitPrice()
            );
            line.setCategoryId(lineInput.categoryId());
            po.getLines().add(line);
        }

        po.recalculateTotals();
        PurchaseOrder saved = poRepository.save(po);
        recordRevisionSnapshot(saved, "Initial standalone PO creation", user);

        auditService.recordEvent(
                orgId,
                "PO_CREATED_STANDALONE",
                user.getId(),
                user.getEmail(),
                "ADMINISTRATOR",
                "PURCHASE_ORDER",
                saved.getId().toString(),
                "CREATE",
                "SUCCESS",
                "Standalone PO " + saved.getPoNumber() + " created for " + vendor.getLegalName(),
                "{\"poNumber\":\"" + saved.getPoNumber() + "\",\"totalAmount\":" + saved.getTotalAmount() + "}"
        );

        return toDetailResponse(saved);
    }

    // FR-PO-005: Submit PO for Approval
    @Transactional
    public PurchaseOrderDetailResponse submitForApproval(UUID orgId, UUID poId, UUID assignedApproverId, User user) {
        PurchaseOrder po = getPoOrThrow(poId, orgId);

        if (po.getStatus() != PoStatus.DRAFT && po.getStatus() != PoStatus.PENDING_APPROVAL) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only DRAFT or PENDING_APPROVAL purchase orders can be submitted for approval");
        }

        po.setStatus(PoStatus.PENDING_APPROVAL);
        if (assignedApproverId != null) {
            po.setAssignedApproverId(assignedApproverId);
        }
        PurchaseOrder saved = poRepository.save(po);

        if (notificationService != null) {
            if (saved.getAssignedApproverId() != null) {
                notificationService.sendInAppNotificationIdempotent(
                        orgId,
                        saved.getAssignedApproverId(),
                        "PO Approval Required: " + saved.getPoNumber(),
                        "Purchase order " + saved.getPoNumber() + " has been submitted for your approval.",
                        "PO_APPROVAL_REQUIRED",
                        "PURCHASE_ORDER",
                        saved.getId().toString()
                );
            } else if (userRepository != null) {
                for (User approver : userRepository.findByOrganizationIdAndRolesContainingAndStatus(orgId, Role.APPROVER, "ACTIVE")) {
                    if (!approver.getId().equals(user.getId())) {
                        notificationService.sendInAppNotificationIdempotent(
                                orgId,
                                approver.getId(),
                                "PO Approval Required: " + saved.getPoNumber(),
                                "Purchase order " + saved.getPoNumber() + " has been submitted for approval.",
                                "PO_APPROVAL_REQUIRED",
                                "PURCHASE_ORDER",
                                saved.getId().toString()
                        );
                    }
                }
            }
        }

        auditService.recordEvent(
                orgId,
                "PO_SUBMITTED_FOR_APPROVAL",
                user.getId(),
                user.getEmail(),
                user.getRoles().contains(Role.ADMINISTRATOR) ? "ADMINISTRATOR" : "REQUESTER",
                "PURCHASE_ORDER",
                saved.getId().toString(),
                "SUBMIT_APPROVAL",
                "SUCCESS",
                "PO " + saved.getPoNumber() + " submitted for approval",
                "{\"assignedApproverId\":\"" + po.getAssignedApproverId() + "\"}"
        );

        return toDetailResponse(saved);
    }

    // FR-PO-005: Approve PO
    @Transactional
    public PurchaseOrderDetailResponse approvePo(UUID orgId, UUID poId, User user) {
        if (!user.getRoles().contains(Role.APPROVER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only designated approvers with APPROVER role can approve purchase orders; administrators cannot approve");
        }

        PurchaseOrder po = getPoOrThrow(poId, orgId);

        if (user.getId().equals(po.getCreatedBy())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Requesters cannot self-approve their own purchase orders");
        }

        if (po.getAssignedApproverId() != null && !po.getAssignedApproverId().equals(user.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: Purchase order is assigned to another approver");
        }

        if (po.getStatus() != PoStatus.PENDING_APPROVAL) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only PENDING_APPROVAL purchase orders can be approved");
        }

        po.setStatus(PoStatus.APPROVED);
        po.setApprovedAt(Instant.now());
        po.setApprovedBy(user.getId());
        PurchaseOrder saved = poRepository.save(po);

        if (notificationService != null) {
            if (saved.getCreatedBy() != null && !saved.getCreatedBy().equals(user.getId())) {
                notificationService.sendInAppNotificationIdempotent(
                        orgId,
                        saved.getCreatedBy(),
                        "PO Approved: " + saved.getPoNumber(),
                        "Purchase order " + saved.getPoNumber() + " has been approved and is ready for issuance.",
                        "PO_APPROVED",
                        "PURCHASE_ORDER",
                        saved.getId().toString()
                );
            }
            if (userRepository != null) {
                for (User admin : userRepository.findByOrganizationIdAndRolesContainingAndStatus(orgId, Role.ADMINISTRATOR, "ACTIVE")) {
                    if (!admin.getId().equals(user.getId())) {
                        notificationService.sendInAppNotificationIdempotent(
                                orgId,
                                admin.getId(),
                                "PO Ready to Issue: " + saved.getPoNumber(),
                                "Purchase order " + saved.getPoNumber() + " has been approved and is ready to issue.",
                                "PO_APPROVED",
                                "PURCHASE_ORDER",
                                saved.getId().toString()
                        );
                    }
                }
            }
        }

        auditService.recordEvent(
                orgId,
                "PO_APPROVED",
                user.getId(),
                user.getEmail(),
                "APPROVER",
                "PURCHASE_ORDER",
                saved.getId().toString(),
                "APPROVE",
                "SUCCESS",
                "Purchase order " + saved.getPoNumber() + " approved by " + user.getEmail(),
                "{\"approvedBy\":\"" + user.getEmail() + "\",\"approverId\":\"" + user.getId() + "\"}"
        );

        return toDetailResponse(saved);
    }

    // FR-PO-008: Controlled status update
    @Transactional
    public PurchaseOrderDetailResponse updatePoStatus(UUID orgId, UUID poId, PoStatus newStatus, User user) {
        enforceAdmin(user);
        PurchaseOrder po = getPoOrThrow(poId, orgId);
        po.setStatus(newStatus);
        po.setUpdatedAt(Instant.now());
        PurchaseOrder saved = poRepository.save(po);
        return toDetailResponse(saved);
    }

    // FR-PO-006: Issue PO (Dispatches to vendor)
    @Transactional
    public PurchaseOrderDetailResponse issuePo(UUID orgId, UUID poId, User user) {
        enforceAdmin(user);
        PurchaseOrder po = getPoOrThrow(poId, orgId);

        if (po.getStatus() != PoStatus.APPROVED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Purchase Order must be APPROVED before issuance");
        }

        po.setStatus(PoStatus.ISSUED);
        po.setIssuedAt(Instant.now());
        PurchaseOrder saved = poRepository.save(po);

        if (notificationService != null && saved.getVendor() != null) {
            for (VendorUser vu : vendorUserRepository.findByVendorId(saved.getVendor().getId())) {
                notificationService.sendInAppNotificationIdempotent(
                        orgId,
                        vu.getUserId(),
                        "Purchase Order Issued: " + saved.getPoNumber(),
                        "Purchase order " + saved.getPoNumber() + " has been issued and is awaiting acknowledgement.",
                        "PO_ISSUED",
                        "PURCHASE_ORDER",
                        saved.getId().toString()
                );
            }
        }

        auditService.recordEvent(
                orgId,
                "PO_ISSUED",
                user.getId(),
                user.getEmail(),
                "ADMINISTRATOR",
                "PURCHASE_ORDER",
                saved.getId().toString(),
                "ISSUE",
                "SUCCESS",
                "Purchase order " + saved.getPoNumber() + " issued to vendor " + saved.getVendor().getLegalName(),
                "{\"issuedTo\":\"" + saved.getVendor().getPrimaryContactEmail() + "\"}"
        );

        if (notificationService != null && saved.getVendor() != null) {
            vendorUserRepository.findByVendorId(saved.getVendor().getId()).forEach(vu ->
                    notificationService.sendInAppNotification(
                            orgId,
                            vu.getUserId(),
                            "Purchase Order Issued",
                            "Purchase order " + saved.getPoNumber() + " has been issued for acknowledgement.",
                            "PO_ISSUED",
                            "PURCHASE_ORDER",
                            saved.getId().toString()
                    )
            );
        }

        return toDetailResponse(saved);
    }

    // FR-PO-007: Vendor Acknowledgement
    @Transactional
    public PurchaseOrderDetailResponse acknowledgePo(UUID poId, VendorAcknowledgeRequest req, User user) {
        enforceVendorUser(user);
        UUID vendorId = getVendorIdForUser(user.getId());

        PurchaseOrder po = poRepository.findById(poId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Purchase order not found: " + poId));

        if (!po.getVendor().getId().equals(vendorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: You do not own this purchase order");
        }

        if (po.getStatus() != PoStatus.ISSUED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only ISSUED purchase orders can be acknowledged");
        }

        po.setStatus(PoStatus.ACKNOWLEDGED);
        po.setVendorAcknowledgementRef(req.acknowledgementRef());
        po.setVendorAcknowledgedAt(Instant.now());
        if (req.promisedDeliveryDate() != null) {
            po.setPromisedDeliveryDate(req.promisedDeliveryDate());
        }

        PurchaseOrder saved = poRepository.save(po);

        auditService.recordEvent(
                po.getOrgId(),
                "PO_ACKNOWLEDGED_BY_VENDOR",
                user.getId(),
                user.getEmail(),
                "VENDOR_USER",
                "PURCHASE_ORDER",
                saved.getId().toString(),
                "ACKNOWLEDGE",
                "SUCCESS",
                "PO " + saved.getPoNumber() + " acknowledged by vendor with ref: " + req.acknowledgementRef(),
                "{\"ref\":\"" + req.acknowledgementRef() + "\"}"
        );

        return toDetailResponse(saved);
    }

    // FR-PO-009: Controlled Material Revisions & Change Orders
    @Transactional
    public PurchaseOrderDetailResponse updatePo(UUID orgId, UUID poId, UpdatePoRequest req, User user) {
        enforceAdmin(user);
        PurchaseOrder po = getPoOrThrow(poId, orgId);

        if (po.getStatus() == PoStatus.COMPLETED || po.getStatus() == PoStatus.CANCELLED || po.getStatus() == PoStatus.CLOSED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Terminal purchase orders cannot be modified");
        }

        if (req.shippingAddress() != null) po.setShippingAddress(req.shippingAddress());
        if (req.billingAddress() != null) po.setBillingAddress(req.billingAddress());
        if (req.deliveryTerms() != null) po.setDeliveryTerms(req.deliveryTerms());
        if (req.promisedDeliveryDate() != null) po.setPromisedDeliveryDate(req.promisedDeliveryDate());
        if (req.taxAmount() != null) po.setTaxAmount(req.taxAmount());
        if (req.shippingAmount() != null) po.setShippingAmount(req.shippingAmount());

        if (req.lines() != null && !req.lines().isEmpty()) {
            po.getLines().clear();
            int lineNum = 1;
            for (PoLineInput lineInput : req.lines()) {
                PurchaseOrderLine line = new PurchaseOrderLine(
                        po,
                        lineNum++,
                        lineInput.description(),
                        lineInput.quantity(),
                        lineInput.unitOfMeasure() != null ? lineInput.unitOfMeasure() : "UNIT",
                        lineInput.unitPrice()
                );
                line.setCategoryId(lineInput.categoryId());
                po.getLines().add(line);
            }
        }

        po.recalculateTotals();

        // Increment revision if PO was already approved, issued or acknowledged
        if (po.getStatus() == PoStatus.ISSUED || po.getStatus() == PoStatus.ACKNOWLEDGED || po.getStatus() == PoStatus.APPROVED) {
            po.setRevision(po.getRevision() + 1);
            po.setStatus(PoStatus.PENDING_APPROVAL);
            po.setApprovedAt(null);
            po.setApprovedBy(null);
            recordRevisionSnapshot(po, req.revisionReason() != null ? req.revisionReason() : "Material change order", user);
        }

        PurchaseOrder saved = poRepository.save(po);

        auditService.recordEvent(
                orgId,
                "PO_REVISED",
                user.getId(),
                user.getEmail(),
                "ADMINISTRATOR",
                "PURCHASE_ORDER",
                saved.getId().toString(),
                "UPDATE",
                "SUCCESS",
                "Purchase order " + saved.getPoNumber() + " revised to revision " + saved.getRevision(),
                "{\"revision\":" + saved.getRevision() + ",\"totalAmount\":" + saved.getTotalAmount() + "}"
        );

        return toDetailResponse(saved);
    }

    // FR-PO-010: Cancellation After Issue
    @Transactional
    public PurchaseOrderDetailResponse cancelPo(UUID orgId, UUID poId, CancelPoRequest req, User user) {
        enforceAdmin(user);
        PurchaseOrder po = getPoOrThrow(poId, orgId);

        if (po.getStatus() == PoStatus.COMPLETED || po.getStatus() == PoStatus.CLOSED || po.getStatus() == PoStatus.CANCELLED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Purchase order is already in a terminal status: " + po.getStatus());
        }

        po.setStatus(PoStatus.CANCELLED);
        po.setCancellationReason(req.reason());
        po.setCancelledAt(Instant.now());

        PurchaseOrder saved = poRepository.save(po);

        auditService.recordEvent(
                orgId,
                "PO_CANCELLED",
                user.getId(),
                user.getEmail(),
                "ADMINISTRATOR",
                "PURCHASE_ORDER",
                saved.getId().toString(),
                "CANCEL",
                "SUCCESS",
                "Purchase order " + saved.getPoNumber() + " cancelled: " + req.reason(),
                "{\"reason\":\"" + req.reason() + "\"}"
        );

        return toDetailResponse(saved);
    }

    // Get PO by ID (Role-scoped)
    @Transactional(readOnly = true)
    public PurchaseOrderDetailResponse getPoById(UUID orgId, UUID poId, User user) {
        if (user.getRoles().contains(Role.VENDOR_USER)) {
            UUID vendorId = getVendorIdForUser(user.getId());
            PurchaseOrder po = poRepository.findById(poId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Purchase order not found: " + poId));
            if (!po.getVendor().getId().equals(vendorId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: You do not own this purchase order");
            }
            return toDetailResponse(po);
        }

        PurchaseOrder po = getPoOrThrow(poId, orgId);
        return toDetailResponse(po);
    }

    // List POs (Role-scoped)
    @Transactional(readOnly = true)
    public List<PurchaseOrderSummaryResponse> listPos(UUID orgId, PoStatus statusFilter, User user) {
        if (user.getRoles().contains(Role.VENDOR_USER)) {
            UUID vendorId = getVendorIdForUser(user.getId());
            return poRepository.findByVendorIdOrderByCreatedAtDesc(vendorId).stream()
                    .filter(po -> po.getStatus() != PoStatus.DRAFT && po.getStatus() != PoStatus.PENDING_APPROVAL)
                    .map(this::toSummaryResponse)
                    .toList();
        }

        List<PurchaseOrder> list;
        if (statusFilter != null) {
            list = poRepository.findByOrgIdAndStatusOrderByCreatedAtDesc(orgId, statusFilter);
        } else {
            list = poRepository.findByOrgIdOrderByCreatedAtDesc(orgId);
        }

        return list.stream().map(this::toSummaryResponse).toList();
    }

    // FR-PO-011: Printable Purchase Order Document & HTML Rendering
    @Transactional(readOnly = true)
    public PrintablePoResponse generatePrintablePo(UUID orgId, UUID poId, User user) {
        PurchaseOrderDetailResponse detail = getPoById(orgId, poId, user);
        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Organization not found"));

        String html = renderPoHtml(detail, org);
        return new PrintablePoResponse(detail, org.getName(), org.getTaxId(), html);
    }

    private String escape(Object obj) {
        if (obj == null) return "";
        return org.springframework.web.util.HtmlUtils.htmlEscape(obj.toString());
    }

    private String renderPoHtml(PurchaseOrderDetailResponse po, Organization org) {
        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html><head><meta charset='utf-8'><title>Purchase Order ")
                .append(escape(po.poNumber())).append("</title>")
                .append("<style>")
                .append("body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color: #1E231B; margin: 40px; }")
                .append(".header { display: flex; justify-content: space-between; border-bottom: 2px solid #285A48; padding-bottom: 20px; }")
                .append(".title { font-size: 28px; font-weight: bold; color: #285A48; margin: 0; }")
                .append(".meta-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 20px; margin: 30px 0; }")
                .append(".meta-block { background: #FAF9F6; padding: 15px; border-radius: 8px; border: 1px solid #E8E5DF; }")
                .append("table { width: 100%; border-collapse: collapse; margin: 25px 0; }")
                .append("th { background: #285A48; color: white; padding: 10px; text-align: left; }")
                .append("td { padding: 10px; border-bottom: 1px solid #E8E5DF; }")
                .append(".text-right { text-align: right; }")
                .append(".totals { width: 300px; margin-left: auto; margin-top: 20px; }")
                .append(".footer { margin-top: 40px; font-size: 12px; color: #565C52; border-top: 1px solid #E8E5DF; padding-top: 15px; }")
                .append("</style></head><body>");

        sb.append("<div class='header'><div>")
                .append("<h1 class='title'>PURCHASE ORDER</h1>")
                .append("<div><strong>").append(escape(org.getName())).append("</strong></div>")
                .append("<div>Tax ID: ").append(escape(org.getTaxId())).append("</div>")
                .append("</div><div style='text-align: right;'>")
                .append("<div style='font-size: 20px; font-weight: bold;'>").append(escape(po.poNumber())).append("</div>")
                .append("<div>Date: ").append(escape(po.createdAt())).append("</div>")
                .append("<div>Status: <strong>").append(escape(po.status())).append("</strong></div>")
                .append("<div>Revision: ").append(po.revision()).append("</div>")
                .append("</div></div>");

        sb.append("<div class='meta-grid'><div class='meta-block'>")
                .append("<strong>VENDOR / SUPPLIER:</strong><br>")
                .append("<strong>").append(escape(po.vendorName())).append("</strong><br>")
                .append("Tax ID: ").append(escape(po.vendorTaxId())).append("<br>")
                .append("Email: ").append(escape(po.vendorContactEmail())).append("<br>")
                .append("Payment Terms: ").append(escape(po.paymentTerms())).append("<br>")
                .append("</div><div class='meta-block'>")
                .append("<strong>SHIPPING & DELIVERY:</strong><br>")
                .append("Ship To: ").append(escape(po.shippingAddress())).append("<br>")
                .append("Promised Delivery Date: ").append(escape(po.promisedDeliveryDate())).append("<br>")
                .append("Delivery Terms: ").append(escape(po.deliveryTerms())).append("<br>")
                .append("</div></div>");

        sb.append("<table><thead><tr>")
                .append("<th>#</th><th>Description</th><th class='text-right'>Qty</th><th>Unit</th><th class='text-right'>Unit Price</th><th class='text-right'>Line Total</th>")
                .append("</tr></thead><tbody>");

        for (PurchaseOrderLineResponse l : po.lines()) {
            sb.append("<tr>")
                    .append("<td>").append(l.lineNumber()).append("</td>")
                    .append("<td>").append(escape(l.description())).append("</td>")
                    .append("<td class='text-right'>").append(l.quantity()).append("</td>")
                    .append("<td>").append(escape(l.unitOfMeasure())).append("</td>")
                    .append("<td class='text-right'>$").append(l.unitPrice()).append("</td>")
                    .append("<td class='text-right'>$").append(l.lineTotal()).append("</td>")
                    .append("</tr>");
        }
        sb.append("</tbody></table>");

        sb.append("<div class='totals'>")
                .append("<div style='display: flex; justify-content: space-between;'><span>Subtotal:</span><span>$").append(po.subtotal()).append("</span></div>")
                .append("<div style='display: flex; justify-content: space-between;'><span>Tax:</span><span>$").append(po.taxAmount()).append("</span></div>")
                .append("<div style='display: flex; justify-content: space-between;'><span>Shipping:</span><span>$").append(po.shippingAmount()).append("</span></div>")
                .append("<div style='display: flex; justify-content: space-between; font-weight: bold; font-size: 16px; margin-top: 8px; border-top: 1px solid #1E231B; padding-top: 4px;'><span>Total Order Value:</span><span>$").append(po.totalAmount()).append(" ").append(escape(po.currency())).append("</span></div>")
                .append("</div>");

        sb.append("<div class='footer'>")
                .append("Authorized digital procurement document generated by ProcureX Enterprise. All transactions are forensically recorded in immutable audit logs.")
                .append("</div></body></html>");

        return sb.toString();
    }

    private void recordRevisionSnapshot(PurchaseOrder po, String reason, User user) {
        try {
            Map<String, Object> map = new HashMap<>();
            map.put("poNumber", po.getPoNumber());
            map.put("revision", po.getRevision());
            map.put("status", po.getStatus().name());
            map.put("subtotal", po.getSubtotal());
            map.put("taxAmount", po.getTaxAmount());
            map.put("shippingAmount", po.getShippingAmount());
            map.put("totalAmount", po.getTotalAmount());
            map.put("currency", po.getCurrency());
            map.put("shippingAddress", po.getShippingAddress());
            map.put("billingAddress", po.getBillingAddress());
            map.put("promisedDeliveryDate", po.getPromisedDeliveryDate());

            List<Map<String, Object>> lineMaps = po.getLines().stream().map(l -> {
                Map<String, Object> lm = new HashMap<>();
                lm.put("lineNumber", l.getLineNumber());
                lm.put("description", l.getDescription());
                lm.put("quantity", l.getQuantity());
                lm.put("unitPrice", l.getUnitPrice());
                lm.put("lineTotal", l.getLineTotal());
                return lm;
            }).toList();
            map.put("lines", lineMaps);

            String json = objectMapper.writeValueAsString(map);
            PurchaseOrderRevision rev = new PurchaseOrderRevision(po, po.getRevision(), json, reason, user);
            poRevisionRepository.save(rev);
            po.getRevisions().add(0, rev);
        } catch (Exception e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to record PO revision snapshot: " + e.getMessage());
        }
    }

    private PurchaseOrder getPoOrThrow(UUID id, UUID orgId) {
        return poRepository.findByIdAndOrgId(id, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Purchase order not found: " + id));
    }

    private void enforceAdmin(User user) {
        if (!user.getRoles().contains(Role.ADMINISTRATOR)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only administrators can perform this action");
        }
    }

    private void enforceVendorUser(User user) {
        if (!user.getRoles().contains(Role.VENDOR_USER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only vendor users can acknowledge purchase orders");
        }
    }

    private UUID getVendorIdForUser(UUID userId) {
        return vendorUserRepository.findFirstByUserId(userId)
                .map(VendorUser::getVendorId)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "User is not associated with any vendor organization"));
    }

    private PurchaseOrderDetailResponse toDetailResponse(PurchaseOrder po) {
        List<PurchaseOrderLineResponse> lineDtos = po.getLines().stream()
                .map(l -> new PurchaseOrderLineResponse(
                        l.getId(),
                        l.getLineNumber(),
                        l.getCategoryId(),
                        l.getDescription(),
                        l.getQuantity(),
                        l.getUnitOfMeasure(),
                        l.getUnitPrice(),
                        l.getLineTotal(),
                        l.getReceivedQuantity()
                ))
                .toList();

        List<PurchaseOrderRevisionResponse> revisionDtos = po.getRevisions().stream()
                .map(r -> new PurchaseOrderRevisionResponse(
                        r.getId(),
                        r.getRevisionNumber(),
                        r.getRevisionReason(),
                        r.getCreatedBy().getFirstName() + " " + r.getCreatedBy().getLastName(),
                        r.getCreatedAt()
                ))
                .toList();

        return new PurchaseOrderDetailResponse(
                po.getId(),
                po.getOrgId(),
                po.getPoNumber(),
                po.getRfq() != null ? po.getRfq().getId() : null,
                po.getRfq() != null ? po.getRfq().getRfqNumber() : null,
                po.getQuotation() != null ? po.getQuotation().getId() : null,
                po.getRequisitionId(),
                po.getVendor().getId(),
                po.getVendor().getLegalName(),
                po.getVendor().getTaxId(),
                po.getVendor().getPrimaryContactEmail(),
                po.getStatus(),
                po.getCurrency(),
                po.getSubtotal(),
                po.getTaxAmount(),
                po.getShippingAmount(),
                po.getTotalAmount(),
                po.getPaymentTerms(),
                po.getDeliveryTerms(),
                po.getShippingAddress(),
                po.getBillingAddress(),
                po.getPromisedDeliveryDate(),
                po.getVendorAcknowledgementRef(),
                po.getVendorAcknowledgedAt(),
                po.getIssuedAt(),
                po.getApprovedAt(),
                po.getCancelledAt(),
                po.getCancellationReason(),
                po.getRevision(),
                po.getCreatedAt(),
                po.getUpdatedAt(),
                lineDtos,
                revisionDtos
        );
    }

    private PurchaseOrderSummaryResponse toSummaryResponse(PurchaseOrder po) {
        return new PurchaseOrderSummaryResponse(
                po.getId(),
                po.getPoNumber(),
                po.getVendor().getId(),
                po.getVendor().getLegalName(),
                po.getStatus(),
                po.getCurrency(),
                po.getTotalAmount(),
                po.getRevision(),
                po.getIssuedAt(),
                po.getPromisedDeliveryDate(),
                po.getCreatedAt()
        );
    }
}
