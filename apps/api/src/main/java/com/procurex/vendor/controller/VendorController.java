package com.procurex.vendor.controller;

import com.procurex.identity.domain.User;
import com.procurex.vendor.dto.VendorDtos.*;
import com.procurex.vendor.service.VendorService;
import com.procurex.vendor.service.VendorService.VendorInviteResult;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class VendorController {

    private final VendorService vendorService;
    private final boolean exposeInvitationTokens;

    @org.springframework.beans.factory.annotation.Autowired
    public VendorController(
            VendorService vendorService,
            @org.springframework.beans.factory.annotation.Value("${procurex.security.expose-invitation-tokens:false}") boolean exposeInvitationTokens
    ) {
        this.vendorService = vendorService;
        this.exposeInvitationTokens = exposeInvitationTokens;
    }

    public VendorController(VendorService vendorService) {
        this(vendorService, false);
    }

    // Public Invitation Verification & Self-Service Registration
    @GetMapping("/api/v1/vendors/invitations/verify")
    public ResponseEntity<VendorInvitationDto> verifyInvitation(@RequestParam String token) {
        return ResponseEntity.ok(vendorService.verifyInvitationToken(token));
    }

    @PostMapping("/api/v1/vendors/register")
    public ResponseEntity<VendorDetailDto> registerVendor(@Valid @RequestBody RegisterVendorRequest req) {
        VendorDetailDto registered = vendorService.registerVendor(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(registered);
    }

    // Staff Invitation Endpoint
    @PostMapping("/api/v1/vendors/invite")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<Map<String, Object>> inviteVendor(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody InviteVendorRequest req
    ) {
        VendorInviteResult result = vendorService.inviteVendor(user.getOrganizationId(), req, user.getId());
        Map<String, Object> resp = new java.util.HashMap<>();
        resp.put("invitation", result.invitation());
        resp.put("status", "QUEUED");
        if (exposeInvitationTokens) {
            resp.put("invitationToken", result.rawToken());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(resp);
    }

    // List Vendors (Internal staff)
    @GetMapping("/api/v1/vendors")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'REQUESTER', 'APPROVER')")
    public ResponseEntity<List<VendorSummaryDto>> getVendors(
        @AuthenticationPrincipal User user,
        @RequestParam(required = false) String status
    ) {
        if (user == null) {
            throw new com.procurex.common.error.ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        if (user.getRoles().contains(com.procurex.identity.domain.Role.VENDOR_USER)) {
            throw new com.procurex.common.error.ApiException(HttpStatus.FORBIDDEN, "Vendor users are not authorized to view the vendor directory");
        }
        return ResponseEntity.ok(vendorService.getVendors(user.getOrganizationId(), status));
    }

    // Vendor Self-Service Profile
    @GetMapping("/api/v1/vendors/me")
    @PreAuthorize("hasRole('VENDOR_USER')")
    public ResponseEntity<VendorDetailDto> getMyVendorProfile(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(vendorService.getMyVendorProfile(user));
    }

    @PutMapping("/api/v1/vendors/me")
    @PreAuthorize("hasRole('VENDOR_USER')")
    public ResponseEntity<VendorDetailDto> updateMyVendorProfile(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody UpdateVendorProfileRequest req
    ) {
        return ResponseEntity.ok(vendorService.updateMyVendorProfile(user, req));
    }

    // Get Vendor Details
    @GetMapping("/api/v1/vendors/{id}")
    public ResponseEntity<VendorDetailDto> getVendorDetails(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id
    ) {
        return ResponseEntity.ok(vendorService.getVendorDetails(user.getOrganizationId(), id, user));
    }

    // Update Vendor Master
    @PutMapping("/api/v1/vendors/{id}")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<VendorDetailDto> updateVendorMaster(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id,
        @Valid @RequestBody UpdateVendorMasterRequest req
    ) {
        return ResponseEntity.ok(vendorService.updateVendorMaster(user.getOrganizationId(), id, req, user.getId()));
    }

    // Transition Vendor Status (Approve, Return, Suspend, Reactivate)
    @PostMapping("/api/v1/vendors/{id}/status")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<VendorDetailDto> transitionVendorStatus(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id,
        @Valid @RequestBody VendorStatusTransitionRequest req
    ) {
        return ResponseEntity.ok(vendorService.transitionVendorStatus(user.getOrganizationId(), id, req, user.getId()));
    }

    // Save Bank Details
    @PutMapping("/api/v1/vendors/{id}/bank-details")
    public ResponseEntity<VendorBankDetailsDto> saveBankDetails(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id,
        @Valid @RequestBody SaveVendorBankDetailsRequest req
    ) {
        return ResponseEntity.ok(vendorService.saveBankDetails(id, req, user.getId(), user));
    }

    // Decrypt Bank Details (ADMINISTRATOR with Audit Log)
    @GetMapping("/api/v1/vendors/{id}/bank-details/decrypted")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<DecryptedBankDetailsDto> getDecryptedBankDetails(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id
    ) {
        if (user == null) {
            throw new com.procurex.common.error.ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        if (!user.getRoles().contains(com.procurex.identity.domain.Role.ADMINISTRATOR)) {
            throw new com.procurex.common.error.ApiException(HttpStatus.FORBIDDEN, "Only administrators may access decrypted bank details");
        }
        return ResponseEntity.ok(vendorService.getDecryptedBankDetails(user.getOrganizationId(), id, user.getId()));
    }

    // Verify Document
    @PostMapping("/api/v1/vendors/{id}/documents/{docId}/verify")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<VendorDocumentDto> verifyDocument(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id,
        @PathVariable UUID docId,
        @Valid @RequestBody VerifyDocumentRequest req
    ) {
        return ResponseEntity.ok(vendorService.verifyDocument(user.getOrganizationId(), docId, req, user.getId()));
    }

    // List Expiring Documents
    @GetMapping("/api/v1/vendors/documents/expiring")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<List<VendorDocumentDto>> listExpiringDocuments(
        @AuthenticationPrincipal User user,
        @RequestParam(defaultValue = "30") int withinDays
    ) {
        return ResponseEntity.ok(vendorService.listExpiringDocuments(user.getOrganizationId(), withinDays));
    }
}
