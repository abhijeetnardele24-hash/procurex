package com.procurex.receipt.service;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.order.domain.PoStatus;
import com.procurex.order.domain.PurchaseOrder;
import com.procurex.order.domain.PurchaseOrderLine;
import com.procurex.order.repository.PurchaseOrderLineRepository;
import com.procurex.order.repository.PurchaseOrderRepository;
import com.procurex.organization.service.NumberingSequenceService;
import com.procurex.receipt.domain.Receipt;
import com.procurex.receipt.domain.ReceiptDiscrepancy;
import com.procurex.receipt.domain.ReceiptLine;
import com.procurex.receipt.dto.ReceiptDtos.*;
import com.procurex.receipt.repository.ReceiptDiscrepancyRepository;
import com.procurex.receipt.repository.ReceiptLineRepository;
import com.procurex.receipt.repository.ReceiptRepository;
import com.procurex.vendor.domain.VendorUser;
import com.procurex.vendor.repository.VendorUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ReceiptService {

    private final ReceiptRepository receiptRepository;
    private final ReceiptLineRepository receiptLineRepository;
    private final ReceiptDiscrepancyRepository discrepancyRepository;
    private final PurchaseOrderRepository poRepository;
    private final PurchaseOrderLineRepository poLineRepository;
    private final VendorUserRepository vendorUserRepository;
    private final NumberingSequenceService numberingSequenceService;
    private final AuditService auditService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.procurex.notification.service.NotificationService notificationService;

    public ReceiptService(
            ReceiptRepository receiptRepository,
            ReceiptLineRepository receiptLineRepository,
            ReceiptDiscrepancyRepository discrepancyRepository,
            PurchaseOrderRepository poRepository,
            PurchaseOrderLineRepository poLineRepository,
            VendorUserRepository vendorUserRepository,
            NumberingSequenceService numberingSequenceService,
            AuditService auditService
    ) {
        this.receiptRepository = receiptRepository;
        this.receiptLineRepository = receiptLineRepository;
        this.discrepancyRepository = discrepancyRepository;
        this.poRepository = poRepository;
        this.poLineRepository = poLineRepository;
        this.vendorUserRepository = vendorUserRepository;
        this.numberingSequenceService = numberingSequenceService;
        this.auditService = auditService;
    }

    // FR-REC-001, FR-REC-002, FR-REC-003, FR-REC-004, FR-REC-006: Create Goods/Service Receipt
    @Transactional
    public ReceiptResponse createReceipt(UUID orgId, CreateReceiptRequest req, User user) {
        enforceInternalStaff(user);

        PurchaseOrder po = poRepository.findByIdAndOrgId(req.poId(), orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Purchase order not found: " + req.poId()));

        if (po.getStatus() != PoStatus.ISSUED && po.getStatus() != PoStatus.ACKNOWLEDGED && po.getStatus() != PoStatus.PARTIALLY_RECEIVED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Receipts can only be recorded against ISSUED, ACKNOWLEDGED, or PARTIALLY_RECEIVED purchase orders");
        }

        String receiptNumber = numberingSequenceService.nextFormattedNumber(orgId, "RECEIPT");
        Receipt receipt = new Receipt(orgId, receiptNumber, po, user);
        receipt.setDeliveryNoteNumber(req.deliveryNoteNumber());
        receipt.setCarrierName(req.carrierName());
        receipt.setTrackingNumber(req.trackingNumber());
        receipt.setReceivedAt(req.receivedAt() != null ? req.receivedAt() : Instant.now());
        receipt.setNotes(req.notes());

        for (ReceiptLineInput lineInput : req.lines()) {
            PurchaseOrderLine poLine = poLineRepository.findById(lineInput.poLineId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Invalid PO line ID: " + lineInput.poLineId()));

            if (!poLine.getPurchaseOrder().getId().equals(po.getId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "PO line does not belong to specified PO");
            }

            // FR-REC-003: Cumulative accepted quantity cannot exceed ordered line quantity
            BigDecimal newCumulativeAccepted = poLine.getReceivedQuantity().add(lineInput.acceptedQuantity());
            if (newCumulativeAccepted.compareTo(poLine.getQuantity()) > 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Cumulative accepted quantity (" + newCumulativeAccepted + ") exceeds ordered quantity ("
                                + poLine.getQuantity() + ") for line item: " + poLine.getDescription());
            }

            ReceiptLine rLine = new ReceiptLine(receipt, poLine, lineInput.acceptedQuantity(), lineInput.rejectedQuantity());
            rLine.setNotes(lineInput.notes());
            receipt.getLines().add(rLine);

            // Update cumulative received quantity on PO line
            poLine.setReceivedQuantity(newCumulativeAccepted);
            poLineRepository.save(poLine);
        }

        // FR-REC-006: Discrepancy Logging
        if (req.discrepancies() != null) {
            for (ReceiptDiscrepancyInput dInput : req.discrepancies()) {
                PurchaseOrderLine poLine = poLineRepository.findById(dInput.poLineId())
                        .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Invalid PO line ID for discrepancy: " + dInput.poLineId()));

                ReceiptDiscrepancy disc = new ReceiptDiscrepancy(
                        receipt,
                        poLine,
                        dInput.discrepancyType(),
                        dInput.discrepantQuantity(),
                        dInput.description()
                );
                disc.setVendorNotified(true);
                receipt.getDiscrepancies().add(disc);
            }
        }

        Receipt saved = receiptRepository.save(receipt);

        // FR-REC-004 & FR-REC-005: Update PO status based on completion of all lines
        boolean allComplete = true;
        boolean anyReceived = false;

        for (PurchaseOrderLine pol : po.getLines()) {
            if (pol.getReceivedQuantity().compareTo(pol.getQuantity()) < 0) {
                allComplete = false;
            }
            if (pol.getReceivedQuantity().compareTo(BigDecimal.ZERO) > 0) {
                anyReceived = true;
            }
        }

        if (allComplete) {
            po.setStatus(PoStatus.COMPLETED);
        } else if (anyReceived) {
            po.setStatus(PoStatus.PARTIALLY_RECEIVED);
        }
        poRepository.save(po);

        auditService.recordEvent(
                orgId,
                "RECEIPT_RECORDED",
                user.getId(),
                user.getEmail(),
                user.getRoles().contains(Role.ADMINISTRATOR) ? "ADMINISTRATOR" : "REQUESTER",
                "RECEIPT",
                saved.getId().toString(),
                "CREATE",
                "SUCCESS",
                "Receipt " + saved.getReceiptNumber() + " recorded against PO " + po.getPoNumber(),
                "{\"poNumber\":\"" + po.getPoNumber() + "\",\"linesReceived\":" + saved.getLines().size() + ",\"status\":\"" + po.getStatus() + "\"}"
        );

        if (notificationService != null && po.getVendor() != null) {
            vendorUserRepository.findByVendorId(po.getVendor().getId()).forEach(vu ->
                    notificationService.sendInAppNotification(
                            orgId,
                            vu.getUserId(),
                            "Goods Receipt Recorded",
                            "Receipt " + saved.getReceiptNumber() + " recorded against PO " + po.getPoNumber() + " (" + po.getStatus() + ").",
                            "RECEIPT_RECORDED",
                            "RECEIPT",
                            saved.getId().toString()
                    )
            );
        }

        return toDetailResponse(saved);
    }

    // FR-REC-005: Short-Close PO
    @Transactional
    public void shortClosePo(UUID orgId, UUID poId, ShortClosePoRequest req, User user) {
        if (!user.getRoles().contains(Role.ADMINISTRATOR)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only administrators can short-close purchase orders");
        }

        PurchaseOrder po = poRepository.findByIdAndOrgId(poId, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Purchase order not found: " + poId));

        if (po.getStatus() != PoStatus.PARTIALLY_RECEIVED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only PARTIALLY_RECEIVED purchase orders can be short-closed");
        }

        po.setStatus(PoStatus.CLOSED);
        poRepository.save(po);

        auditService.recordEvent(
                orgId,
                "PO_SHORT_CLOSED",
                user.getId(),
                user.getEmail(),
                "ADMINISTRATOR",
                "PURCHASE_ORDER",
                po.getId().toString(),
                "SHORT_CLOSE",
                "SUCCESS",
                "PO " + po.getPoNumber() + " short-closed: " + req.reason(),
                "{\"reason\":\"" + req.reason() + "\"}"
        );
    }

    // Get Receipt by ID
    @Transactional(readOnly = true)
    public ReceiptResponse getReceiptById(UUID orgId, UUID receiptId, User user) {
        enforceInternalStaff(user);
        Receipt receipt = receiptRepository.findByIdAndOrgId(receiptId, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Receipt not found: " + receiptId));
        return toDetailResponse(receipt);
    }

    // List Receipts for PO
    @Transactional(readOnly = true)
    public List<ReceiptSummaryResponse> listReceiptsForPo(UUID orgId, UUID poId, User user) {
        PurchaseOrder po = poRepository.findByIdAndOrgId(poId, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Purchase order not found: " + poId));

        if (user.getRoles().contains(Role.VENDOR_USER)) {
            UUID vendorId = vendorUserRepository.findFirstByUserId(user.getId())
                    .map(VendorUser::getVendorId)
                    .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "User is not associated with any vendor"));
            if (!po.getVendor().getId().equals(vendorId)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Purchase order not found: " + poId);
            }
        }

        return receiptRepository.findByPoIdOrderByReceivedAtDesc(po.getId()).stream()
                .map(this::toSummaryResponse)
                .toList();
    }

    // FR-REC-006: Add Damaged/Rejected Delivery Discrepancy
    @Transactional
    public ReceiptDiscrepancyResponse addDiscrepancy(UUID orgId, UUID receiptId, ReceiptDiscrepancyInput req, User user) {
        enforceInternalStaff(user);

        Receipt receipt = receiptRepository.findByIdAndOrgId(receiptId, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Receipt not found: " + receiptId));

        PurchaseOrderLine poLine = poLineRepository.findById(req.poLineId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Invalid PO line ID: " + req.poLineId()));

        ReceiptDiscrepancy disc = new ReceiptDiscrepancy(receipt, poLine, req.discrepancyType(), req.discrepantQuantity(), req.description());
        disc.setVendorNotified(true);
        ReceiptDiscrepancy saved = discrepancyRepository.save(disc);
        receipt.getDiscrepancies().add(saved);

        auditService.recordEvent(
                orgId,
                "RECEIPT_DISCREPANCY_LOGGED",
                user.getId(),
                user.getEmail(),
                "ADMINISTRATOR",
                "RECEIPT",
                receipt.getId().toString(),
                "DISCREPANCY",
                "SUCCESS",
                "Discrepancy logged for receipt " + receipt.getReceiptNumber() + ": " + req.discrepancyType() + " (" + req.discrepantQuantity() + ")",
                "{\"poLineId\":\"" + poLine.getId() + "\",\"discrepantQuantity\":" + req.discrepantQuantity() + ",\"type\":\"" + req.discrepancyType() + "\"}"
        );

        return new ReceiptDiscrepancyResponse(
                saved.getId(),
                poLine.getId(),
                poLine.getDescription(),
                saved.getDiscrepancyType(),
                saved.getDiscrepantQuantity(),
                saved.getDescription(),
                saved.isVendorNotified(),
                saved.getCreatedAt()
        );
    }

    private void enforceInternalStaff(User user) {
        if (user.getRoles().contains(Role.VENDOR_USER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only internal procurement staff can record receiving transactions");
        }
    }

    private ReceiptResponse toDetailResponse(Receipt r) {
        List<ReceiptLineResponse> lineDtos = r.getLines().stream()
                .map(l -> new ReceiptLineResponse(
                        l.getId(),
                        l.getPoLine().getId(),
                        l.getPoLine().getDescription(),
                        l.getAcceptedQuantity(),
                        l.getRejectedQuantity(),
                        l.getNotes()
                ))
                .toList();

        List<ReceiptDiscrepancyResponse> discDtos = r.getDiscrepancies().stream()
                .map(d -> new ReceiptDiscrepancyResponse(
                        d.getId(),
                        d.getPoLine().getId(),
                        d.getPoLine().getDescription(),
                        d.getDiscrepancyType(),
                        d.getDiscrepantQuantity(),
                        d.getDescription(),
                        d.isVendorNotified(),
                        d.getCreatedAt()
                ))
                .toList();

        return new ReceiptResponse(
                r.getId(),
                r.getOrgId(),
                r.getReceiptNumber(),
                r.getPurchaseOrder().getId(),
                r.getPurchaseOrder().getPoNumber(),
                r.getPurchaseOrder().getVendor().getLegalName(),
                r.getDeliveryNoteNumber(),
                r.getCarrierName(),
                r.getTrackingNumber(),
                r.getReceivedAt(),
                r.getReceivedBy().getFirstName() + " " + r.getReceivedBy().getLastName(),
                r.getNotes(),
                r.getCreatedAt(),
                lineDtos,
                discDtos
        );
    }

    private ReceiptSummaryResponse toSummaryResponse(Receipt r) {
        return new ReceiptSummaryResponse(
                r.getId(),
                r.getReceiptNumber(),
                r.getPurchaseOrder().getId(),
                r.getPurchaseOrder().getPoNumber(),
                r.getPurchaseOrder().getVendor().getLegalName(),
                r.getDeliveryNoteNumber(),
                r.getReceivedAt(),
                r.getLines().size(),
                r.getDiscrepancies().size()
        );
    }
}
