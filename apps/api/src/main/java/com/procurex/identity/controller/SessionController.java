package com.procurex.identity.controller;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.dto.AuthDtos.SessionDto;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth/sessions")
public class SessionController {

    private final SessionService sessionService;
    private final UserSessionRepository sessionRepository;
    private final AuditService auditService;

    public SessionController(SessionService sessionService,
                             UserSessionRepository sessionRepository,
                             AuditService auditService) {
        this.sessionService = sessionService;
        this.sessionRepository = sessionRepository;
        this.auditService = auditService;
    }

    @GetMapping
    public ResponseEntity<List<SessionDto>> getActiveSessions(@AuthenticationPrincipal User currentUser,
                                                             HttpServletRequest request) {
        if (currentUser == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Not authenticated.");
        }
        String currentToken = sessionService.extractSessionToken(request);
        java.time.Instant now = java.time.Instant.now();
        List<UserSession> sessions = sessionService.listUserSessions(currentUser.getId());

        List<SessionDto> dtos = sessions.stream()
                .filter(s -> s.getExpiresAt() != null && s.getExpiresAt().isAfter(now))
                .map(s -> new SessionDto(
                        s.getId(),
                        s.getIpAddress(),
                        s.getUserAgent(),
                        s.getCreatedAt(),
                        s.getLastActivityAt(),
                        s.getExpiresAt(),
                        s.getSessionToken().equals(currentToken)
                ))
                .toList();

        return ResponseEntity.ok(dtos);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> revokeSession(@PathVariable UUID id,
                                                            @AuthenticationPrincipal User currentUser) {
        if (currentUser == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Not authenticated.");
        }

        UserSession session = sessionRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Session not found."));

        if (!session.getUserId().equals(currentUser.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Cannot revoke another user's session.");
        }

        sessionRepository.delete(session);
        auditService.recordEvent(currentUser.getOrganizationId(), "SESSION_REVOKED", currentUser.getId(),
                currentUser.getEmail(), null, "SESSION", id.toString(), "REVOKE_SESSION",
                "SUCCESS", "User revoked session " + id, null);

        return ResponseEntity.ok(Map.of("message", "Session revoked successfully."));
    }

    @PostMapping("/revoke-all")
    public ResponseEntity<Map<String, String>> revokeAllSessions(@AuthenticationPrincipal User currentUser,
                                                                 HttpServletResponse response) {
        if (currentUser == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Not authenticated.");
        }

        sessionService.revokeAllUserSessions(currentUser.getId());
        sessionService.clearSessionCookie(response);

        auditService.recordEvent(currentUser.getOrganizationId(), "ALL_SESSIONS_REVOKED", currentUser.getId(),
                currentUser.getEmail(), null, "USER", currentUser.getId().toString(), "REVOKE_ALL_SESSIONS",
                "SUCCESS", "User revoked all active sessions", null);

        return ResponseEntity.ok(Map.of("message", "All active sessions revoked. Please log in again."));
    }

    @PostMapping("/revoke-others")
    public ResponseEntity<Map<String, String>> revokeOtherSessions(@AuthenticationPrincipal User currentUser,
                                                                   HttpServletRequest request) {
        if (currentUser == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Not authenticated.");
        }
        String currentToken = sessionService.extractSessionToken(request);
        List<UserSession> sessions = sessionService.listUserSessions(currentUser.getId());
        int revoked = 0;
        for (UserSession s : sessions) {
            if (currentToken == null || !currentToken.equals(s.getSessionToken())) {
                sessionRepository.delete(s);
                revoked++;
            }
        }
        auditService.recordEvent(currentUser.getOrganizationId(), "OTHER_SESSIONS_REVOKED", currentUser.getId(),
                currentUser.getEmail(), null, "USER", currentUser.getId().toString(), "REVOKE_OTHER_SESSIONS",
                "SUCCESS", "User revoked " + revoked + " other sessions", null);

        return ResponseEntity.ok(Map.of("message", "Other active sessions revoked."));
    }
}
