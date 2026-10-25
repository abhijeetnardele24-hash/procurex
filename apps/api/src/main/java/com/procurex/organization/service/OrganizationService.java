package com.procurex.organization.service;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.Location;
import com.procurex.organization.domain.NumberingSequence;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.dto.OrgDtos.*;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.LocationRepository;
import com.procurex.organization.repository.NumberingSequenceRepository;
import com.procurex.organization.repository.OrganizationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class OrganizationService {

    private final OrganizationRepository organizationRepository;
    private final DepartmentRepository departmentRepository;
    private final LocationRepository locationRepository;
    private final NumberingSequenceRepository numberingSequenceRepository;
    private final NumberingSequenceService numberingSequenceService;
    private final AuditService auditService;

    public OrganizationService(
        OrganizationRepository organizationRepository,
        DepartmentRepository departmentRepository,
        LocationRepository locationRepository,
        NumberingSequenceRepository numberingSequenceRepository,
        NumberingSequenceService numberingSequenceService,
        AuditService auditService
    ) {
        this.organizationRepository = organizationRepository;
        this.departmentRepository = departmentRepository;
        this.locationRepository = locationRepository;
        this.numberingSequenceRepository = numberingSequenceRepository;
        this.numberingSequenceService = numberingSequenceService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public OrganizationDto getOrganization(UUID organizationId) {
        Organization org = organizationRepository.findById(organizationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Organization not found"));
        return toDto(org);
    }

    public OrganizationDto updateOrganization(UUID organizationId, UpdateOrganizationRequest req, UUID actorUserId) {
        Organization org = organizationRepository.findById(organizationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Organization not found"));

        org.setName(req.name());
        if (req.legalName() != null) org.setLegalName(req.legalName());
        if (req.taxId() != null) org.setTaxId(req.taxId());
        if (req.baseCurrency() != null) org.setBaseCurrency(req.baseCurrency());
        if (req.currencyPrecision() != null) org.setCurrencyPrecision(req.currencyPrecision());
        if (req.fiscalYearStartMonth() != null) org.setFiscalYearStartMonth(req.fiscalYearStartMonth());
        if (req.timeZone() != null) org.setTimeZone(req.timeZone());
        if (req.enableVendorBankDetails() != null) org.setEnableVendorBankDetails(req.enableVendorBankDetails());

        Organization saved = organizationRepository.save(org);

        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "ORGANIZATION_UPDATED",
            "ORGANIZATION",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("name", saved.getName(), "baseCurrency", saved.getBaseCurrency(), "timeZone", saved.getTimeZone())
        );

        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<DepartmentDto> getDepartments(UUID organizationId) {
        return departmentRepository.findByOrganizationIdOrderByCodeAsc(organizationId).stream()
            .map(d -> new DepartmentDto(d.getId(), d.getCode(), d.getName(), d.getStatus()))
            .toList();
    }

    public DepartmentDto createDepartment(UUID organizationId, CreateDepartmentRequest req, UUID actorUserId) {
        String code = req.code().trim().toUpperCase();
        if (departmentRepository.existsByOrganizationIdAndCode(organizationId, code)) {
            throw new ApiException(HttpStatus.CONFLICT, "Department code already exists: " + code);
        }

        Department dept = new Department(organizationId, code, req.name().trim());
        Department saved = departmentRepository.save(dept);

        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "DEPARTMENT_CREATED",
            "DEPARTMENT",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("code", saved.getCode(), "name", saved.getName())
        );

        return new DepartmentDto(saved.getId(), saved.getCode(), saved.getName(), saved.getStatus());
    }

    public DepartmentDto updateDepartment(UUID organizationId, UUID departmentId, UpdateDepartmentRequest req, UUID actorUserId) {
        Department dept = departmentRepository.findByIdAndOrganizationId(departmentId, organizationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Department not found"));

        dept.setName(req.name().trim());
        if (req.status() != null && !req.status().isBlank()) {
            dept.setStatus(req.status().trim().toUpperCase());
        }

        Department saved = departmentRepository.save(dept);

        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "DEPARTMENT_UPDATED",
            "DEPARTMENT",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("code", saved.getCode(), "name", saved.getName(), "status", saved.getStatus())
        );

        return new DepartmentDto(saved.getId(), saved.getCode(), saved.getName(), saved.getStatus());
    }

    @Transactional(readOnly = true)
    public List<LocationDto> getLocations(UUID organizationId) {
        return locationRepository.findByOrganizationIdOrderByCodeAsc(organizationId).stream()
            .map(this::toLocationDto)
            .toList();
    }

    public LocationDto createLocation(UUID organizationId, CreateLocationRequest req, UUID actorUserId) {
        String code = req.code().trim().toUpperCase();
        if (locationRepository.existsByOrganizationIdAndCode(organizationId, code)) {
            throw new ApiException(HttpStatus.CONFLICT, "Location code already exists: " + code);
        }

        Location loc = new Location(organizationId, code, req.name().trim());
        loc.setAddressLine1(req.addressLine1());
        loc.setAddressLine2(req.addressLine2());
        loc.setCity(req.city());
        loc.setState(req.state());
        loc.setPostalCode(req.postalCode());
        if (req.country() != null && !req.country().isBlank()) loc.setCountry(req.country().trim());

        Location saved = locationRepository.save(loc);

        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "LOCATION_CREATED",
            "LOCATION",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("code", saved.getCode(), "name", saved.getName())
        );

        return toLocationDto(saved);
    }

    public LocationDto updateLocation(UUID organizationId, UUID locationId, UpdateLocationRequest req, UUID actorUserId) {
        Location loc = locationRepository.findByOrganizationIdAndId(organizationId, locationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Location not found"));

        loc.setName(req.name().trim());
        loc.setAddressLine1(req.addressLine1());
        loc.setAddressLine2(req.addressLine2());
        loc.setCity(req.city());
        loc.setState(req.state());
        loc.setPostalCode(req.postalCode());
        if (req.country() != null && !req.country().isBlank()) loc.setCountry(req.country().trim());
        if (req.status() != null && !req.status().isBlank()) loc.setStatus(req.status().trim().toUpperCase());

        Location saved = locationRepository.save(loc);

        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "LOCATION_UPDATED",
            "LOCATION",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("code", saved.getCode(), "name", saved.getName(), "status", saved.getStatus())
        );

        return toLocationDto(saved);
    }

    @Transactional(readOnly = true)
    public List<NumberingSequenceDto> getNumberingSequences(UUID organizationId) {
        return numberingSequenceRepository.findByOrganizationId(organizationId).stream()
            .map(this::toNumberingSequenceDto)
            .toList();
    }

    public NumberingSequenceDto updateNumberingSequence(UUID organizationId, UUID sequenceId, UpdateNumberingSequenceRequest req, UUID actorUserId) {
        NumberingSequence seq = numberingSequenceRepository.findById(sequenceId)
            .filter(s -> s.getOrganizationId().equals(organizationId))
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Numbering sequence not found"));

        if (req.prefix() != null) seq.setPrefix(req.prefix().trim().toUpperCase());
        if (req.sequenceLength() != null) {
            if (req.sequenceLength() < 3 || req.sequenceLength() > 10) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Sequence length must be between 3 and 10");
            }
            seq.setPaddingZeros(req.sequenceLength());
        }

        NumberingSequence saved = numberingSequenceRepository.save(seq);

        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "NUMBERING_SEQUENCE_UPDATED",
            "NUMBERING_SEQUENCE",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("sequenceType", saved.getSequenceType(), "prefix", saved.getPrefix(), "paddingZeros", String.valueOf(saved.getPaddingZeros()))
        );

        return toNumberingSequenceDto(saved);
    }

    @Transactional(readOnly = true)
    public String previewNextNumber(UUID organizationId, String sequenceType) {
        return numberingSequenceRepository.findByOrganizationIdAndSequenceType(organizationId, sequenceType.toUpperCase())
            .map(NumberingSequence::formatPreview)
            .orElse("N/A");
    }

    private OrganizationDto toDto(Organization org) {
        return new OrganizationDto(
            org.getId(),
            org.getCode(),
            org.getName(),
            org.getLegalName(),
            org.getTaxId(),
            org.getBaseCurrency(),
            org.getCurrencyPrecision(),
            org.getFiscalYearStartMonth(),
            org.getTimeZone(),
            org.isEnableVendorBankDetails(),
            org.getStatus()
        );
    }

    private LocationDto toLocationDto(Location loc) {
        return new LocationDto(
            loc.getId(),
            loc.getCode(),
            loc.getName(),
            loc.getAddressLine1(),
            loc.getAddressLine2(),
            loc.getCity(),
            loc.getState(),
            loc.getPostalCode(),
            loc.getCountry(),
            loc.getStatus()
        );
    }

    private NumberingSequenceDto toNumberingSequenceDto(NumberingSequence seq) {
        return new NumberingSequenceDto(
            seq.getId(),
            seq.getSequenceType(),
            seq.getPrefix(),
            "YYYY",
            seq.getPaddingZeros(),
            seq.getCurrentNumber(),
            seq.formatPreview()
        );
    }
}
