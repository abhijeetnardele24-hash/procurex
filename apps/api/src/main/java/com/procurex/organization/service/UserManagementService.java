package com.procurex.organization.service;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.PasswordHistory;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.PasswordHistoryRepository;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.identity.service.SessionService;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.UserInvitation;
import com.procurex.organization.dto.OrgDtos.*;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.UserInvitationRepository;
import com.procurex.notification.service.TransactionalEmailService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Transactional
public class UserManagementService {

    private final UserRepository userRepository;
    private final UserInvitationRepository invitationRepository;
    private final DepartmentRepository departmentRepository;
    private final PasswordService passwordService;
    private final PasswordHistoryRepository passwordHistoryRepository;
    private final SessionService sessionService;
    private final AuditService auditService;
    private final TransactionalEmailService transactionalEmailService;
    private final SecureRandom secureRandom = new SecureRandom();

    public UserManagementService(
        UserRepository userRepository,
        UserInvitationRepository invitationRepository,
        DepartmentRepository departmentRepository,
        PasswordService passwordService,
        PasswordHistoryRepository passwordHistoryRepository,
        SessionService sessionService,
        AuditService auditService
    ) {
        this(userRepository, invitationRepository, departmentRepository, passwordService, passwordHistoryRepository, sessionService, auditService, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public UserManagementService(
        UserRepository userRepository,
        UserInvitationRepository invitationRepository,
        DepartmentRepository departmentRepository,
        PasswordService passwordService,
        PasswordHistoryRepository passwordHistoryRepository,
        SessionService sessionService,
        AuditService auditService,
        TransactionalEmailService transactionalEmailService
    ) {
        this.userRepository = userRepository;
        this.invitationRepository = invitationRepository;
        this.departmentRepository = departmentRepository;
        this.passwordService = passwordService;
        this.passwordHistoryRepository = passwordHistoryRepository;
        this.sessionService = sessionService;
        this.auditService = auditService;
        this.transactionalEmailService = transactionalEmailService;
    }

    @Transactional(readOnly = true)
    public List<UserSummaryDto> getUsers(UUID organizationId) {
        Map<UUID, String> deptNames = new HashMap<>();
        departmentRepository.findByOrganizationIdOrderByCodeAsc(organizationId)
            .forEach(d -> deptNames.put(d.getId(), d.getName()));

        return userRepository.findByOrganizationIdOrderByFirstNameAscLastNameAsc(organizationId).stream()
            .map(u -> toSummaryDto(u, deptNames.get(u.getDepartmentId())))
            .toList();
    }

    @Transactional(readOnly = true)
    public UserSummaryDto getUser(UUID organizationId, UUID userId) {
        User user = userRepository.findByIdAndOrganizationId(userId, organizationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        String deptName = null;
        if (user.getDepartmentId() != null) {
            deptName = departmentRepository.findById(user.getDepartmentId())
                .map(Department::getName)
                .orElse(null);
        }

        return toSummaryDto(user, deptName);
    }

    public record InviteResult(UserInvitationDto invitation, String rawToken) {}

    public InviteResult inviteUser(UUID organizationId, InviteUserRequest req, UUID actorUserId) {
        String email = req.email().trim().toLowerCase();

        if (userRepository.existsByOrganizationIdAndNormalizedEmail(organizationId, email)) {
            throw new ApiException(HttpStatus.CONFLICT, "A user with email " + email + " already exists in this organization");
        }

        // Validate department if supplied
        if (req.departmentId() != null) {
            departmentRepository.findByIdAndOrganizationId(req.departmentId(), organizationId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Department not found in organization"));
        }

        // Generate invitation token (64 hex characters)
        byte[] tokenBytes = new byte[32];
        secureRandom.nextBytes(tokenBytes);
        String rawToken = HexFormat.of().formatHex(tokenBytes);
        String tokenHash = hashToken(rawToken);

        Instant expiresAt = Instant.now().plus(7, ChronoUnit.DAYS);

        UserInvitation invitation = new UserInvitation(
            organizationId,
            email,
            req.firstName().trim(),
            req.lastName().trim(),
            req.roles(),
            tokenHash,
            expiresAt,
            actorUserId
        );
        invitation.setDepartmentId(req.departmentId());

        UserInvitation saved = invitationRepository.save(invitation);

        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "USER_INVITED",
            "USER_INVITATION",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("email", email, "roles", req.roles().toString(), "expiresAt", expiresAt.toString())
        );

        if (transactionalEmailService != null) {
            String inviter = actorUserId != null ? "Administrator" : "ProcureX Workspace";
            transactionalEmailService.sendUserInvitationEmail(organizationId, email, req.firstName(), rawToken, inviter);
        }

        UserInvitationDto dto = toInvitationDto(saved);
        return new InviteResult(dto, rawToken);
    }

    public UserSummaryDto acceptInvitation(AcceptInvitationRequest req) {
        String tokenHash = hashToken(req.token().trim());
        UserInvitation invitation = invitationRepository.findByTokenHash(tokenHash)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Invalid or expired invitation token"));

        if (!"PENDING".equalsIgnoreCase(invitation.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invitation is already " + invitation.getStatus().toLowerCase());
        }

        if (invitation.isExpired()) {
            invitation.setStatus("EXPIRED");
            invitationRepository.save(invitation);
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invitation has expired");
        }

        // Validate password complexity
        passwordService.validatePasswordPolicy(null, req.password());

        // Check if user already exists
        if (userRepository.existsByOrganizationIdAndNormalizedEmail(invitation.getOrganizationId(), invitation.getEmail())) {
            throw new ApiException(HttpStatus.CONFLICT, "User already registered");
        }

        String passwordHash = passwordService.hashPassword(req.password());

        User user = new User(
            invitation.getOrganizationId(),
            invitation.getEmail(),
            passwordHash,
            invitation.getFirstName(),
            invitation.getLastName()
        );
        user.setDepartmentId(invitation.getDepartmentId());
        user.setRoles(invitation.getRoles());
        user.setStatus("ACTIVE");

        User savedUser = userRepository.save(user);

        // Record in password history
        passwordHistoryRepository.save(new PasswordHistory(savedUser.getId(), passwordHash));

        // Mark invitation as accepted
        invitation.setStatus("ACCEPTED");
        invitation.setAcceptedAt(Instant.now());
        invitationRepository.save(invitation);

        auditService.logEvent(
            savedUser.getOrganizationId(),
            savedUser.getEmail(),
            "USER_INVITATION_ACCEPTED",
            "USER",
            savedUser.getId().toString(),
            "SUCCESS",
            Map.of("email", savedUser.getEmail())
        );

        return toSummaryDto(savedUser, null);
    }

    public UserSummaryDto updateUserStatus(UUID organizationId, UUID userId, String status, UUID actorUserId) {
        User user = userRepository.findByIdAndOrganizationId(userId, organizationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        if (actorUserId != null && actorUserId.equals(userId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot change your own account status");
        }

        String targetStatus = status.trim().toUpperCase();
        if (!Set.of("ACTIVE", "INACTIVE", "SUSPENDED").contains(targetStatus)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status: " + status);
        }

        // FR-ORG-004: Ensure we do not deactivate the last active ADMINISTRATOR
        if (user.getRoles().contains(Role.ADMINISTRATOR) && !"ACTIVE".equals(targetStatus)) {
            long adminCount = userRepository.countByOrganizationIdAndRolesContainingAndStatus(organizationId, Role.ADMINISTRATOR, "ACTIVE");
            if (adminCount <= 1) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot deactivate the only active Organization Administrator");
            }
        }

        user.setStatus(targetStatus);
        User saved = userRepository.save(user);

        // If inactive or suspended, revoke all active sessions immediately
        if (!"ACTIVE".equals(targetStatus)) {
            sessionService.revokeAllUserSessions(user.getId());
        }

        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "USER_STATUS_CHANGED",
            "USER",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("status", targetStatus)
        );

        return toSummaryDto(saved, null);
    }

    public UserSummaryDto updateUserRoles(UUID organizationId, UUID userId, Set<Role> newRoles, UUID actorUserId) {
        User user = userRepository.findByIdAndOrganizationId(userId, organizationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        if (newRoles == null || newRoles.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "At least one role must be assigned");
        }

        // FR-ORG-004: If removing ADMINISTRATOR from user, ensure at least one active ADMINISTRATOR remains
        if (user.getRoles().contains(Role.ADMINISTRATOR) && !newRoles.contains(Role.ADMINISTRATOR)) {
            long adminCount = userRepository.countByOrganizationIdAndRolesContainingAndStatus(organizationId, Role.ADMINISTRATOR, "ACTIVE");
            if (adminCount <= 1) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot remove ADMINISTRATOR role from the only active Organization Administrator");
            }
        }

        user.setRoles(newRoles);
        User saved = userRepository.save(user);

        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "USER_ROLES_UPDATED",
            "USER",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("roles", newRoles.toString())
        );

        return toSummaryDto(saved, null);
    }

    @Transactional(readOnly = true)
    public List<UserInvitationDto> listInvitations(UUID organizationId) {
        return invitationRepository.findByOrganizationIdOrderByCreatedAtDesc(organizationId).stream()
            .map(this::toInvitationDto)
            .toList();
    }

    public void revokeInvitation(UUID organizationId, UUID invitationId, UUID actorUserId) {
        UserInvitation invitation = invitationRepository.findById(invitationId)
            .filter(i -> i.getOrganizationId().equals(organizationId))
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Invitation not found"));

        if (!"PENDING".equalsIgnoreCase(invitation.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only pending invitations can be revoked");
        }

        invitation.setStatus("REVOKED");
        invitationRepository.save(invitation);

        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "USER_INVITATION_REVOKED",
            "USER_INVITATION",
            invitation.getId().toString(),
            "SUCCESS",
            Map.of("email", invitation.getEmail())
        );
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private UserSummaryDto toSummaryDto(User u, String deptName) {
        return new UserSummaryDto(
            u.getId(),
            u.getEmail(),
            u.getFirstName(),
            u.getLastName(),
            u.getDepartmentId(),
            deptName,
            u.getRoles(),
            u.getStatus(),
            u.isMfaEnabled(),
            u.getLockedUntil(),
            u.getCreatedAt()
        );
    }

    private UserInvitationDto toInvitationDto(UserInvitation i) {
        return new UserInvitationDto(
            i.getId(),
            i.getEmail(),
            i.getFirstName(),
            i.getLastName(),
            i.getDepartmentId(),
            i.getRoles(),
            i.getStatus(),
            i.getExpiresAt(),
            i.getCreatedAt()
        );
    }
}
