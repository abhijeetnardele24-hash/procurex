package com.procurex.requisition.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.approval.service.ApprovalService;
import com.procurex.audit.service.AuditService;
import com.procurex.catalog.domain.CatalogItem;
import com.procurex.catalog.domain.Category;
import com.procurex.catalog.domain.UnitOfMeasure;
import com.procurex.catalog.repository.CatalogItemRepository;
import com.procurex.catalog.repository.CategoryRepository;
import com.procurex.catalog.repository.UnitOfMeasureRepository;
import com.procurex.catalog.service.CatalogService;
import com.procurex.common.context.TenantContext;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.UserRepository;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.Location;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.LocationRepository;
import com.procurex.organization.service.NumberingSequenceService;
import com.procurex.requisition.domain.Requisition;
import com.procurex.requisition.domain.RequisitionAttachment;
import com.procurex.requisition.domain.RequisitionLine;
import com.procurex.requisition.domain.RequisitionVersion;
import com.procurex.requisition.dto.RequisitionDtos.*;
import com.procurex.requisition.repository.RequisitionAttachmentRepository;
import com.procurex.requisition.repository.RequisitionLineRepository;
import com.procurex.requisition.repository.RequisitionRepository;
import com.procurex.requisition.repository.RequisitionVersionRepository;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RequisitionService {

    private final RequisitionRepository requisitionRepository;
    private final RequisitionLineRepository requisitionLineRepository;
    private final RequisitionAttachmentRepository attachmentRepository;
    private final RequisitionVersionRepository versionRepository;
    private final CategoryRepository categoryRepository;
    private final UnitOfMeasureRepository unitOfMeasureRepository;
    private final CatalogItemRepository catalogItemRepository;
    private final DepartmentRepository departmentRepository;
    private final LocationRepository locationRepository;
    private final UserRepository userRepository;
    private final CatalogService catalogService;
    private final NumberingSequenceService numberingSequenceService;
    private final AuditService auditService;
    private final ApprovalService approvalService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public RequisitionService(RequisitionRepository requisitionRepository,
                              RequisitionLineRepository requisitionLineRepository,
                              RequisitionAttachmentRepository attachmentRepository,
                              RequisitionVersionRepository versionRepository,
                              CategoryRepository categoryRepository,
                              UnitOfMeasureRepository unitOfMeasureRepository,
                              CatalogItemRepository catalogItemRepository,
                              DepartmentRepository departmentRepository,
                              LocationRepository locationRepository,
                              UserRepository userRepository,
                              CatalogService catalogService,
                              NumberingSequenceService numberingSequenceService,
                              AuditService auditService,
                              ApprovalService approvalService) {
        this.requisitionRepository = requisitionRepository;
        this.requisitionLineRepository = requisitionLineRepository;
        this.attachmentRepository = attachmentRepository;
        this.versionRepository = versionRepository;
        this.categoryRepository = categoryRepository;
        this.unitOfMeasureRepository = unitOfMeasureRepository;
        this.catalogItemRepository = catalogItemRepository;
        this.departmentRepository = departmentRepository;
        this.locationRepository = locationRepository;
        this.userRepository = userRepository;
        this.catalogService = catalogService;
        this.numberingSequenceService = numberingSequenceService;
        this.auditService = auditService;
        this.approvalService = approvalService;
    }

    private UUID getTenantId() {
        UUID tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Organization context missing");
        }
        return tenantId;
    }

    // --- Draft Creation (FR-REQ-001, FR-REQ-002, FR-REQ-003, FR-REQ-011) ---

    @Transactional
    public RequisitionDetailResponse createDraftRequisition(RequisitionCreateRequest request, UUID requesterId) {
        UUID orgId = getTenantId();

        Department department = departmentRepository.findByIdAndOrganizationId(request.departmentId(), orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Department not found: " + request.departmentId()));
        if (!"ACTIVE".equals(department.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Department is inactive");
        }

        if (request.locationId() != null) {
            Location location = locationRepository.findByOrganizationIdAndId(orgId, request.locationId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Location not found: " + request.locationId()));
            if (!"ACTIVE".equals(location.getStatus())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Location is inactive");
            }
        }

        // FR-REQ-011: Sequential org-specific reference number (REQ-YYYY-XXXXX)
        String reqNumber = numberingSequenceService.nextFormattedNumber(orgId, "REQUISITION");
        while (requisitionRepository.existsByOrgIdAndRequisitionNumber(orgId, reqNumber)) {
            reqNumber = numberingSequenceService.nextFormattedNumber(orgId, "REQUISITION");
        }

        Requisition requisition = new Requisition(
                orgId,
                reqNumber,
                request.title().trim(),
                requesterId,
                request.departmentId(),
                request.locationId(),
                request.requiredByDate(),
                request.justification().trim(),
                request.currency()
        );

        // Process line items
        BigDecimal grandTotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (request.lines() != null && !request.lines().isEmpty()) {
            int lineNum = 1;
            for (RequisitionLineInput lineIn : request.lines()) {
                RequisitionLine line = buildRequisitionLine(orgId, lineNum++, lineIn);
                requisition.addLine(line);
                grandTotal = grandTotal.add(line.getLineTotal());
            }
        }
        requisition.setTotalAmount(grandTotal);

        Requisition saved = requisitionRepository.save(requisition);

        auditService.logEvent(
                orgId,
                requesterId != null ? requesterId.toString() : "SYSTEM",
                "REQUISITION_CREATED",
                "REQUISITION",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("requisitionNumber", saved.getRequisitionNumber(), "totalAmount", saved.getTotalAmount())
        );

        return mapDetail(saved);
    }

    // --- Save and Edit Draft (FR-REQ-006) ---

    @Transactional
    public RequisitionDetailResponse updateDraftRequisition(UUID id, RequisitionUpdateRequest request, UUID requesterId) {
        UUID orgId = getTenantId();
        Requisition req = requisitionRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Requisition not found"));

        if (!"DRAFT".equals(req.getStatus()) && !"RETURNED_FOR_CORRECTION".equals(req.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only DRAFT or RETURNED requisitions can be edited. Current status: " + req.getStatus());
        }
        assertRequesterOrAdmin(req, requesterId, "edit");

        Department department = departmentRepository.findByIdAndOrganizationId(request.departmentId(), orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Department not found: " + request.departmentId()));
        if (!"ACTIVE".equals(department.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Department is inactive");
        }

        req.setTitle(request.title().trim());
        req.setDepartmentId(request.departmentId());
        req.setLocationId(request.locationId());
        req.setRequiredByDate(request.requiredByDate());
        req.setJustification(request.justification().trim());
        req.setCurrency(request.currency().toUpperCase());

        // Replace lines
        req.getLines().clear();
        requisitionRepository.saveAndFlush(req);
        BigDecimal grandTotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (request.lines() != null) {
            int lineNum = 1;
            for (RequisitionLineInput lineIn : request.lines()) {
                RequisitionLine line = buildRequisitionLine(orgId, lineNum++, lineIn);
                req.addLine(line);
                grandTotal = grandTotal.add(line.getLineTotal());
            }
        }
        req.setTotalAmount(grandTotal);
        req.setUpdatedAt(Instant.now());

        Requisition saved = requisitionRepository.save(req);
        approvalService.invalidateApprovalsOnMaterialChange(saved.getId(), requesterId);

        auditService.logEvent(
                orgId,
                requesterId != null ? requesterId.toString() : "SYSTEM",
                "REQUISITION_UPDATED",
                "REQUISITION",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("requisitionNumber", saved.getRequisitionNumber(), "totalAmount", saved.getTotalAmount())
        );

        return mapDetail(saved);
    }

    // --- Fixed-Precision Calculation (FR-REQ-004) ---

    public CalculateTotalsResponse calculateTotals(CalculateTotalsRequest request) {
        List<LineTotalResult> results = new ArrayList<>();
        BigDecimal grandTotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (CalculateLineInput line : request.lines()) {
            BigDecimal qty = line.quantity() != null ? line.quantity() : BigDecimal.ZERO;
            BigDecimal price = line.estimatedUnitPrice() != null ? line.estimatedUnitPrice() : BigDecimal.ZERO;
            BigDecimal lineTotal = qty.multiply(price).setScale(2, RoundingMode.HALF_UP);

            results.add(new LineTotalResult(line.lineNumber(), qty, price, lineTotal));
            grandTotal = grandTotal.add(lineTotal);
        }

        return new CalculateTotalsResponse(results, grandTotal);
    }

    // --- Validation Before Submission (FR-REQ-007) ---

    @Transactional(readOnly = true)
    public ValidationResultResponse validateRequisition(UUID id) {
        UUID orgId = getTenantId();
        Requisition req = requisitionRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Requisition not found"));

        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        if (req.getLines() == null || req.getLines().isEmpty()) {
            errors.add("Requisition must contain at least one line item");
        } else {
            for (RequisitionLine line : req.getLines()) {
                if (line.getQuantity() == null || line.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                    errors.add("Line " + line.getLineNumber() + ": Quantity must be greater than zero");
                }
                if (line.getEstimatedUnitPrice() == null || line.getEstimatedUnitPrice().compareTo(BigDecimal.ZERO) <= 0) {
                    errors.add("Line " + line.getLineNumber() + ": Estimated unit price must be greater than zero");
                }

                UnitOfMeasure uom = unitOfMeasureRepository.findByOrgIdAndId(orgId, line.getUomId()).orElse(null);
                if (uom == null || !"ACTIVE".equals(uom.getStatus())) {
                    errors.add("Line " + line.getLineNumber() + ": Unit of measure is invalid or inactive");
                } else if (!uom.isAllowFractions() && line.getQuantity().stripTrailingZeros().scale() > 0) {
                    errors.add("Line " + line.getLineNumber() + ": Unit of measure '" + uom.getCode() + "' requires whole numbers");
                }

                Category cat = categoryRepository.findByOrgIdAndId(orgId, line.getCategoryId()).orElse(null);
                if (cat == null || !"ACTIVE".equals(cat.getStatus())) {
                    errors.add("Line " + line.getLineNumber() + ": Category is invalid or inactive");
                }
            }
        }

        if (req.getRequiredByDate() == null) {
            errors.add("Required-by date is mandatory");
        } else if (req.getRequiredByDate().isBefore(LocalDate.now())) {
            errors.add("Required-by date cannot be in the past");
        }

        if (req.getJustification() == null || req.getJustification().trim().isEmpty()) {
            errors.add("Business justification is mandatory");
        }

        if (req.getTotalAmount() == null || req.getTotalAmount().compareTo(BigDecimal.ZERO) <= 0) {
            errors.add("Requisition total amount must be greater than zero");
        }

        return new ValidationResultResponse(errors.isEmpty(), errors, warnings);
    }

    // --- Submission and Version Snapshot (FR-REQ-008) ---

    @Transactional
    public RequisitionDetailResponse submitRequisition(UUID id, UUID requesterId) {
        UUID orgId = getTenantId();
        Requisition req = requisitionRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Requisition not found"));

        if (!"DRAFT".equals(req.getStatus()) && !"RETURNED_FOR_CORRECTION".equals(req.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot submit requisition in status: " + req.getStatus());
        }
        assertRequesterOrAdmin(req, requesterId, "submit");

        // Run validation
        ValidationResultResponse validation = validateRequisition(id);
        if (!validation.valid()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Validation failed: " + String.join(", ", validation.errors()));
        }

        req.setStatus("SUBMITTED");
        req.setSubmissionDate(Instant.now());
        req.setReturnComment(null);

        // Snapshot current state in requisition_versions (FR-REQ-008, FR-APR-006)
        try {
            Map<String, Object> snapshot = new HashMap<>();
            snapshot.put("requisitionNumber", req.getRequisitionNumber());
            snapshot.put("title", req.getTitle());
            snapshot.put("totalAmount", req.getTotalAmount());
            snapshot.put("currency", req.getCurrency());
            snapshot.put("departmentId", req.getDepartmentId());
            snapshot.put("requiredByDate", req.getRequiredByDate().toString());
            snapshot.put("lines", req.getLines().stream().map(l -> Map.of(
                    "lineNumber", l.getLineNumber(),
                    "description", l.getDescription(),
                    "quantity", l.getQuantity(),
                    "unitPrice", l.getEstimatedUnitPrice(),
                    "lineTotal", l.getLineTotal()
            )).toList());

            String snapshotJson = objectMapper.writeValueAsString(snapshot);
            RequisitionVersion version = new RequisitionVersion(
                    orgId, req.getId(), req.getVersion(), snapshotJson, requesterId, "Submitted for approval"
            );
            versionRepository.save(version);
        } catch (Exception e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to create version snapshot");
        }

        Requisition saved = requisitionRepository.save(req);
        approvalService.generateApprovalWorkflow(saved);

        auditService.logEvent(
                orgId,
                requesterId != null ? requesterId.toString() : "SYSTEM",
                "REQUISITION_SUBMITTED",
                "REQUISITION",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("requisitionNumber", saved.getRequisitionNumber(), "version", saved.getVersion(), "totalAmount", saved.getTotalAmount())
        );

        return mapDetail(saved);
    }

    // --- Return for Correction (FR-REQ-009) ---

    @Transactional
    public RequisitionDetailResponse returnRequisition(UUID id, RequisitionReturnRequest request, UUID actorId) {
        UUID orgId = getTenantId();
        Requisition req = requisitionRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Requisition not found"));

        if (!"SUBMITTED".equals(req.getStatus()) && !"UNDER_APPROVAL".equals(req.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot return requisition in status: " + req.getStatus());
        }

        if (request.comment() == null || request.comment().trim().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mandatory comment required when returning requisition for correction");
        }

        req.setStatus("RETURNED_FOR_CORRECTION");
        req.setReturnComment(request.comment().trim());
        req.setVersion(req.getVersion() + 1); // Next submission will be next version

        Requisition saved = requisitionRepository.save(req);

        auditService.logEvent(
                orgId,
                actorId != null ? actorId.toString() : "SYSTEM",
                "REQUISITION_RETURNED",
                "REQUISITION",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("requisitionNumber", saved.getRequisitionNumber(), "comment", request.comment().trim())
        );

        return mapDetail(saved);
    }

    // --- Cancellation Rules (FR-REQ-010) ---

    @Transactional
    public RequisitionDetailResponse cancelRequisition(UUID id, RequisitionCancelRequest request, UUID actorId, boolean isManager) {
        UUID orgId = getTenantId();
        Requisition req = requisitionRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Requisition not found"));

        if ("CANCELLED".equals(req.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Requisition is already cancelled");
        }

        // Requester can cancel DRAFT or RETURNED. Approved/Submitted cancellation requires manager role
        if ("APPROVED".equals(req.getStatus()) || "UNDER_APPROVAL".equals(req.getStatus())) {
            if (!isManager) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Only authorized managers can cancel an approved or under-approval requisition");
            }
        } else if (!isManager) {
            assertRequesterOrAdmin(req, actorId, "cancel");
        }

        req.setStatus("CANCELLED");
        req.setCancelledDate(Instant.now());
        req.setCancellationReason(request.reason().trim());

        Requisition saved = requisitionRepository.save(req);

        auditService.logEvent(
                orgId,
                actorId != null ? actorId.toString() : "SYSTEM",
                "REQUISITION_CANCELLED",
                "REQUISITION",
                saved.getId().toString(),
                "SUCCESS",
                Map.of("requisitionNumber", saved.getRequisitionNumber(), "reason", request.reason().trim())
        );

        return mapDetail(saved);
    }

    // --- Bounded Search and Filter (FR-REQ-012) ---

    @Transactional(readOnly = true)
    public Page<RequisitionResponse> searchRequisitions(String refNumber, String status, UUID departmentId,
                                                        UUID requesterId, LocalDate fromDate, LocalDate toDate,
                                                        BigDecimal minAmount, BigDecimal maxAmount,
                                                        Pageable pageable) {
        UUID orgId = getTenantId();

        Specification<Requisition> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("orgId"), orgId));

            if (refNumber != null && !refNumber.isBlank()) {
                predicates.add(cb.like(cb.upper(root.get("requisitionNumber")), "%" + refNumber.trim().toUpperCase() + "%"));
            }
            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            if (departmentId != null) {
                predicates.add(cb.equal(root.get("departmentId"), departmentId));
            }
            if (requesterId != null) {
                predicates.add(cb.equal(root.get("requesterId"), requesterId));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("requiredByDate"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("requiredByDate"), toDate));
            }
            if (minAmount != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("totalAmount"), minAmount));
            }
            if (maxAmount != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("totalAmount"), maxAmount));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Requisition> page = requisitionRepository.findAll(spec, pageable);
        return page.map(this::mapSummary);
    }

    @Transactional(readOnly = true)
    public RequisitionDetailResponse getRequisition(UUID id) {
        UUID orgId = getTenantId();
        Requisition req = requisitionRepository.findByOrgIdAndId(orgId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Requisition not found"));
        return mapDetail(req);
    }

    // --- Helper Line Builder ---

    private RequisitionLine buildRequisitionLine(UUID orgId, int lineNum, RequisitionLineInput input) {
        Category category = categoryRepository.findByOrgIdAndId(orgId, input.categoryId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Category not found: " + input.categoryId()));
        if (!"ACTIVE".equals(category.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Category is inactive: " + category.getCode());
        }

        UnitOfMeasure uom = unitOfMeasureRepository.findByOrgIdAndId(orgId, input.uomId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Unit of measure not found: " + input.uomId()));
        if (!"ACTIVE".equals(uom.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unit of measure is inactive: " + uom.getCode());
        }

        // Validate quantity fractional rules (FR-CAT-003)
        if (!uom.isAllowFractions() && input.quantity().stripTrailingZeros().scale() > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Unit of measure '" + uom.getCode() + "' requires whole numbers; fractional quantity not allowed for line " + lineNum);
        }

        if (input.catalogItemId() != null) {
            CatalogItem item = catalogItemRepository.findByOrgIdAndId(orgId, input.catalogItemId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Catalog item not found: " + input.catalogItemId()));
            if (!"ACTIVE".equals(item.getStatus())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Catalog item is inactive: " + item.getSku());
            }
        }

        return new RequisitionLine(
                lineNum,
                input.categoryId(),
                input.catalogItemId(),
                input.description().trim(),
                input.quantity(),
                input.uomId(),
                input.estimatedUnitPrice(),
                input.specifications()
        );
    }

    // --- Helper Mappers ---

    private RequisitionResponse mapSummary(Requisition req) {
        String requesterName = userRepository.findById(req.getRequesterId())
                .map(User::getFullName).orElse("Unknown");
        String deptName = departmentRepository.findById(req.getDepartmentId())
                .map(Department::getName).orElse("Unknown");

        return new RequisitionResponse(
                req.getId(), req.getOrgId(), req.getRequisitionNumber(), req.getTitle(),
                req.getRequesterId(), requesterName, req.getDepartmentId(), deptName,
                req.getLocationId(), req.getRequiredByDate(), req.getJustification(),
                req.getCurrency(), req.getTotalAmount(), req.getStatus(), req.getVersion(),
                req.getLines().size(), req.getSubmissionDate(), req.getApprovedDate(),
                req.getCancelledDate(), req.getReturnComment(), req.getCreatedAt(), req.getUpdatedAt()
        );
    }

    private RequisitionDetailResponse mapDetail(Requisition req) {
        User requester = userRepository.findById(req.getRequesterId()).orElse(null);
        Department dept = departmentRepository.findById(req.getDepartmentId()).orElse(null);
        Location loc = req.getLocationId() != null ? locationRepository.findById(req.getLocationId()).orElse(null) : null;

        List<RequisitionLineOutput> lineOutputs = req.getLines().stream().map(line -> {
            Category cat = categoryRepository.findById(line.getCategoryId()).orElse(null);
            UnitOfMeasure uom = unitOfMeasureRepository.findById(line.getUomId()).orElse(null);
            CatalogItem item = line.getCatalogItemId() != null ? catalogItemRepository.findById(line.getCatalogItemId()).orElse(null) : null;

            return new RequisitionLineOutput(
                    line.getId(), line.getLineNumber(), line.getCategoryId(),
                    cat != null ? cat.getCode() : "", cat != null ? cat.getName() : "",
                    line.getCatalogItemId(), item != null ? item.getSku() : null,
                    line.getDescription(), line.getQuantity(), line.getUomId(),
                    uom != null ? uom.getCode() : "", uom != null ? uom.getName() : "",
                    line.getEstimatedUnitPrice(), line.getLineTotal(), line.getSpecifications()
            );
        }).toList();

        List<RequisitionAttachmentOutput> attOutputs = attachmentRepository
                .findByOrgIdAndRequisitionIdOrderByCreatedAtAsc(req.getOrgId(), req.getId())
                .stream()
                .map(att -> new RequisitionAttachmentOutput(
                        att.getId(), att.getFileName(), att.getFileSizeBytes(),
                        att.getMimeType(), att.getUploadedBy(), att.getCreatedAt()
                )).toList();

        return new RequisitionDetailResponse(
                req.getId(), req.getOrgId(), req.getRequisitionNumber(), req.getTitle(),
                req.getRequesterId(), requester != null ? requester.getFullName() : "Unknown",
                requester != null ? requester.getEmail() : "",
                req.getDepartmentId(), dept != null ? dept.getCode() : "", dept != null ? dept.getName() : "",
                req.getLocationId(), loc != null ? loc.getName() : null,
                req.getRequiredByDate(), req.getJustification(), req.getCurrency(),
                req.getTotalAmount(), req.getStatus(), req.getVersion(),
                req.getSubmissionDate(), req.getApprovedDate(), req.getCancelledDate(),
                req.getCancellationReason(), req.getReturnComment(),
                lineOutputs, attOutputs, req.getCreatedAt(), req.getUpdatedAt()
        );
    }

    private void assertRequesterOrAdmin(Requisition req, UUID actorId, String action) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMINISTRATOR".equals(a.getAuthority()))) {
            return;
        }
        if (actorId != null && req.getRequesterId() != null && !req.getRequesterId().equals(actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the originating requester or an administrator can " + action + " this requisition");
        }
    }
}
