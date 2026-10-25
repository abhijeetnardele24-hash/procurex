package com.procurex.organization.controller;

import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.organization.dto.OrgDtos.*;
import com.procurex.organization.service.DelegationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/delegations")
public class DelegationController {

    private final DelegationService delegationService;

    public DelegationController(DelegationService delegationService) {
        this.delegationService = delegationService;
    }

    @PostMapping
    public ResponseEntity<DelegationDto> createDelegation(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody CreateDelegationRequest req
    ) {
        DelegationDto dto = delegationService.createDelegation(user.getOrganizationId(), user.getId(), req);
        return ResponseEntity.status(HttpStatus.CREATED).body(dto);
    }

    @GetMapping("/my")
    public ResponseEntity<List<DelegationDto>> getMyDelegations(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(delegationService.listMyDelegations(user.getOrganizationId(), user.getId()));
    }

    @GetMapping("/to-me")
    public ResponseEntity<List<DelegationDto>> getDelegationsToMe(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(delegationService.listDelegationsToMe(user.getOrganizationId(), user.getId()));
    }

    @GetMapping
    @PreAuthorize("hasRole('ORG_ADMIN') or hasRole('AUDITOR')")
    public ResponseEntity<List<DelegationDto>> getAllOrganizationDelegations(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(delegationService.listAllOrganizationDelegations(user.getOrganizationId()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> revokeDelegation(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id
    ) {
        boolean isAdmin = user.getRoles().contains(Role.ORG_ADMIN);
        delegationService.revokeDelegation(user.getOrganizationId(), id, user.getId(), isAdmin);
        return ResponseEntity.noContent().build();
    }
}
