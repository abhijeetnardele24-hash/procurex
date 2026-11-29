package com.procurex.quotation.controller;

import com.procurex.identity.domain.User;
import com.procurex.quotation.dto.QuotationDtos.*;
import com.procurex.quotation.service.QuotationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/quotations")
public class QuotationController {

    private final QuotationService quotationService;

    public QuotationController(QuotationService quotationService) {
        this.quotationService = quotationService;
    }

    // FR-QUO-001 & FR-QUO-008: Create Draft Quotation
    @PostMapping
    @PreAuthorize("hasRole('VENDOR_USER')")
    public ResponseEntity<QuotationResponse> createDraft(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody CreateQuotationRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(quotationService.createDraft(user, req));
    }

    // FR-QUO-004 & FR-QUO-008: Update Draft Quotation
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('VENDOR_USER')")
    public ResponseEntity<QuotationResponse> updateDraft(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody UpdateQuotationRequest req
    ) {
        return ResponseEntity.ok(quotationService.updateDraft(id, user, req));
    }

    // FR-QUO-005 & FR-QUO-009: Submit Quotation
    @PostMapping("/{id}/submit")
    @PreAuthorize("hasRole('VENDOR_USER')")
    public ResponseEntity<QuotationResponse> submitQuotation(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(quotationService.submitQuotation(id, user));
    }

    // FR-QUO-007: Withdraw Quotation
    @PostMapping("/{id}/withdraw")
    @PreAuthorize("hasRole('VENDOR_USER')")
    public ResponseEntity<QuotationResponse> withdrawQuotation(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody WithdrawQuotationRequest req
    ) {
        return ResponseEntity.ok(quotationService.withdrawQuotation(id, user, req));
    }

    // FR-QUO-006: Get Quotation (Sealed-bid isolation enforced in service)
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('VENDOR_USER', 'ADMINISTRATOR', 'APPROVER', 'REQUESTER')")
    public ResponseEntity<QuotationResponse> getQuotationById(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(quotationService.getQuotationById(id, user));
    }

    // List Quotations for RFQ
    @GetMapping("/rfq/{rfqId}")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER', 'REQUESTER', 'VENDOR_USER')")
    public ResponseEntity<List<QuotationSummaryResponse>> listQuotationsForRfq(
            @PathVariable UUID rfqId,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(quotationService.listQuotationsForRfq(rfqId, user));
    }

    // Vendor self-service quotations
    @GetMapping("/my")
    @PreAuthorize("hasRole('VENDOR_USER')")
    public ResponseEntity<List<QuotationSummaryResponse>> listMyQuotations(
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(quotationService.listMyQuotations(user));
    }

    // FR-QUO-003: Calculate totals before submission
    @PostMapping("/calculate-totals")
    @PreAuthorize("hasRole('VENDOR_USER')")
    public ResponseEntity<CalculateTotalsResponse> calculateTotals(
            @Valid @RequestBody CalculateTotalsRequest req
    ) {
        return ResponseEntity.ok(quotationService.calculateTotals(req));
    }

    // FR-QUO-009: Late submission exception handling
    @PostMapping("/{id}/submit-late")
    @PreAuthorize("hasRole('VENDOR_USER')")
    public ResponseEntity<QuotationResponse> submitLate(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody LateSubmissionRequest req
    ) {
        return ResponseEntity.ok(quotationService.submitLate(id, user, req));
    }

    // FR-QUO-010: Version snapshot retention
    @GetMapping("/{id}/versions")
    @PreAuthorize("hasAnyRole('VENDOR_USER', 'ADMINISTRATOR', 'APPROVER')")
    public ResponseEntity<List<QuotationVersionResponse>> getVersions(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(quotationService.getVersions(id, user));
    }
}
