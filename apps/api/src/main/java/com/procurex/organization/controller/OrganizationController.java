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
public class OrganizationController {

    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping("/api/v1/organization")
    public ResponseEntity<OrganizationDto> getOrganization(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.getOrganization(user.getOrganizationId()));
    }

    @PutMapping("/api/v1/organization")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<OrganizationDto> updateOrganization(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody UpdateOrganizationRequest req
    ) {
        return ResponseEntity.ok(organizationService.updateOrganization(user.getOrganizationId(), req, user.getId()));
    }

    @GetMapping({"/api/v1/organization/departments", "/api/v1/departments"})
    public ResponseEntity<List<DepartmentDto>> getDepartments(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.getDepartments(user.getOrganizationId()));
    }

    @PostMapping({"/api/v1/organization/departments", "/api/v1/departments"})
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<DepartmentDto> createDepartment(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody CreateDepartmentRequest req
    ) {
        DepartmentDto created = organizationService.createDepartment(user.getOrganizationId(), req, user.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping({"/api/v1/organization/departments/{id}", "/api/v1/departments/{id}"})
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<DepartmentDto> updateDepartment(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id,
        @Valid @RequestBody UpdateDepartmentRequest req
    ) {
        return ResponseEntity.ok(organizationService.updateDepartment(user.getOrganizationId(), id, req, user.getId()));
    }

    @GetMapping({"/api/v1/organization/locations", "/api/v1/locations"})
    public ResponseEntity<List<LocationDto>> getLocations(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.getLocations(user.getOrganizationId()));
    }

    @PostMapping({"/api/v1/organization/locations", "/api/v1/locations"})
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<LocationDto> createLocation(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody CreateLocationRequest req
    ) {
        LocationDto created = organizationService.createLocation(user.getOrganizationId(), req, user.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping({"/api/v1/organization/locations/{id}", "/api/v1/locations/{id}"})
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<LocationDto> updateLocation(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id,
        @Valid @RequestBody UpdateLocationRequest req
    ) {
        return ResponseEntity.ok(organizationService.updateLocation(user.getOrganizationId(), id, req, user.getId()));
    }

    @GetMapping({"/api/v1/organization/numbering-sequences", "/api/v1/numbering-sequences"})
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<List<NumberingSequenceDto>> getNumberingSequences(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.getNumberingSequences(user.getOrganizationId()));
    }

    @PutMapping({"/api/v1/organization/numbering-sequences/{id}", "/api/v1/numbering-sequences/{id}"})
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<NumberingSequenceDto> updateNumberingSequence(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id,
        @Valid @RequestBody UpdateNumberingSequenceRequest req
    ) {
        return ResponseEntity.ok(organizationService.updateNumberingSequence(user.getOrganizationId(), id, req, user.getId()));
    }

    @GetMapping({"/api/v1/organization/numbering-sequences/preview", "/api/v1/numbering-sequences/preview"})
    public ResponseEntity<String> previewNextNumber(
        @AuthenticationPrincipal User user,
        @RequestParam String entityType
    ) {
        return ResponseEntity.ok(organizationService.previewNextNumber(user.getOrganizationId(), entityType));
    }
}
