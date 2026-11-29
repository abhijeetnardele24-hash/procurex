package com.procurex.organization.controller;

import com.procurex.identity.domain.User;
import com.procurex.organization.dto.OrgDtos.*;
import com.procurex.organization.service.UserManagementService;
import com.procurex.organization.service.UserManagementService.InviteResult;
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
public class UserController {

    private final UserManagementService userManagementService;
    private final boolean exposeInvitationTokens;

    @org.springframework.beans.factory.annotation.Autowired
    public UserController(
            UserManagementService userManagementService,
            @org.springframework.beans.factory.annotation.Value("${procurex.security.expose-invitation-tokens:false}") boolean exposeInvitationTokens
    ) {
        this.userManagementService = userManagementService;
        this.exposeInvitationTokens = exposeInvitationTokens;
    }

    public UserController(UserManagementService userManagementService) {
        this(userManagementService, false);
    }

    @GetMapping("/api/v1/users")
    public ResponseEntity<List<UserSummaryDto>> getUsers(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(userManagementService.getUsers(user.getOrganizationId()));
    }

    @GetMapping("/api/v1/users/{id}")
    public ResponseEntity<UserSummaryDto> getUser(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id
    ) {
        return ResponseEntity.ok(userManagementService.getUser(user.getOrganizationId(), id));
    }

    @PostMapping("/api/v1/users/invite")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<Map<String, Object>> inviteUser(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody InviteUserRequest req
    ) {
        InviteResult result = userManagementService.inviteUser(user.getOrganizationId(), req, user.getId());
        Map<String, Object> resp = new java.util.HashMap<>();
        resp.put("invitation", result.invitation());
        resp.put("status", "QUEUED");
        if (exposeInvitationTokens) {
            resp.put("invitationToken", result.rawToken());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(resp);
    }

    @GetMapping("/api/v1/users/invitations")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<List<UserInvitationDto>> listInvitations(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(userManagementService.listInvitations(user.getOrganizationId()));
    }

    @PostMapping("/api/v1/users/invitations/{id}/revoke")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<Void> revokeInvitation(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id
    ) {
        userManagementService.revokeInvitation(user.getOrganizationId(), id, user.getId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/auth/invitations/accept")
    public ResponseEntity<UserSummaryDto> acceptInvitation(@Valid @RequestBody AcceptInvitationRequest req) {
        UserSummaryDto accepted = userManagementService.acceptInvitation(req);
        return ResponseEntity.ok(accepted);
    }

    @PatchMapping("/api/v1/users/{id}/status")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<UserSummaryDto> updateUserStatus(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id,
        @Valid @RequestBody UpdateUserStatusRequest req
    ) {
        return ResponseEntity.ok(userManagementService.updateUserStatus(user.getOrganizationId(), id, req.status(), user.getId()));
    }

    @PatchMapping("/api/v1/users/{id}/roles")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<UserSummaryDto> updateUserRoles(
        @AuthenticationPrincipal User user,
        @PathVariable UUID id,
        @Valid @RequestBody UpdateUserRolesRequest req
    ) {
        return ResponseEntity.ok(userManagementService.updateUserRoles(user.getOrganizationId(), id, req.roles(), user.getId()));
    }
}
