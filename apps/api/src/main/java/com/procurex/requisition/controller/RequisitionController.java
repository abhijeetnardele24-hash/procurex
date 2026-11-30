package com.procurex.requisition.controller;

import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.requisition.dto.RequisitionDtos.*;
import com.procurex.requisition.service.RequisitionService;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/requisitions")
public class RequisitionController {

    private final RequisitionService requisitionService;

    public RequisitionController(RequisitionService requisitionService) {
        this.requisitionService = requisitionService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('REQUESTER', 'ADMINISTRATOR')")
    public ResponseEntity<RequisitionDetailResponse> createDraftRequisition(@Valid @RequestBody RequisitionCreateRequest request,
                                                                           @AuthenticationPrincipal User user) {
        ensureAuthenticated(user);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(requisitionService.createDraftRequisition(request, user.getId()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('REQUESTER', 'APPROVER', 'ADMINISTRATOR')")
    public ResponseEntity<Page<RequisitionResponse>> searchRequisitions(
            @RequestParam(required = false) String refNumber,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID requesterId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort
    ) {
        String[] sortParts = sort.split(",");
        Sort.Direction dir = sortParts.length > 1 && "asc".equalsIgnoreCase(sortParts[1]) ? Sort.Direction.ASC : Sort.Direction.DESC;
        PageRequest pageRequest = PageRequest.of(page, Math.min(size, 100), Sort.by(dir, sortParts[0]));

        return ResponseEntity.ok(requisitionService.searchRequisitions(
                refNumber, status, departmentId, requesterId, fromDate, toDate, minAmount, maxAmount, pageRequest
        ));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('REQUESTER', 'APPROVER', 'ADMINISTRATOR')")
    public ResponseEntity<RequisitionDetailResponse> getRequisition(@PathVariable UUID id) {
        return ResponseEntity.ok(requisitionService.getRequisition(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('REQUESTER', 'ADMINISTRATOR')")
    public ResponseEntity<RequisitionDetailResponse> updateDraftRequisition(@PathVariable UUID id,
                                                                           @Valid @RequestBody RequisitionUpdateRequest request,
                                                                           @AuthenticationPrincipal User user) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(requisitionService.updateDraftRequisition(id, request, user.getId()));
    }

    @PostMapping("/calculate-totals")
    @PreAuthorize("hasAnyRole('REQUESTER', 'ADMINISTRATOR')")
    public ResponseEntity<CalculateTotalsResponse> calculateTotals(@Valid @RequestBody CalculateTotalsRequest request) {
        return ResponseEntity.ok(requisitionService.calculateTotals(request));
    }

    @PostMapping("/{id}/validate")
    @PreAuthorize("hasAnyRole('REQUESTER', 'ADMINISTRATOR')")
    public ResponseEntity<ValidationResultResponse> validateRequisition(@PathVariable UUID id) {
        return ResponseEntity.ok(requisitionService.validateRequisition(id));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAnyRole('REQUESTER', 'ADMINISTRATOR')")
    public ResponseEntity<RequisitionDetailResponse> submitRequisition(@PathVariable UUID id, @AuthenticationPrincipal User user) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(requisitionService.submitRequisition(id, user.getId()));
    }

    @PostMapping("/{id}/return")
    @PreAuthorize("hasAnyRole('APPROVER', 'ADMINISTRATOR')")
    public ResponseEntity<RequisitionDetailResponse> returnRequisition(@PathVariable UUID id,
                                                                       @Valid @RequestBody RequisitionReturnRequest request,
                                                                       @AuthenticationPrincipal User user) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(requisitionService.returnRequisition(id, request, user.getId()));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('REQUESTER', 'ADMINISTRATOR')")
    public ResponseEntity<RequisitionDetailResponse> cancelRequisition(@PathVariable UUID id,
                                                                       @Valid @RequestBody RequisitionCancelRequest request,
                                                                       @AuthenticationPrincipal User user) {
        ensureAuthenticated(user);
        boolean isManager = user.getRoles().contains(Role.ADMINISTRATOR);
        return ResponseEntity.ok(requisitionService.cancelRequisition(id, request, user.getId(), isManager));
    }

    private void ensureAuthenticated(User user) {
        if (user == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
    }
}
