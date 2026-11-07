package com.procurex.sourcing.controller;

import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.sourcing.domain.RfqStatus;
import com.procurex.sourcing.dto.RfqDtos.*;
import com.procurex.sourcing.service.RfqService;
import com.procurex.vendor.domain.VendorUser;
import com.procurex.vendor.repository.VendorUserRepository;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rfqs")
public class RfqController {

    private final RfqService rfqService;
    private final VendorUserRepository vendorUserRepository;

    public RfqController(RfqService rfqService, VendorUserRepository vendorUserRepository) {
        this.rfqService = rfqService;
        this.vendorUserRepository = vendorUserRepository;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<RfqDetailDto> createRfq(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody CreateRfqRequest request
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(rfqService.createStandaloneRfq(user.getOrganizationId(), request, user.getId()));
    }

    @PostMapping("/from-requisition")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<RfqDetailDto> createRfqFromRequisition(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody CreateRfqFromRequisitionRequest request
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(rfqService.createRfqFromRequisition(user.getOrganizationId(), request, user.getId()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'REQUESTER', 'APPROVER')")
    public ResponseEntity<Page<RfqSummaryDto>> listRfqs(
            @AuthenticationPrincipal User user,
            @RequestParam(required = false) RfqStatus status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(rfqService.listRfqs(user.getOrganizationId(), status, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getRfq(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id
    ) {
        ensureAuthenticated(user);

        if (user.getRoles().contains(Role.VENDOR_USER) && !user.getRoles().contains(Role.ADMINISTRATOR)) {
            UUID vendorId = getVendorIdForUser(user.getId());
            return ResponseEntity.ok(rfqService.getVendorRfq(user.getOrganizationId(), id, vendorId));
        }

        return ResponseEntity.ok(rfqService.getRfq(user.getOrganizationId(), id));
    }

    @PostMapping("/{id}/unseal-bids")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<RfqDetailDto> unsealBids(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(rfqService.unsealBids(user.getOrganizationId(), id, user));
    }

    @PostMapping("/{id}/invitations")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<RfqDetailDto> inviteVendors(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id,
            @Valid @RequestBody InviteVendorsRequest request
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(rfqService.inviteVendors(user.getOrganizationId(), id, request.vendorIds(), user.getId()));
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<RfqDetailDto> publishRfq(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(rfqService.publishRfq(user.getOrganizationId(), id, user.getId()));
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<RfqDetailDto> updateRfqStatus(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateRfqStatusRequest request
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(rfqService.updateRfqStatus(user.getOrganizationId(), id, request.status(), request.reason(), user.getId()));
    }

    @PostMapping("/{id}/extend-deadline")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<RfqDetailDto> extendDeadline(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id,
            @Valid @RequestBody ExtendDeadlineRequest request
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(rfqService.extendDeadline(user.getOrganizationId(), id, request, user.getId()));
    }

    @PostMapping("/{id}/clarifications")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<RfqClarificationDto> addClarification(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id,
            @Valid @RequestBody CreateClarificationRequest request
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(rfqService.addClarification(user.getOrganizationId(), id, request, user.getId()));
    }

    @GetMapping("/{id}/clarifications")
    public ResponseEntity<List<RfqClarificationDto>> listClarifications(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id
    ) {
        ensureAuthenticated(user);
        UUID vendorId = user.getRoles().contains(Role.VENDOR_USER) ? getVendorIdForUser(user.getId()) : null;
        return ResponseEntity.ok(rfqService.getClarifications(user.getOrganizationId(), id, vendorId));
    }

    @PostMapping("/{id}/amend")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<RfqDetailDto> amendRfq(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id,
            @Valid @RequestBody AmendRfqRequest request
    ) {
        ensureAuthenticated(user);
        return ResponseEntity.ok(rfqService.amendRfq(user.getOrganizationId(), id, request, user.getId()));
    }

    @GetMapping("/vendor/me")
    @PreAuthorize("hasRole('VENDOR_USER')")
    public ResponseEntity<List<RfqSummaryDto>> listVendorRfqs(@AuthenticationPrincipal User user) {
        ensureAuthenticated(user);
        UUID vendorId = getVendorIdForUser(user.getId());
        return ResponseEntity.ok(rfqService.listRfqsForVendor(vendorId));
    }

    private UUID getVendorIdForUser(UUID userId) {
        return vendorUserRepository.findFirstByUserId(userId)
                .map(VendorUser::getVendorId)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "No vendor profile associated with current account"));
    }

    private void ensureAuthenticated(User user) {
        if (user == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
    }
}
