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
@RequestMapping("/api/v1/orders")
public class PurchaseOrderController {

    private final PurchaseOrderService poService;

    public PurchaseOrderController(PurchaseOrderService poService) {
        this.poService = poService;
    }

    // FR-PO-001..004: Create PO from Sourcing Award
    @PostMapping("/from-award")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<PurchaseOrderDetailResponse> createPoFromAward(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody CreatePoFromAwardRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(poService.createPoFromAward(user.getOrganizationId(), req, user));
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

    // FR-PO-005: Approve PO
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER')")
    public ResponseEntity<PurchaseOrderDetailResponse> approveOrder(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(poService.approvePo(user.getOrganizationId(), id, user));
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
