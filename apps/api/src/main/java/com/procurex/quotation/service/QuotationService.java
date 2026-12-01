package com.procurex.quotation.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.UserRepository;
import com.procurex.notification.service.NotificationService;
import com.procurex.organization.service.NumberingSequenceService;
import com.procurex.quotation.domain.*;
import com.procurex.quotation.dto.QuotationDtos.*;
import com.procurex.quotation.repository.QuotationLineRepository;
import com.procurex.quotation.repository.QuotationRepository;
import com.procurex.quotation.repository.QuotationVersionRepository;
import com.procurex.sourcing.domain.Rfq;
import com.procurex.sourcing.domain.RfqLine;
import com.procurex.sourcing.domain.RfqStatus;
import com.procurex.sourcing.repository.RfqLineRepository;
import com.procurex.sourcing.repository.RfqRepository;
import com.procurex.sourcing.repository.RfqVendorInvitationRepository;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.domain.VendorUser;
import com.procurex.vendor.repository.VendorRepository;
import com.procurex.vendor.repository.VendorUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
public class QuotationService {

    private final QuotationRepository quotationRepository;
    private final QuotationLineRepository quotationLineRepository;
    private final QuotationVersionRepository quotationVersionRepository;
    private final RfqRepository rfqRepository;
    private final RfqLineRepository rfqLineRepository;
    private final RfqVendorInvitationRepository invitationRepository;
    private final VendorRepository vendorRepository;
    private final VendorUserRepository vendorUserRepository;
    private final NumberingSequenceService numberingSequenceService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    @org.springframework.beans.factory.annotation.Autowired
    public QuotationService(
            QuotationRepository quotationRepository,
            QuotationLineRepository quotationLineRepository,
            QuotationVersionRepository quotationVersionRepository,
            RfqRepository rfqRepository,
            RfqLineRepository rfqLineRepository,
            RfqVendorInvitationRepository invitationRepository,
            VendorRepository vendorRepository,
            VendorUserRepository vendorUserRepository,
            NumberingSequenceService numberingSequenceService,
            AuditService auditService,
            ObjectMapper objectMapper,
            UserRepository userRepository,
            NotificationService notificationService
    ) {
        this.quotationRepository = quotationRepository;
        this.quotationLineRepository = quotationLineRepository;
        this.quotationVersionRepository = quotationVersionRepository;
        this.rfqRepository = rfqRepository;
        this.rfqLineRepository = rfqLineRepository;
        this.invitationRepository = invitationRepository;
        this.vendorRepository = vendorRepository;
        this.vendorUserRepository = vendorUserRepository;
        this.numberingSequenceService = numberingSequenceService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
    }

    public QuotationService(
            QuotationRepository quotationRepository,
            QuotationLineRepository quotationLineRepository,
            QuotationVersionRepository quotationVersionRepository,
            RfqRepository rfqRepository,
            RfqLineRepository rfqLineRepository,
            RfqVendorInvitationRepository invitationRepository,
            VendorRepository vendorRepository,
            VendorUserRepository vendorUserRepository,
            NumberingSequenceService numberingSequenceService,
            AuditService auditService,
            ObjectMapper objectMapper
    ) {
        this(quotationRepository, quotationLineRepository, quotationVersionRepository,
                rfqRepository, rfqLineRepository, invitationRepository, vendorRepository,
                vendorUserRepository, numberingSequenceService, auditService, objectMapper,
                null, null);
    }

    // FR-QUO-001 & FR-QUO-008: Create Draft Quotation (Vendor Users Only)
    @Transactional
    public QuotationResponse createDraft(User user, CreateQuotationRequest req) {
        enforceVendorUser(user);

        UUID vendorId = getVendorIdForUser(user.getId());
        Vendor vendor = vendorRepository.findById(vendorId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor not found"));

        Rfq rfq = rfqRepository.findById(req.rfqId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RFQ not found: " + req.rfqId()));

        if (rfq.getStatus() != RfqStatus.OPEN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Quotations can only be created against OPEN RFQs");
        }

        // FR-QUO-001: Restricted to invited vendors
        boolean invited = invitationRepository.existsByRfqIdAndVendorId(rfq.getId(), vendorId);
        if (!invited) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Vendor is not invited to participate in this RFQ");
        }

        // FR-QUO-001: Unique active quotation per vendor per RFQ
        if (quotationRepository.existsByRfqIdAndVendorId(rfq.getId(), vendorId)) {
            throw new ApiException(HttpStatus.CONFLICT, "A quotation already exists for this vendor and RFQ");
        }

        String quotationNumber = numberingSequenceService.nextFormattedNumber(rfq.getOrgId(), "QUOTATION");
        Quotation quotation = new Quotation(rfq, vendor, quotationNumber, req.currency() != null ? req.currency() : rfq.getCurrency(), user.getId());
        quotation.setValidUntil(req.validUntil());
        quotation.setLeadTimeDays(req.leadTimeDays());
        quotation.setPaymentTerms(req.paymentTerms());
        quotation.setWarrantyTerms(req.warrantyTerms());
        quotation.setSubmissionNotes(req.submissionNotes());
        quotation.setTaxAmount(req.taxAmount() != null ? req.taxAmount() : BigDecimal.ZERO);
        quotation.setShippingAmount(req.shippingAmount() != null ? req.shippingAmount() : BigDecimal.ZERO);

        // FR-QUO-002: Line items corresponding to RFQ lines
        for (QuotationLineInput lineInput : req.lines()) {
            RfqLine rfqLine = rfqLineRepository.findById(lineInput.rfqLineId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Invalid RFQ line ID: " + lineInput.rfqLineId()));
            if (!rfqLine.getRfq().getId().equals(rfq.getId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "RFQ line does not belong to RFQ: " + lineInput.rfqLineId());
            }

            QuotationLine line = new QuotationLine(quotation, rfqLine, lineInput.unitPrice(), lineInput.quantity());
            line.setLeadTimeDays(lineInput.leadTimeDays());
            line.setPartNumber(lineInput.partNumber());
            line.setManufacturer(lineInput.manufacturer());
            line.setNotes(lineInput.notes());
            quotation.getLines().add(line);
        }

        // FR-QUO-003: Commercial calculations
        quotation.recalculateTotals();

        Quotation saved = quotationRepository.save(quotation);
        recordSnapshot(saved);

        auditService.recordEvent(
                rfq.getOrgId(),
                "QUOTATION_DRAFT_CREATED",
                user.getId(),
                user.getEmail(),
                "VENDOR_USER",
                "QUOTATION",
                saved.getId().toString(),
                "CREATE",
                "SUCCESS",
                "Draft quotation " + saved.getQuotationNumber() + " created for RFQ " + rfq.getRfqNumber(),
                "{\"quotationNumber\":\"" + saved.getQuotationNumber() + "\",\"rfqId\":\"" + rfq.getId() + "\"}"
        );

        return toFullResponse(saved);
    }

    // FR-QUO-004 & FR-QUO-008: Update Draft Quotation
    @Transactional
    public QuotationResponse updateDraft(UUID quotationId, User user, UpdateQuotationRequest req) {
        enforceVendorUser(user);
        UUID vendorId = getVendorIdForUser(user.getId());

        Quotation quotation = quotationRepository.findById(quotationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quotation not found: " + quotationId));

        if (!quotation.getVendor().getId().equals(vendorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorized to modify this quotation");
        }

        if (quotation.getStatus() != QuotationStatus.DRAFT) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Submitted or withdrawn quotations cannot be edited (frozen)");
        }

        if (quotation.getRfq().getStatus() != RfqStatus.OPEN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot update quotation: RFQ is no longer OPEN");
        }

        if (req.validUntil() != null) quotation.setValidUntil(req.validUntil());
        if (req.leadTimeDays() != null) quotation.setLeadTimeDays(req.leadTimeDays());
        if (req.paymentTerms() != null) quotation.setPaymentTerms(req.paymentTerms());
        if (req.warrantyTerms() != null) quotation.setWarrantyTerms(req.warrantyTerms());
        if (req.submissionNotes() != null) quotation.setSubmissionNotes(req.submissionNotes());
        if (req.taxAmount() != null) quotation.setTaxAmount(req.taxAmount());
        if (req.shippingAmount() != null) quotation.setShippingAmount(req.shippingAmount());

        if (req.lines() != null && !req.lines().isEmpty()) {
            quotation.getLines().clear();
            for (QuotationLineInput lineInput : req.lines()) {
                RfqLine rfqLine = rfqLineRepository.findById(lineInput.rfqLineId())
                        .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Invalid RFQ line ID: " + lineInput.rfqLineId()));
                QuotationLine line = new QuotationLine(quotation, rfqLine, lineInput.unitPrice(), lineInput.quantity());
                line.setLeadTimeDays(lineInput.leadTimeDays());
                line.setPartNumber(lineInput.partNumber());
                line.setManufacturer(lineInput.manufacturer());
                line.setNotes(lineInput.notes());
                quotation.getLines().add(line);
            }
        }

        quotation.recalculateTotals();
        quotation.setVersion(quotation.getVersion() + 1);

        Quotation saved = quotationRepository.save(quotation);
        recordSnapshot(saved);

        auditService.recordEvent(
                quotation.getRfq().getOrgId(),
                "QUOTATION_DRAFT_UPDATED",
                user.getId(),
                user.getEmail(),
                "VENDOR_USER",
                "QUOTATION",
                saved.getId().toString(),
                "UPDATE",
                "SUCCESS",
                "Quotation " + saved.getQuotationNumber() + " revised to version " + saved.getVersion(),
                "{\"version\":" + saved.getVersion() + "}"
        );

        return toFullResponse(saved);
    }

    // FR-QUO-005 & FR-QUO-009: Submit Quotation (Freezes content & checks late submission)
    @Transactional
    public QuotationResponse submitQuotation(UUID quotationId, User user) {
        enforceVendorUser(user);
        UUID vendorId = getVendorIdForUser(user.getId());

        Quotation quotation = quotationRepository.findById(quotationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quotation not found: " + quotationId));

        if (!quotation.getVendor().getId().equals(vendorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorized to submit this quotation");
        }

        if (quotation.getStatus() != QuotationStatus.DRAFT) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only DRAFT quotations can be submitted");
        }

        Instant now = Instant.now();
        Rfq rfq = quotation.getRfq();

        // FR-QUO-009: Late submission handling
        boolean isLate = now.isAfter(rfq.getResponseDeadline());
        if (isLate) {
            if (rfq.getStatus() == RfqStatus.CLOSED || rfq.getStatus() == RfqStatus.CANCELLED) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "RFQ response deadline has expired and RFQ is closed");
            }
            quotation.setLate(true);
        }

        quotation.setStatus(QuotationStatus.SUBMITTED);
        quotation.setSubmittedAt(now);
        quotation.recalculateTotals();

        Quotation saved = quotationRepository.save(quotation);
        recordSnapshot(saved);

        auditService.recordEvent(
                rfq.getOrgId(),
                "QUOTATION_SUBMITTED",
                user.getId(),
                user.getEmail(),
                "VENDOR_USER",
                "QUOTATION",
                saved.getId().toString(),
                "SUBMIT",
                "SUCCESS",
                "Quotation " + saved.getQuotationNumber() + " submitted" + (isLate ? " (LATE SUBMISSION)" : ""),
                "{\"isLate\":" + isLate + ",\"totalAmount\":" + saved.getTotalAmount() + "}"
        );

        if (notificationService != null && userRepository != null) {
            String vendorName = saved.getVendor() != null ? saved.getVendor().getLegalName() : "Vendor";
            List<User> admins = userRepository.findByOrganizationIdAndRolesContainingAndStatus(
                    rfq.getOrgId(), Role.ADMINISTRATOR, "ACTIVE");
            for (User admin : admins) {
                notificationService.sendInAppNotificationIdempotent(
                        rfq.getOrgId(),
                        admin.getId(),
                        "Quotation Submitted: " + saved.getQuotationNumber(),
                        vendorName + " submitted a quotation for " + rfq.getRfqNumber() + " (" + rfq.getTitle() + ").",
                        "QUOTATION_SUBMITTED",
                        "RFQ",
                        rfq.getId().toString()
                );
            }
        }

        return toFullResponse(saved);
    }

    // FR-QUO-007: Quotation Withdrawal with Reason
    @Transactional
    public QuotationResponse withdrawQuotation(UUID quotationId, User user, WithdrawQuotationRequest req) {
        enforceVendorUser(user);
        UUID vendorId = getVendorIdForUser(user.getId());

        Quotation quotation = quotationRepository.findById(quotationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quotation not found: " + quotationId));

        if (!quotation.getVendor().getId().equals(vendorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorized to withdraw this quotation");
        }

        if (quotation.getStatus() == QuotationStatus.WITHDRAWN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Quotation is already withdrawn");
        }

        if (quotation.getStatus() == QuotationStatus.AWARDED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot withdraw an awarded quotation");
        }

        quotation.setStatus(QuotationStatus.WITHDRAWN);
        quotation.setWithdrawalReason(req.reason());
        quotation.setWithdrawnAt(Instant.now());

        Quotation saved = quotationRepository.save(quotation);
        recordSnapshot(saved);

        auditService.recordEvent(
                quotation.getRfq().getOrgId(),
                "QUOTATION_WITHDRAWN",
                user.getId(),
                user.getEmail(),
                "VENDOR_USER",
                "QUOTATION",
                saved.getId().toString(),
                "WITHDRAW",
                "SUCCESS",
                "Quotation " + saved.getQuotationNumber() + " withdrawn: " + req.reason(),
                "{\"reason\":\"" + req.reason() + "\"}"
        );

        return toFullResponse(saved);
    }

    // FR-QUO-006: Sealed-Bid Isolation & Object-Level Access
    @Transactional(readOnly = true)
    public QuotationResponse getQuotationById(UUID quotationId, User user) {
        Quotation quotation = quotationRepository.findById(quotationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quotation not found: " + quotationId));

        if (user.getRoles().contains(Role.VENDOR_USER)) {
            UUID vendorId = getVendorIdForUser(user.getId());
            if (!quotation.getVendor().getId().equals(vendorId)) {
                // FR-QUO-006: Vendors can NEVER view peer quotations
                throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: Vendors may not view peer quotations");
            }
            return toFullResponse(quotation);
        }

        // Internal staff: check org tenant isolation
        if (!quotation.getRfq().getOrgId().equals(user.getOrganizationId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Quotation not found in organization");
        }

        // FR-QUO-006: Sealed bid isolation for internal staff before deadline
        boolean isSealed = quotation.getRfq().getStatus() == RfqStatus.OPEN
                && Instant.now().isBefore(quotation.getRfq().getResponseDeadline());

        if (isSealed) {
            return toSealedResponse(quotation);
        }

        return toFullResponse(quotation);
    }

    // List quotations for an RFQ (Role-scoped and Sealed-bid aware)
    @Transactional(readOnly = true)
    public List<QuotationSummaryResponse> listQuotationsForRfq(UUID rfqId, User user) {
        Rfq rfq = rfqRepository.findById(rfqId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RFQ not found: " + rfqId));

        if (user.getRoles().contains(Role.VENDOR_USER)) {
            UUID vendorId = getVendorIdForUser(user.getId());
            return quotationRepository.findByRfqIdAndVendorId(rfqId, vendorId).stream()
                    .map(this::toSummaryResponse)
                    .toList();
        }

        // Internal staff: check org tenant
        if (!rfq.getOrgId().equals(user.getOrganizationId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RFQ not found in organization");
        }

        boolean isSealed = rfq.getStatus() == RfqStatus.OPEN
                && Instant.now().isBefore(rfq.getResponseDeadline());

        return quotationRepository.findByRfqId(rfqId).stream()
                .map(q -> isSealed ? toSealedSummaryResponse(q) : toSummaryResponse(q))
                .toList();
    }

    // Vendor self-service list of own quotations
    @Transactional(readOnly = true)
    public List<QuotationSummaryResponse> listMyQuotations(User user) {
        enforceVendorUser(user);
        UUID vendorId = getVendorIdForUser(user.getId());
        return quotationRepository.findByVendorId(vendorId).stream()
                .map(this::toSummaryResponse)
                .toList();
    }

    // FR-QUO-003: Pre-submission totals calculation
    public CalculateTotalsResponse calculateTotals(CalculateTotalsRequest req) {
        BigDecimal subtotal = BigDecimal.ZERO;
        for (CalculateTotalsLine line : req.lines()) {
            if (line.unitPrice() != null && line.quantity() != null) {
                subtotal = subtotal.add(line.unitPrice().multiply(line.quantity()));
            }
        }
        BigDecimal tax = req.taxAmount() != null ? req.taxAmount() : BigDecimal.ZERO;
        BigDecimal shipping = req.shippingAmount() != null ? req.shippingAmount() : BigDecimal.ZERO;
        BigDecimal discount = req.discountAmount() != null ? req.discountAmount() : BigDecimal.ZERO;
        BigDecimal total = subtotal.add(tax).add(shipping).subtract(discount);
        if (total.compareTo(BigDecimal.ZERO) < 0) {
            total = BigDecimal.ZERO;
        }
        return new CalculateTotalsResponse(subtotal, tax, shipping, discount, total);
    }

    // FR-QUO-009: Late submission exception handling with authorized reason
    @Transactional
    public QuotationResponse submitLate(UUID quotationId, User user, LateSubmissionRequest req) {
        enforceVendorUser(user);
        UUID vendorId = getVendorIdForUser(user.getId());

        Quotation quotation = quotationRepository.findById(quotationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quotation not found: " + quotationId));

        if (!quotation.getVendor().getId().equals(vendorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorized to submit this quotation");
        }

        if (quotation.getStatus() != QuotationStatus.DRAFT) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only DRAFT quotations can be submitted");
        }

        quotation.setLate(true);
        quotation.setStatus(QuotationStatus.SUBMITTED);
        quotation.setSubmittedAt(Instant.now());
        quotation.recalculateTotals();

        Quotation saved = quotationRepository.save(quotation);
        recordSnapshot(saved);

        auditService.recordEvent(
                quotation.getRfq().getOrgId(),
                "QUOTATION_LATE_SUBMITTED",
                user.getId(),
                user.getEmail(),
                "VENDOR_USER",
                "QUOTATION",
                saved.getId().toString(),
                "SUBMIT_LATE",
                "SUCCESS",
                "Late quotation " + saved.getQuotationNumber() + " submitted with reason: " + req.reason(),
                "{\"isLate\":true,\"reason\":\"" + req.reason() + "\",\"authorizedBy\":\"" + req.authorizedBy() + "\"}"
        );

        return toFullResponse(saved);
    }

    // FR-QUO-010: Version retention history
    @Transactional(readOnly = true)
    public List<QuotationVersionResponse> getVersions(UUID quotationId, User user) {
        Quotation quotation = quotationRepository.findById(quotationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quotation not found: " + quotationId));

        if (user.getRoles().contains(Role.VENDOR_USER)) {
            UUID vendorId = getVendorIdForUser(user.getId());
            if (!quotation.getVendor().getId().equals(vendorId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: cannot view versions of another vendor's quotation");
            }
        }

        return quotationVersionRepository.findByQuotationIdOrderByVersionNumberDesc(quotationId).stream()
                .map(v -> new QuotationVersionResponse(v.getId(), quotation.getId(), v.getVersionNumber(), v.getSnapshotData(), v.getCreatedAt()))
                .toList();
    }

    // FR-QUO-010: Version Snapshot
    private void recordSnapshot(Quotation quotation) {
        try {
            Map<String, Object> map = new HashMap<>();
            map.put("quotationNumber", quotation.getQuotationNumber());
            map.put("version", quotation.getVersion());
            map.put("status", quotation.getStatus().name());
            map.put("subtotal", quotation.getSubtotal());
            map.put("taxAmount", quotation.getTaxAmount());
            map.put("shippingAmount", quotation.getShippingAmount());
            map.put("totalAmount", quotation.getTotalAmount());
            map.put("currency", quotation.getCurrency());
            map.put("leadTimeDays", quotation.getLeadTimeDays());
            map.put("isLate", quotation.isLate());
            map.put("timestamp", Instant.now().toString());

            List<Map<String, Object>> lineMaps = quotation.getLines().stream().map(l -> {
                Map<String, Object> lm = new HashMap<>();
                lm.put("rfqLineId", l.getRfqLine().getId());
                lm.put("unitPrice", l.getUnitPrice());
                lm.put("quantity", l.getQuantity());
                lm.put("lineTotal", l.getLineTotal());
                return lm;
            }).toList();
            map.put("lines", lineMaps);

            String json = objectMapper.writeValueAsString(map);
            QuotationVersion qv = new QuotationVersion(quotation, quotation.getVersion(), json);
            quotationVersionRepository.save(qv);
        } catch (Exception e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to persist immutable quotation version snapshot: " + e.getMessage());
        }
    }

    // FR-QUO-008: Staff Prohibited from Mutating Bids
    private void enforceVendorUser(User user) {
        if (!user.getRoles().contains(Role.VENDOR_USER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Internal procurement staff are strictly prohibited from creating or modifying quotations on behalf of vendors");
        }
    }

    private UUID getVendorIdForUser(UUID userId) {
        return vendorUserRepository.findFirstByUserId(userId)
                .map(VendorUser::getVendorId)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "User is not associated with any vendor organization"));
    }

    private QuotationResponse toFullResponse(Quotation q) {
        List<QuotationLineResponse> lineDtos = q.getLines().stream()
                .map(l -> new QuotationLineResponse(
                        l.getId(),
                        l.getRfqLine().getId(),
                        l.getRfqLine().getDescription(),
                        l.getUnitPrice(),
                        l.getQuantity(),
                        l.getLineTotal(),
                        l.getLeadTimeDays(),
                        l.getPartNumber(),
                        l.getManufacturer(),
                        l.getNotes()
                ))
                .toList();

        return new QuotationResponse(
                q.getId(),
                q.getRfq().getId(),
                q.getRfq().getRfqNumber(),
                q.getRfq().getTitle(),
                q.getVendor().getId(),
                q.getVendor().getLegalName(),
                q.getQuotationNumber(),
                q.getStatus(),
                q.getCurrency(),
                q.getSubtotal(),
                q.getTaxAmount(),
                q.getShippingAmount(),
                q.getTotalAmount(),
                q.getValidUntil(),
                q.getLeadTimeDays(),
                q.getPaymentTerms(),
                q.getWarrantyTerms(),
                q.getSubmissionNotes(),
                q.getWithdrawalReason(),
                q.getSubmittedAt(),
                q.getWithdrawnAt(),
                q.isLate(),
                q.getVersion(),
                q.getCreatedAt(),
                q.getUpdatedAt(),
                lineDtos
        );
    }

    // FR-QUO-006: Sealed response with pricing redacted
    private QuotationResponse toSealedResponse(Quotation q) {
        List<QuotationLineResponse> lineDtos = q.getLines().stream()
                .map(l -> new QuotationLineResponse(
                        l.getId(),
                        l.getRfqLine().getId(),
                        l.getRfqLine().getDescription(),
                        null, // REDACTED
                        l.getQuantity(),
                        null, // REDACTED
                        l.getLeadTimeDays(),
                        l.getPartNumber(),
                        l.getManufacturer(),
                        l.getNotes()
                ))
                .toList();

        return new QuotationResponse(
                q.getId(),
                q.getRfq().getId(),
                q.getRfq().getRfqNumber(),
                q.getRfq().getTitle(),
                q.getVendor().getId(),
                q.getVendor().getLegalName(),
                q.getQuotationNumber(),
                q.getStatus(),
                q.getCurrency(),
                null, // REDACTED
                null, // REDACTED
                null, // REDACTED
                null, // REDACTED
                q.getValidUntil(),
                q.getLeadTimeDays(),
                q.getPaymentTerms(),
                q.getWarrantyTerms(),
                q.getSubmissionNotes(),
                q.getWithdrawalReason(),
                q.getSubmittedAt(),
                q.getWithdrawnAt(),
                q.isLate(),
                q.getVersion(),
                q.getCreatedAt(),
                q.getUpdatedAt(),
                lineDtos
        );
    }

    private QuotationSummaryResponse toSummaryResponse(Quotation q) {
        return new QuotationSummaryResponse(
                q.getId(),
                q.getRfq().getId(),
                q.getRfq().getRfqNumber(),
                q.getRfq().getTitle(),
                q.getVendor().getId(),
                q.getVendor().getLegalName(),
                q.getQuotationNumber(),
                q.getStatus(),
                q.getCurrency(),
                q.getTotalAmount(),
                q.getSubmittedAt(),
                q.isLate(),
                q.getVersion()
        );
    }

    private QuotationSummaryResponse toSealedSummaryResponse(Quotation q) {
        return new QuotationSummaryResponse(
                q.getId(),
                q.getRfq().getId(),
                q.getRfq().getRfqNumber(),
                q.getRfq().getTitle(),
                q.getVendor().getId(),
                q.getVendor().getLegalName(),
                q.getQuotationNumber(),
                q.getStatus(),
                q.getCurrency(),
                null, // REDACTED for sealed bid
                q.getSubmittedAt(),
                q.isLate(),
                q.getVersion()
        );
    }
}
