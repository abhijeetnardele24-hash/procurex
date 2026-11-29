package com.procurex.receipt.controller;

import com.procurex.identity.domain.User;
import com.procurex.receipt.dto.ReceiptDtos.*;
import com.procurex.receipt.service.ReceiptService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
public class ReceiptController {

    private final ReceiptService receiptService;

    public ReceiptController(ReceiptService receiptService) {
        this.receiptService = receiptService;
    }

    // FR-REC-001..004, FR-REC-006: Create Goods/Service Receipt
    @PostMapping("/api/v1/receipts")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER', 'REQUESTER')")
    public ResponseEntity<ReceiptResponse> createReceipt(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody CreateReceiptRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(receiptService.createReceipt(user.getOrganizationId(), req, user));
    }

    // Get Receipt by ID
    @GetMapping("/api/v1/receipts/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER', 'REQUESTER')")
    public ResponseEntity<ReceiptResponse> getReceiptById(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(receiptService.getReceiptById(user.getOrganizationId(), id, user));
    }

    // List Receipts for PO
    @GetMapping("/api/v1/receipts/po/{poId}")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER')")
    public ResponseEntity<List<ReceiptSummaryResponse>> listReceiptsForPo(
            @PathVariable UUID poId,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(receiptService.listReceiptsForPo(user.getOrganizationId(), poId, user));
    }

    // FR-REC-005: Short-Close PO
    @PostMapping({"/api/v1/orders/{poId}/short-close", "/api/v1/purchase-orders/{poId}/short-close"})
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<Void> shortClosePo(
            @PathVariable UUID poId,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody ShortClosePoRequest req
    ) {
        receiptService.shortClosePo(user.getOrganizationId(), poId, req, user);
        return ResponseEntity.noContent().build();
    }

    // FR-REC-006: Add Damaged/Rejected Delivery Discrepancy
    @PostMapping("/api/v1/receipts/{id}/discrepancy")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER', 'REQUESTER')")
    public ResponseEntity<ReceiptDiscrepancyResponse> addDiscrepancy(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody ReceiptDiscrepancyInput req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(receiptService.addDiscrepancy(user.getOrganizationId(), id, req, user));
    }
}
