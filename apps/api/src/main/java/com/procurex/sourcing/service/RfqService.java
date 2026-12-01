package com.procurex.sourcing.service;

import com.procurex.audit.service.AuditService;
import com.procurex.catalog.domain.UnitOfMeasure;
import com.procurex.catalog.repository.UnitOfMeasureRepository;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.User;
import com.procurex.organization.service.NumberingSequenceService;
import com.procurex.requisition.domain.Requisition;
import com.procurex.requisition.domain.RequisitionLine;
import com.procurex.requisition.repository.RequisitionRepository;
import com.procurex.sourcing.domain.*;
import com.procurex.sourcing.dto.RfqDtos.*;
import com.procurex.sourcing.repository.*;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.repository.VendorRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class RfqService {

    private final RfqRepository rfqRepository;
    private final RfqLineRepository rfqLineRepository;
    private final RfqVendorInvitationRepository invitationRepository;
    private final RfqClarificationRepository clarificationRepository;
    private final RfqDeadlineExtensionRepository deadlineExtensionRepository;
    private final VendorRepository vendorRepository;
    private final RequisitionRepository requisitionRepository;
    private final UnitOfMeasureRepository unitOfMeasureRepository;
    private final NumberingSequenceService numberingSequenceService;
    private final AuditService auditService;
    private final com.procurex.identity.repository.UserRepository userRepository;
    private final com.procurex.notification.service.NotificationService notificationService;

    @org.springframework.beans.factory.annotation.Autowired
    public RfqService(
            RfqRepository rfqRepository,
            RfqLineRepository rfqLineRepository,
            RfqVendorInvitationRepository invitationRepository,
            RfqClarificationRepository clarificationRepository,
            RfqDeadlineExtensionRepository deadlineExtensionRepository,
            VendorRepository vendorRepository,
            RequisitionRepository requisitionRepository,
            UnitOfMeasureRepository unitOfMeasureRepository,
            NumberingSequenceService numberingSequenceService,
            AuditService auditService,
            com.procurex.identity.repository.UserRepository userRepository,
            com.procurex.notification.service.NotificationService notificationService
    ) {
        this.rfqRepository = rfqRepository;
        this.rfqLineRepository = rfqLineRepository;
        this.invitationRepository = invitationRepository;
        this.clarificationRepository = clarificationRepository;
        this.deadlineExtensionRepository = deadlineExtensionRepository;
        this.vendorRepository = vendorRepository;
        this.requisitionRepository = requisitionRepository;
        this.unitOfMeasureRepository = unitOfMeasureRepository;
        this.numberingSequenceService = numberingSequenceService;
        this.auditService = auditService;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.procurex.vendor.repository.VendorUserRepository vendorUserRepository;

    public RfqService(
            RfqRepository rfqRepository,
            RfqLineRepository rfqLineRepository,
            RfqVendorInvitationRepository invitationRepository,
            RfqClarificationRepository clarificationRepository,
            RfqDeadlineExtensionRepository deadlineExtensionRepository,
            VendorRepository vendorRepository,
            RequisitionRepository requisitionRepository,
            UnitOfMeasureRepository unitOfMeasureRepository,
            NumberingSequenceService numberingSequenceService,
            AuditService auditService
    ) {
        this(rfqRepository, rfqLineRepository, invitationRepository, clarificationRepository,
                deadlineExtensionRepository, vendorRepository, requisitionRepository,
                unitOfMeasureRepository, numberingSequenceService, auditService, null, null);
    }

    @Transactional
    public RfqDetailDto createStandaloneRfq(UUID orgId, CreateRfqRequest req, UUID actorId) {
        if (!req.responseDeadline().isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Response deadline must be in the future");
        }

        String rfqNumber = numberingSequenceService.nextFormattedNumber(orgId, "RFQ");
        Rfq rfq = new Rfq(orgId, rfqNumber, req.title().trim(), req.responseDeadline(), actorId);
        rfq.setDescription(req.description());
        if (req.currency() != null && !req.currency().isBlank()) {
            rfq.setCurrency(req.currency().trim().toUpperCase());
        }
        rfq.setDeliveryRequirements(req.deliveryRequirements());
        rfq.setCommercialTerms(req.commercialTerms());
        rfq.setContactName(req.contactName());
        rfq.setContactEmail(req.contactEmail());
        rfq = rfqRepository.save(rfq);

        int lineNum = 1;
        for (RfqLineRequest lr : req.lines()) {
            RfqLine line = new RfqLine(lineNum++, lr.description().trim(), lr.quantity(), lr.unitOfMeasure().trim());
            line.setCategoryId(lr.categoryId());
            line.setTargetUnitPrice(lr.targetUnitPrice());
            line.setSpecifications(lr.specifications());
            rfq.addLine(line);
        }
        rfq = rfqRepository.save(rfq);

        if (req.initialVendorIds() != null && !req.initialVendorIds().isEmpty()) {
            inviteVendorsInternal(rfq, req.initialVendorIds(), actorId);
        }

        auditService.recordEvent(
                orgId,
                "RFQ_CREATED",
                actorId,
                null,
                "ADMINISTRATOR",
                "Rfq",
                rfq.getId().toString(),
                "CREATE",
                "SUCCESS",
                "Created RFQ " + rfq.getRfqNumber() + " with " + rfq.getLines().size() + " lines",
                null
        );

        return toDetailDto(rfq);
    }

    @Transactional
    public RfqDetailDto createRfqFromRequisition(UUID orgId, CreateRfqFromRequisitionRequest req, UUID actorId) {
        Requisition requisition = requisitionRepository.findByOrgIdAndId(orgId, req.requisitionId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Requisition not found"));

        if (!"APPROVED".equalsIgnoreCase(requisition.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "RFQ can only be created from an APPROVED requisition");
        }

        if (!req.responseDeadline().isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Response deadline must be in the future");
        }

        String rfqNumber = numberingSequenceService.nextFormattedNumber(orgId, "RFQ");
        Rfq rfq = new Rfq(orgId, rfqNumber, req.title().trim(), req.responseDeadline(), actorId);
        rfq.setRequisitionId(requisition.getId());
        rfq.setCurrency(requisition.getCurrency());
        rfq.setDescription("Sourcing event for requisition " + requisition.getRequisitionNumber());
        rfq.setDeliveryRequirements(req.deliveryRequirements());
        rfq.setCommercialTerms(req.commercialTerms());
        rfq = rfqRepository.save(rfq);

        int lineNum = 1;
        for (RequisitionLine rl : requisition.getLines()) {
            String uom = "UNIT";
            if (rl.getUomId() != null) {
                uom = unitOfMeasureRepository.findById(rl.getUomId())
                        .map(UnitOfMeasure::getCode)
                        .orElse("UNIT");
            }
            if (uom.length() > 20) {
                uom = uom.substring(0, 20);
            }
            RfqLine line = new RfqLine(lineNum++, rl.getDescription(), rl.getQuantity(), uom);
            line.setCategoryId(rl.getCategoryId());
            line.setTargetUnitPrice(rl.getEstimatedUnitPrice());
            if (rl.getSpecifications() != null) {
                line.setSpecifications(rl.getSpecifications().toString());
            }
            rfq.addLine(line);
        }
        rfq = rfqRepository.save(rfq);

        if (req.initialVendorIds() != null && !req.initialVendorIds().isEmpty()) {
            inviteVendorsInternal(rfq, req.initialVendorIds(), actorId);
        }

        auditService.recordEvent(
                orgId,
                "RFQ_CREATED_FROM_REQUISITION",
                actorId,
                null,
                "ADMINISTRATOR",
                "Rfq",
                rfq.getId().toString(),
                "CREATE",
                "SUCCESS",
                "Created RFQ " + rfq.getRfqNumber() + " from approved requisition " + requisition.getRequisitionNumber(),
                null
        );

        return toDetailDto(rfq);
    }

    @Transactional
    public RfqDetailDto inviteVendors(UUID orgId, UUID rfqId, List<UUID> vendorIds, UUID actorId) {
        Rfq rfq = getRfqOrThrow(rfqId, orgId);

        if (rfq.getStatus() == RfqStatus.CLOSED || rfq.getStatus() == RfqStatus.CANCELLED || rfq.getStatus() == RfqStatus.AWARDED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot invite vendors to an RFQ in status: " + rfq.getStatus());
        }

        inviteVendorsInternal(rfq, vendorIds, actorId);
        if (rfq.getStatus() == RfqStatus.OPEN) {
            notifyInvitedVendors(orgId, rfq, vendorIds);
        }
        return toDetailDto(rfq);
    }

    private void inviteVendorsInternal(Rfq rfq, List<UUID> vendorIds, UUID actorId) {
        for (UUID vendorId : vendorIds) {
            if (invitationRepository.existsByRfqIdAndVendorId(rfq.getId(), vendorId)) {
                continue; // Already invited
            }

            Vendor vendor = vendorRepository.findByIdAndOrganizationId(vendorId, rfq.getOrgId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor not found: " + vendorId));

            // FR-RFQ-004: Validate vendor is ACTIVE and APPROVED
            if (!"APPROVED".equalsIgnoreCase(vendor.getStatus())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Vendor " + vendor.getLegalName() + " is not APPROVED (status: " + vendor.getStatus() + "). Only approved active vendors can be invited.");
            }

            String token = UUID.randomUUID().toString().replace("-", "");
            RfqVendorInvitation invitation = new RfqVendorInvitation(rfq, vendorId, token);
            rfq.addInvitation(invitation);
        }
        rfqRepository.save(rfq);

        auditService.recordEvent(
                rfq.getOrgId(),
                "RFQ_VENDORS_INVITED",
                actorId,
                null,
                "ADMINISTRATOR",
                "Rfq",
                rfq.getId().toString(),
                "INVITE",
                "SUCCESS",
                "Invited " + vendorIds.size() + " vendors to RFQ " + rfq.getRfqNumber(),
                null
        );
    }

    @Transactional
    public RfqDetailDto publishRfq(UUID orgId, UUID rfqId, UUID actorId) {
        Rfq rfq = getRfqOrThrow(rfqId, orgId);

        if (rfq.getStatus() != RfqStatus.DRAFT && rfq.getStatus() != RfqStatus.SCHEDULED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only DRAFT or SCHEDULED RFQs can be published (current: " + rfq.getStatus() + ")");
        }

        // FR-RFQ-005: Validate response deadline > issue time and at least 1 invited vendor
        if (!rfq.getResponseDeadline().isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Response deadline must be in the future before publication");
        }

        if (rfq.getInvitations().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot publish RFQ without at least one invited eligible vendor");
        }

        rfq.setStatus(RfqStatus.OPEN);
        rfq.setIssueDate(Instant.now());
        rfq.setUpdatedAt(Instant.now());
        rfq = rfqRepository.save(rfq);

        auditService.recordEvent(
                orgId,
                "RFQ_PUBLISHED",
                actorId,
                null,
                "ADMINISTRATOR",
                "Rfq",
                rfq.getId().toString(),
                "PUBLISH",
                "SUCCESS",
                "Published RFQ " + rfq.getRfqNumber() + " with " + rfq.getInvitations().size() + " invited vendors",
                null
        );

        List<UUID> invitedVendorIds = rfq.getInvitations().stream()
                .map(RfqVendorInvitation::getVendorId)
                .toList();
        notifyInvitedVendors(orgId, rfq, invitedVendorIds);

        return toDetailDto(rfq);
    }

    private void notifyInvitedVendors(UUID orgId, Rfq rfq, List<UUID> vendorIds) {
        if (notificationService == null || vendorUserRepository == null || vendorIds == null) {
            return;
        }
        for (UUID vendorId : vendorIds) {
            vendorUserRepository.findByVendorId(vendorId).forEach(vu ->
                    notificationService.sendInAppNotification(
                            orgId,
                            vu.getUserId(),
                            "RFQ Invitation Received",
                            "You have been invited to quote on " + rfq.getRfqNumber() + " (" + rfq.getTitle() + ").",
                            "RFQ_INVITED",
                            "RFQ",
                            rfq.getId().toString()
                    )
            );
        }
    }

    @Transactional
    public RfqDetailDto updateRfqStatus(UUID orgId, UUID rfqId, RfqStatus newStatus, String reason, UUID actorId) {
        Rfq rfq = getRfqOrThrow(rfqId, orgId);

        // Guarded state transitions (FR-RFQ-006)
        validateTransition(rfq.getStatus(), newStatus);

        rfq.setStatus(newStatus);
        rfq.setUpdatedAt(Instant.now());
        rfq = rfqRepository.save(rfq);

        auditService.recordEvent(
                orgId,
                "RFQ_STATUS_CHANGED",
                actorId,
                null,
                "ADMINISTRATOR",
                "Rfq",
                rfq.getId().toString(),
                "UPDATE_STATUS",
                "SUCCESS",
                "Transitioned RFQ " + rfq.getRfqNumber() + " to " + newStatus + (reason != null ? " (" + reason + ")" : ""),
                null
        );

        if ((newStatus == RfqStatus.CLOSED || newStatus == RfqStatus.CANCELLED || newStatus == RfqStatus.NO_AWARD)
                && notificationService != null && vendorUserRepository != null && rfq.getInvitations() != null) {
            String eventType = "RFQ_" + newStatus.name();
            String title = switch (newStatus) {
                case CLOSED -> "RFQ Closed: " + rfq.getRfqNumber();
                case CANCELLED -> "RFQ Cancelled: " + rfq.getRfqNumber();
                case NO_AWARD -> "RFQ Closed Without Award: " + rfq.getRfqNumber();
                default -> "RFQ Updated: " + rfq.getRfqNumber();
            };
            String message = switch (newStatus) {
                case CLOSED -> "Sourcing event " + rfq.getRfqNumber() + " (" + rfq.getTitle() + ") has closed and entered bid review.";
                case CANCELLED -> "Sourcing event " + rfq.getRfqNumber() + " (" + rfq.getTitle() + ") has been cancelled.";
                case NO_AWARD -> "Sourcing event " + rfq.getRfqNumber() + " (" + rfq.getTitle() + ") has concluded with no award.";
                default -> "Sourcing event " + rfq.getRfqNumber() + " status changed to " + newStatus + ".";
            };
            final String rfqIdStr = rfq.getId().toString();
            for (RfqVendorInvitation inv : rfq.getInvitations()) {
                vendorUserRepository.findByVendorId(inv.getVendorId()).forEach(vu ->
                        notificationService.sendInAppNotificationIdempotent(
                                orgId,
                                vu.getUserId(),
                                title,
                                message,
                                eventType,
                                "RFQ",
                                rfqIdStr
                        )
                );
            }
        }

        return toDetailDto(rfq);
    }

    private void validateTransition(RfqStatus from, RfqStatus to) {
        if (from == to) return;
        boolean allowed = switch (from) {
            case DRAFT -> to == RfqStatus.SCHEDULED || to == RfqStatus.OPEN || to == RfqStatus.CANCELLED;
            case SCHEDULED -> to == RfqStatus.OPEN || to == RfqStatus.CANCELLED;
            case OPEN -> to == RfqStatus.CLOSED || to == RfqStatus.CANCELLED;
            case CLOSED -> to == RfqStatus.EVALUATING || to == RfqStatus.CANCELLED || to == RfqStatus.NO_AWARD;
            case EVALUATING -> to == RfqStatus.AWARDED || to == RfqStatus.NO_AWARD || to == RfqStatus.CANCELLED;
            case AWARDED, NO_AWARD, CANCELLED -> false;
        };

        if (!allowed) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Illegal RFQ state transition from " + from + " to " + to);
        }
    }

    @Transactional
    public RfqDetailDto extendDeadline(UUID orgId, UUID rfqId, ExtendDeadlineRequest req, UUID actorId) {
        Rfq rfq = getRfqOrThrow(rfqId, orgId);

        if (rfq.getStatus() != RfqStatus.OPEN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Can only extend deadline for an OPEN RFQ");
        }

        if (!req.newDeadline().isAfter(rfq.getResponseDeadline())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "New deadline must be later than current deadline");
        }

        Instant prevDeadline = rfq.getResponseDeadline();
        rfq.setResponseDeadline(req.newDeadline());
        rfq.setUpdatedAt(Instant.now());
        rfq = rfqRepository.save(rfq);

        RfqDeadlineExtension extension = new RfqDeadlineExtension(rfq, prevDeadline, req.newDeadline(), req.reason().trim(), actorId);
        deadlineExtensionRepository.save(extension);

        auditService.recordEvent(
                orgId,
                "RFQ_DEADLINE_EXTENDED",
                actorId,
                null,
                "ADMINISTRATOR",
                "Rfq",
                rfq.getId().toString(),
                "EXTEND_DEADLINE",
                "SUCCESS",
                "Extended deadline for " + rfq.getRfqNumber() + " to " + req.newDeadline() + ". Reason: " + req.reason(),
                null
        );

        return toDetailDto(rfq);
    }

    @Transactional
    public RfqClarificationDto addClarification(UUID orgId, UUID rfqId, CreateClarificationRequest req, UUID actorId) {
        Rfq rfq = getRfqOrThrow(rfqId, orgId);

        if (rfq.getStatus() != RfqStatus.OPEN && rfq.getStatus() != RfqStatus.SCHEDULED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Clarifications can only be published while RFQ is open or scheduled");
        }

        if (!req.isBroadcast() && req.vendorId() != null) {
            if (!invitationRepository.existsByRfqIdAndVendorId(rfq.getId(), req.vendorId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Selected vendor is not invited to this RFQ");
            }
        }

        RfqClarification clarification = new RfqClarification(
                rfq,
                actorId,
                req.isBroadcast() ? null : req.vendorId(),
                req.subject().trim(),
                req.message().trim(),
                req.isBroadcast()
        );
        clarification = clarificationRepository.save(clarification);

        auditService.recordEvent(
                orgId,
                "RFQ_CLARIFICATION_POSTED",
                actorId,
                null,
                "ADMINISTRATOR",
                "Rfq",
                rfq.getId().toString(),
                "POST_CLARIFICATION",
                "SUCCESS",
                "Clarification posted for " + rfq.getRfqNumber() + ": " + req.subject(),
                null
        );

        return new RfqClarificationDto(
                clarification.getId(),
                rfq.getId(),
                clarification.getSenderId(),
                clarification.getVendorId(),
                clarification.getSubject(),
                clarification.getMessage(),
                clarification.isBroadcast(),
                clarification.getCreatedAt()
        );
    }

    @Transactional
    public RfqDetailDto amendRfq(UUID orgId, UUID rfqId, AmendRfqRequest req, UUID actorId) {
        Rfq rfq = getRfqOrThrow(rfqId, orgId);

        if (rfq.getStatus() != RfqStatus.OPEN && rfq.getStatus() != RfqStatus.SCHEDULED && rfq.getStatus() != RfqStatus.DRAFT) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot amend RFQ in status " + rfq.getStatus());
        }

        rfq.setTitle(req.title().trim());
        if (req.description() != null) rfq.setDescription(req.description().trim());
        if (req.deliveryRequirements() != null) rfq.setDeliveryRequirements(req.deliveryRequirements().trim());
        if (req.commercialTerms() != null) rfq.setCommercialTerms(req.commercialTerms().trim());

        if (req.lines() != null && !req.lines().isEmpty()) {
            rfq.getLines().clear();
            int lineNum = 1;
            for (RfqLineRequest lr : req.lines()) {
                RfqLine line = new RfqLine(lineNum++, lr.description().trim(), lr.quantity(), lr.unitOfMeasure().trim());
                line.setCategoryId(lr.categoryId());
                line.setTargetUnitPrice(lr.targetUnitPrice());
                line.setSpecifications(lr.specifications());
                rfq.addLine(line);
            }
        }

        rfq.setVersion(rfq.getVersion() + 1);
        rfq.setUpdatedAt(Instant.now());
        rfq = rfqRepository.save(rfq);

        auditService.recordEvent(
                orgId,
                "RFQ_AMENDED",
                actorId,
                null,
                "ADMINISTRATOR",
                "Rfq",
                rfq.getId().toString(),
                "AMEND",
                "SUCCESS",
                "Material amendment to " + rfq.getRfqNumber() + " (v" + rfq.getVersion() + "): " + req.amendmentReason(),
                null
        );

        return toDetailDto(rfq);
    }

    @Transactional(readOnly = true)
    public RfqDetailDto getRfq(UUID orgId, UUID rfqId) {
        return toDetailDto(getRfqOrThrow(rfqId, orgId));
    }

    @Transactional(readOnly = true)
    public Page<RfqSummaryDto> listRfqs(UUID orgId, RfqStatus status, Pageable pageable) {
        Page<Rfq> page = (status != null)
                ? rfqRepository.findByOrgIdAndStatus(orgId, status, pageable)
                : rfqRepository.findByOrgId(orgId, pageable);

        return page.map(this::toSummaryDto);
    }

    @Transactional(readOnly = true)
    public List<RfqSummaryDto> listRfqsForVendor(UUID vendorId) {
        return rfqRepository.findByInvitedVendorId(vendorId).stream()
                .map(this::toSummaryDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RfqClarificationDto> getClarifications(UUID orgId, UUID rfqId, UUID vendorId) {
        Rfq rfq = getRfqOrThrow(rfqId, orgId);
        List<RfqClarification> list;
        if (vendorId != null) {
            // Vendor sees broadcast messages or messages specifically targeted to them
            list = clarificationRepository.findByRfqIdOrderByCreatedAtAsc(rfq.getId()).stream()
                    .filter(c -> c.isBroadcast() || vendorId.equals(c.getVendorId()))
                    .toList();
        } else {
            // Internal staff sees all clarifications
            list = clarificationRepository.findByRfqIdOrderByCreatedAtAsc(rfq.getId());
        }

        return list.stream()
                .map(c -> new RfqClarificationDto(c.getId(), rfq.getId(), c.getSenderId(), c.getVendorId(), c.getSubject(), c.getMessage(), c.isBroadcast(), c.getCreatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public VendorRfqDetailResponse getVendorRfq(UUID orgId, UUID rfqId, UUID vendorId) {
        Rfq rfq = getRfqOrThrow(rfqId, orgId);

        RfqVendorInvitation invitation = rfq.getInvitations().stream()
                .filter(inv -> inv.getVendorId().equals(vendorId))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "Vendor is not authorized to view this RFQ"));

        String vendorName = vendorRepository.findById(vendorId).map(Vendor::getLegalName).orElse("My Organization");
        RfqVendorInvitationDto myInvDto = new RfqVendorInvitationDto(
                invitation.getId(),
                invitation.getVendorId(),
                vendorName,
                invitation.getStatus(),
                invitation.getInvitedAt()
        );

        List<VendorRfqLineDto> lines = rfq.getLines().stream()
                .map(l -> new VendorRfqLineDto(
                        l.getId(),
                        l.getLineNumber(),
                        l.getCategoryId(),
                        l.getDescription(),
                        l.getQuantity(),
                        l.getUnitOfMeasure(),
                        l.getSpecifications()
                ))
                .toList();

        List<RfqClarificationDto> clarifications = clarificationRepository
                .findPublicAndVendorClarifications(rfqId, vendorId)
                .stream()
                .map(c -> new RfqClarificationDto(c.getId(), rfq.getId(), c.getSenderId(), c.getVendorId(), c.getSubject(), c.getMessage(), c.isBroadcast(), c.getCreatedAt()))
                .toList();

        return new VendorRfqDetailResponse(
                rfq.getId(),
                rfq.getRfqNumber(),
                rfq.getTitle(),
                rfq.getDescription(),
                rfq.getCurrency(),
                rfq.getStatus(),
                rfq.getIssueDate(),
                rfq.getResponseDeadline(),
                rfq.getDeliveryRequirements(),
                rfq.getCommercialTerms(),
                rfq.getContactName(),
                rfq.getContactEmail(),
                rfq.getVersion(),
                lines,
                myInvDto,
                clarifications
        );
    }

    @Transactional
    public RfqDetailDto unsealBids(UUID orgId, UUID rfqId, User adminUser) {
        if (!adminUser.getRoles().contains(com.procurex.identity.domain.Role.ADMINISTRATOR)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only Procurement Administrators can unseal RFQ bids");
        }
        Rfq rfq = getRfqOrThrow(rfqId, orgId);

        // Can only unseal if CLOSED or response deadline has passed
        if (rfq.getStatus() != RfqStatus.CLOSED && Instant.now().isBefore(rfq.getResponseDeadline())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot unseal bids before RFQ response deadline has passed");
        }

        rfq.setStatus(RfqStatus.EVALUATING);
        rfq.setBidsUnsealedAt(Instant.now());
        rfq.setBidsUnsealedBy(adminUser.getId());
        rfq.setUpdatedAt(Instant.now());
        rfq = rfqRepository.save(rfq);

        if (notificationService != null && userRepository != null) {
            for (User approver : userRepository.findByOrganizationIdAndRolesContainingAndStatus(
                    orgId, com.procurex.identity.domain.Role.APPROVER, "ACTIVE")) {
                notificationService.sendInAppNotificationIdempotent(
                        orgId,
                        approver.getId(),
                        "RFQ Evaluation Ready: " + rfq.getRfqNumber(),
                        "Sealed bids for RFQ " + rfq.getRfqNumber() + " (" + rfq.getTitle() + ") have been unsealed for evaluation.",
                        "RFQ_EVALUATION_ASSIGNED",
                        "RFQ",
                        rfq.getId().toString()
                );
            }
        }

        auditService.recordEvent(
                orgId,
                "RFQ_BIDS_UNSEALED",
                adminUser.getId(),
                adminUser.getEmail(),
                "ADMINISTRATOR",
                "RFQ",
                rfq.getId().toString(),
                "UNSEAL_BIDS",
                "SUCCESS",
                "Controlled opening of sealed bids for RFQ " + rfq.getRfqNumber(),
                "{\"bidsUnsealedAt\":\"" + rfq.getBidsUnsealedAt() + "\"}"
        );

        return toDetailDto(rfq);
    }

    private Rfq getRfqOrThrow(UUID id, UUID orgId) {
        return rfqRepository.findByIdAndOrgId(id, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RFQ not found: " + id));
    }

    private RfqSummaryDto toSummaryDto(Rfq r) {
        return new RfqSummaryDto(
                r.getId(),
                r.getRfqNumber(),
                r.getTitle(),
                r.getCurrency(),
                r.getStatus(),
                r.getIssueDate(),
                r.getResponseDeadline(),
                r.getVersion(),
                r.getLines().size(),
                r.getInvitations().size(),
                r.getCreatedAt()
        );
    }

    private RfqDetailDto toDetailDto(Rfq r) {
        List<RfqLineDto> lines = r.getLines().stream()
                .map(l -> new RfqLineDto(l.getId(), l.getLineNumber(), l.getCategoryId(), l.getDescription(), l.getQuantity(), l.getUnitOfMeasure(), l.getTargetUnitPrice(), l.getSpecifications()))
                .toList();

        List<RfqVendorInvitationDto> invitations = r.getInvitations().stream()
                .map(inv -> {
                    String name = vendorRepository.findById(inv.getVendorId()).map(Vendor::getLegalName).orElse("Unknown Vendor");
                    return new RfqVendorInvitationDto(inv.getId(), inv.getVendorId(), name, inv.getStatus(), inv.getInvitedAt());
                })
                .toList();

        return new RfqDetailDto(
                r.getId(),
                r.getOrgId(),
                r.getRequisitionId(),
                r.getRfqNumber(),
                r.getTitle(),
                r.getDescription(),
                r.getCurrency(),
                r.getStatus(),
                r.getIssueDate(),
                r.getResponseDeadline(),
                r.getDeliveryRequirements(),
                r.getCommercialTerms(),
                r.getContactName(),
                r.getContactEmail(),
                r.getVersion(),
                r.getCreatedBy(),
                r.getCreatedAt(),
                r.getUpdatedAt(),
                lines,
                invitations
        );
    }
}
