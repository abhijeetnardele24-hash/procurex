package com.procurex.organization.controller;

import com.procurex.identity.domain.User;
import com.procurex.organization.dto.OrgDtos.*;
import com.procurex.organization.service.OrganizationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/organization")
public class OrganizationController {

    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping
    public ResponseEntity<OrganizationDto> getOrganization(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.getOrganization(user.getOrganizationId()));
    }

    @PutMapping
    @PreAuthorize("hasRole('ORG_ADMIN')")
    public ResponseEntity<OrganizationDto> updateOrganization(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody UpdateOrganizationRequest req
    ) {
        return ResponseEntity.ok(organizationService.updateOrganization(user.getOrganizationId(), req, user.getId()));
    }

    @GetMapping("/departments")
    public ResponseEntity<List<DepartmentDto>> getDepartments(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.getDepartments(user.getOrganizationId()));
    }

    @PostMapping("/departments")
    @PreAuthorize("hasRole('ORG_ADMIN')")
    public ResponseEntity<DepartmentDto> createDepartment(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody CreateDepartmentRequest req
    ) {
        DepartmentDto created = organizationService.createDepartment(user.getOrganizationId(), req, user.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/departments/{id}")
    @PreAuthorize("hasRole('ORG_ADMIN')")
    public ResponseEntity<DepartmentDto> updateDepartment(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id,
        @Valid @RequestBody UpdateDepartmentRequest req
    ) {
        return ResponseEntity.ok(organizationService.updateDepartment(user.getOrganizationId(), id, req, user.getId()));
    }

    @GetMapping("/locations")
    public ResponseEntity<List<LocationDto>> getLocations(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.getLocations(user.getOrganizationId()));
    }

    @PostMapping("/locations")
    @PreAuthorize("hasRole('ORG_ADMIN')")
    public ResponseEntity<LocationDto> createLocation(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody CreateLocationRequest req
    ) {
        LocationDto created = organizationService.createLocation(user.getOrganizationId(), req, user.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/locations/{id}")
    @PreAuthorize("hasRole('ORG_ADMIN')")
    public ResponseEntity<LocationDto> updateLocation(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id,
        @Valid @RequestBody UpdateLocationRequest req
    ) {
        return ResponseEntity.ok(organizationService.updateLocation(user.getOrganizationId(), id, req, user.getId()));
    }

    @GetMapping("/numbering-sequences")
    @PreAuthorize("hasRole('ORG_ADMIN') or hasRole('AUDITOR')")
    public ResponseEntity<List<NumberingSequenceDto>> getNumberingSequences(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.getNumberingSequences(user.getOrganizationId()));
    }

    @PutMapping("/numbering-sequences/{id}")
    @PreAuthorize("hasRole('ORG_ADMIN')")
    public ResponseEntity<NumberingSequenceDto> updateNumberingSequence(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id,
        @Valid @RequestBody UpdateNumberingSequenceRequest req
    ) {
        return ResponseEntity.ok(organizationService.updateNumberingSequence(user.getOrganizationId(), id, req, user.getId()));
    }

    @GetMapping("/numbering-sequences/preview")
    public ResponseEntity<String> previewNextNumber(
        @AuthenticationPrincipal User user,
        @RequestParam String entityType
    ) {
        return ResponseEntity.ok(organizationService.previewNextNumber(user.getOrganizationId(), entityType));
    }
}
