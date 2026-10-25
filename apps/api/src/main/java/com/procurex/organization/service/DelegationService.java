package com.procurex.organization.service;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.UserRepository;
import com.procurex.organization.domain.Delegation;
import com.procurex.organization.dto.OrgDtos.*;
import com.procurex.organization.repository.DelegationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class DelegationService {

    private final DelegationRepository delegationRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public DelegationService(
        DelegationRepository delegationRepository,
        UserRepository userRepository,
        AuditService auditService
    ) {
        this.delegationRepository = delegationRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    public DelegationDto createDelegation(UUID organizationId, UUID delegatorUserId, CreateDelegationRequest req) {
        if (delegatorUserId.equals(req.delegateeUserId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot delegate authority to yourself");
        }

        if (!req.startTime().isBefore(req.endTime())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Delegation end time must be after start time");
        }

        User delegator = userRepository.findByIdAndOrganizationId(delegatorUserId, organizationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Delegator not found"));

        User delegatee = userRepository.findByIdAndOrganizationId(req.delegateeUserId(), organizationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Delegatee user not found in organization"));

        if (!"ACTIVE".equalsIgnoreCase(delegatee.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot delegate to an inactive or suspended user");
        }

        Delegation delegation = new Delegation(
            organizationId,
            delegatorUserId,
            req.delegateeUserId(),
            req.startTime(),
            req.endTime(),
            req.reason().trim()
        );

        Delegation saved = delegationRepository.save(delegation);

        auditService.logEvent(
            organizationId,
            delegator.getEmail(),
            "DELEGATION_CREATED",
            "DELEGATION",
            saved.getId().toString(),
            "SUCCESS",
            Map.of(
                "delegatorUserId", delegatorUserId.toString(),
                "delegateeUserId", req.delegateeUserId().toString(),
                "startTime", req.startTime().toString(),
                "endTime", req.endTime().toString(),
                "reason", req.reason().trim()
            )
        );

        return toDto(saved, delegator.getFullName(), delegatee.getFullName());
    }

    @Transactional(readOnly = true)
    public List<DelegationDto> listMyDelegations(UUID organizationId, UUID userId) {
        return delegationRepository.findByOrganizationIdAndDelegatorUserIdOrderByCreatedAtDesc(organizationId, userId).stream()
            .map(this::populateNamesAndToDto)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<DelegationDto> listDelegationsToMe(UUID organizationId, UUID userId) {
        return delegationRepository.findByOrganizationIdAndDelegateeUserIdOrderByCreatedAtDesc(organizationId, userId).stream()
            .map(this::populateNamesAndToDto)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<DelegationDto> listAllOrganizationDelegations(UUID organizationId) {
        return delegationRepository.findByOrganizationIdOrderByCreatedAtDesc(organizationId).stream()
            .map(this::populateNamesAndToDto)
            .toList();
    }

    public void revokeDelegation(UUID organizationId, UUID delegationId, UUID actorUserId, boolean isAdmin) {
        Delegation delegation = delegationRepository.findById(delegationId)
            .filter(d -> d.getOrganizationId().equals(organizationId))
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Delegation not found"));

        if (!isAdmin && !delegation.getDelegatorUserId().equals(actorUserId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the delegator or an Organization Administrator can revoke this delegation");
        }

        delegation.setStatus("REVOKED");
        delegation.setRevokedAt(Instant.now());
        delegationRepository.save(delegation);

        auditService.logEvent(
            organizationId,
            actorUserId.toString(),
            "DELEGATION_REVOKED",
            "DELEGATION",
            delegation.getId().toString(),
            "SUCCESS",
            Map.of("delegatorUserId", delegation.getDelegatorUserId().toString(), "delegateeUserId", delegation.getDelegateeUserId().toString())
        );
    }

    @Transactional(readOnly = true)
    public boolean isDelegated(UUID organizationId, UUID delegatorId, UUID delegateeId, Instant atTime) {
        return delegationRepository.findActiveDelegation(organizationId, delegatorId, delegateeId, atTime).isPresent();
    }

    private DelegationDto populateNamesAndToDto(Delegation d) {
        String delegatorName = userRepository.findById(d.getDelegatorUserId())
            .map(User::getFullName)
            .orElse("Unknown");
        String delegateeName = userRepository.findById(d.getDelegateeUserId())
            .map(User::getFullName)
            .orElse("Unknown");
        return toDto(d, delegatorName, delegateeName);
    }

    private DelegationDto toDto(Delegation d, String delegatorName, String delegateeName) {
        return new DelegationDto(
            d.getId(),
            d.getDelegatorUserId(),
            delegatorName,
            d.getDelegateeUserId(),
            delegateeName,
            d.getStartTime(),
            d.getEndTime(),
            d.getReason(),
            d.getStatus(),
            d.getCreatedAt()
        );
    }
}
