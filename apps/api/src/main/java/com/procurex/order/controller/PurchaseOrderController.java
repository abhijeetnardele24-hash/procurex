package com.procurex.order.controller;

import com.procurex.identity.domain.User;
import com.procurex.order.domain.PoStatus;
import com.procurex.order.dto.PoDtos.*;
import com.procurex.order.service.PurchaseOrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/api/v1/orders", "/api/v1/purchase-orders"})
public class PurchaseOrderController {

    private final PurchaseOrderService poService;

    public PurchaseOrderController(PurchaseOrderService poService) {
        this.poService = poService;
    }

    // FR-PO-001..004: Create PO from Sourcing Award
    @PostMapping({"/from-award", "/from-award/{rfqId}"})
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<PurchaseOrderDetailResponse> createPoFromAward(
            @PathVariable(required = false) UUID rfqId,
            @AuthenticationPrincipal User user,
            @RequestBody(required = false) CreatePoFromAwardRequest req
    ) {
        CreatePoFromAwardRequest actualReq = req;
        if (actualReq == null && rfqId != null) {
            actualReq = new CreatePoFromAwardRequest(rfqId, null, null, null, null, null);
        } else if (actualReq != null && actualReq.rfqId() == null && rfqId != null) {
            actualReq = new CreatePoFromAwardRequest(
                    rfqId,
                    actualReq.shippingAddress(),
                    actualReq.billingAddress(),
                    actualReq.deliveryTerms(),
                    actualReq.promisedDeliveryDate(),
                    actualReq.assignedApproverId()
            );
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(poService.createPoFromAward(user.getOrganizationId(), actualReq, user));
    }

    // FR-PO-001: Create Standalone PO
    @PostMapping
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<PurchaseOrderDetailResponse> createStandalonePo(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody CreateStandalonePoRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(poService.createStandalonePo(user.getOrganizationId(), req, user));
    }

    // List POs
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER')")
    public ResponseEntity<List<PurchaseOrderSummaryResponse>> listOrders(
            @AuthenticationPrincipal User user,
            @RequestParam(required = false) PoStatus status
    ) {
        return ResponseEntity.ok(poService.listPos(user.getOrganizationId(), status, user));
    }

    // Get PO by ID
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER')")
    public ResponseEntity<PurchaseOrderDetailResponse> getOrderById(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(poService.getPoById(user.getOrganizationId(), id, user));
    }

    // FR-PO-005: Submit PO for Approval
    @PostMapping("/{id}/submit-for-approval")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'REQUESTER')")
    public ResponseEntity<PurchaseOrderDetailResponse> submitForApproval(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user,
            @RequestBody(required = false) SubmitForApprovalRequest req
    ) {
        UUID approverId = req != null ? req.assignedApproverId() : null;
        return ResponseEntity.ok(poService.submitForApproval(user.getOrganizationId(), id, approverId, user));
    }

    // FR-PO-005: Approve PO (Approver only; Administrator prohibited)
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('APPROVER')")
    public ResponseEntity<PurchaseOrderDetailResponse> approveOrder(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(poService.approvePo(user.getOrganizationId(), id, user));
    }

    // FR-PO-008: Controlled status update
    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<PurchaseOrderDetailResponse> updatePoStatus(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody UpdatePoStatusRequest req
    ) {
        return ResponseEntity.ok(poService.updatePoStatus(user.getOrganizationId(), id, req.status(), user));
    }

    // FR-PO-009: Revise PO / Material Change Order
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<PurchaseOrderDetailResponse> updateOrder(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody UpdatePoRequest req
    ) {
        return ResponseEntity.ok(poService.updatePo(user.getOrganizationId(), id, req, user));
    }

    // FR-PO-009: Revise PO alias (POST /{id}/revise)
    @PostMapping("/{id}/revise")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<PurchaseOrderDetailResponse> reviseOrder(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody UpdatePoRequest req
    ) {
        return ResponseEntity.ok(poService.updatePo(user.getOrganizationId(), id, req, user));
    }

    // FR-PO-006: Issue PO to Vendor
    @PostMapping("/{id}/issue")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<PurchaseOrderDetailResponse> issueOrder(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(poService.issuePo(user.getOrganizationId(), id, user));
    }

    // FR-PO-007: Vendor Acknowledgement
    @PostMapping("/{id}/acknowledge")
    @PreAuthorize("hasRole('VENDOR_USER')")
    public ResponseEntity<PurchaseOrderDetailResponse> acknowledgeOrder(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody VendorAcknowledgeRequest req
    ) {
        return ResponseEntity.ok(poService.acknowledgePo(id, req, user));
    }

    // FR-PO-010: Cancel PO
    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<PurchaseOrderDetailResponse> cancelOrder(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody CancelPoRequest req
    ) {
        return ResponseEntity.ok(poService.cancelPo(user.getOrganizationId(), id, req, user));
    }

    // FR-PO-011: Printable Purchase Order Document & HTML Rendering
    @GetMapping("/{id}/print")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER')")
    public ResponseEntity<PrintablePoResponse> printOrder(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(poService.generatePrintablePo(user.getOrganizationId(), id, user));
    }
}
