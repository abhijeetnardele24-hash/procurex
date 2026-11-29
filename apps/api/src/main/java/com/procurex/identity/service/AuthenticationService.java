package com.procurex.identity.service;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.PasswordResetToken;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.PasswordResetTokenRepository;
import com.procurex.identity.repository.UserRepository;
import com.procurex.notification.service.TransactionalEmailService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class AuthenticationService {

    private final UserRepository userRepository;
    private final PasswordService passwordService;
    private final SessionService sessionService;
    private final MfaService mfaService;
    private final AuditService auditService;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final AuthRateLimiter rateLimiter;
    private final TransactionalEmailService transactionalEmailService;
    private boolean enforcePrivilegedMfa;

    private final SecureRandom secureRandom = new SecureRandom();

    public AuthenticationService(UserRepository userRepository,
                                 PasswordService passwordService,
                                 SessionService sessionService,
                                 MfaService mfaService,
                                 AuditService auditService,
                                 PasswordResetTokenRepository resetTokenRepository,
                                 AuthRateLimiter rateLimiter) {
        this(userRepository, passwordService, sessionService, mfaService, auditService, resetTokenRepository, rateLimiter, null, false);
    }

    public AuthenticationService(UserRepository userRepository,
                                 PasswordService passwordService,
                                 SessionService sessionService,
                                 MfaService mfaService,
                                 AuditService auditService,
                                 PasswordResetTokenRepository resetTokenRepository,
                                 AuthRateLimiter rateLimiter,
                                 TransactionalEmailService transactionalEmailService) {
        this(userRepository, passwordService, sessionService, mfaService, auditService, resetTokenRepository, rateLimiter, transactionalEmailService, false);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public AuthenticationService(UserRepository userRepository,
                                 PasswordService passwordService,
                                 SessionService sessionService,
                                 MfaService mfaService,
                                 AuditService auditService,
                                 PasswordResetTokenRepository resetTokenRepository,
                                 AuthRateLimiter rateLimiter,
                                 TransactionalEmailService transactionalEmailService,
                                 @org.springframework.beans.factory.annotation.Value("${procurex.security.enforce-privileged-mfa:false}") boolean enforcePrivilegedMfa) {
        this.userRepository = userRepository;
        this.passwordService = passwordService;
        this.sessionService = sessionService;
        this.mfaService = mfaService;
        this.auditService = auditService;
        this.resetTokenRepository = resetTokenRepository;
        this.rateLimiter = rateLimiter;
        this.transactionalEmailService = transactionalEmailService;
        this.enforcePrivilegedMfa = enforcePrivilegedMfa;
    }

    public void setEnforcePrivilegedMfa(boolean enforcePrivilegedMfa) {
        this.enforcePrivilegedMfa = enforcePrivilegedMfa;
    }

    @Transactional(noRollbackFor = ApiException.class)
    public LoginResult login(String email, String rawPassword, HttpServletRequest request, HttpServletResponse response) {
        String normalizedEmail = email != null ? email.trim().toLowerCase(Locale.ROOT) : "";
        rateLimiter.checkAndRecordLoginAttempt(request, normalizedEmail);
        Optional<User> optUser = userRepository.findByNormalizedEmail(normalizedEmail);

        if (optUser.isEmpty()) {
            auditService.recordEvent(null, "AUTH_FAILURE", null, normalizedEmail, null,
                    "USER", "UNKNOWN", "LOGIN", "FAILURE", "Login failed: non-existent email", null);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password.");
        }

        User user = optUser.get();

        if (user.isAccountLocked()) {
            auditService.recordEvent(user.getOrganizationId(), "AUTH_LOCKED", user.getId(), user.getEmail(),
                    null, "USER", user.getId().toString(), "LOGIN", "DENIED", "Login blocked: account temporarily locked", null);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_LOCKED", "Account is temporarily locked due to repeated failed attempts. Please try again later.");
        }

        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            auditService.recordEvent(user.getOrganizationId(), "AUTH_DENIED", user.getId(), user.getEmail(),
                    null, "USER", user.getId().toString(), "LOGIN", "DENIED", "Login blocked: account status is " + user.getStatus(), null);
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", "Your account is " + user.getStatus().toLowerCase() + ". Please contact your administrator.");
        }

        if (!passwordService.matches(rawPassword, user.getPasswordHash())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= 5) {
                user.setLockedUntil(Instant.now().plus(15, ChronoUnit.MINUTES));
            }
            userRepository.save(user);

            auditService.recordEvent(user.getOrganizationId(), "AUTH_FAILURE", user.getId(), user.getEmail(),
                    null, "USER", user.getId().toString(), "LOGIN", "FAILURE", "Login failed: incorrect password (attempt " + attempts + ")", null);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password.");
        }

        // Reset failed login attempts on success
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        // Check MFA
        if (user.isMfaEnabled()) {
            return new LoginResult(true, null, user.getId(), user.getEmail(), user.getRoles(), "MFA verification required.");
        }

        // Check privileged role MFA policy
        if (enforcePrivilegedMfa && !user.isMfaEnabled()) {
            boolean isPrivileged = user.getRoles().contains(Role.ADMINISTRATOR) || user.getRoles().contains(Role.APPROVER);
            if (isPrivileged) {
                auditService.recordEvent(user.getOrganizationId(), "AUTH_MFA_MANDATED", user.getId(), user.getEmail(),
                        user.getRoles().stream().findFirst().map(Role::name).orElse(null),
                        "USER", user.getId().toString(), "LOGIN", "DENIED", "Privileged role requires MFA enrollment", null);
                throw new ApiException(HttpStatus.FORBIDDEN, "MFA_ENROLLMENT_REQUIRED",
                        "Multi-factor authentication is mandatory for privileged accounts (Administrator and Approver). Please enroll in MFA before signing in.");
            }
        }

        // Create Session
        UserSession session = sessionService.createSession(user.getId(), user.getOrganizationId(),
                request.getRemoteAddr(), request.getHeader("User-Agent"), response);

        auditService.recordEvent(user.getOrganizationId(), "AUTH_SUCCESS", user.getId(), user.getEmail(),
                user.getRoles().stream().findFirst().map(Role::name).orElse(null),
                "USER", user.getId().toString(), "LOGIN", "SUCCESS", "User authenticated successfully", null);

        return new LoginResult(false, session.getSessionToken(), user.getId(), user.getEmail(), user.getRoles(), "Login successful.");
    }

    @Transactional
    public LoginResult verifyMfa(UUID userId, String codeOrRecoveryCode, HttpServletRequest request, HttpServletResponse response) {
        rateLimiter.checkAndRecordMfaAttempt(request, userId);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid session or user."));

        boolean verified = false;

        // Try numeric TOTP first with replay protection
        try {
            int totpCode = Integer.parseInt(codeOrRecoveryCode.trim());
            if (user.getMfaSecret() != null && mfaService.verifyTotpWithReplayProtection(user, totpCode)) {
                verified = true;
                userRepository.save(user);
            }
        } catch (NumberFormatException ignored) {}

        // If not verified, try recovery codes
        if (!verified && user.getMfaRecoveryCodes() != null) {
            String trimmedCode = codeOrRecoveryCode.trim().toUpperCase(Locale.ROOT);
            for (int i = 0; i < user.getMfaRecoveryCodes().size(); i++) {
                String hashedCode = user.getMfaRecoveryCodes().get(i);
                if (passwordService.matches(trimmedCode, hashedCode)) {
                    verified = true;
                    user.getMfaRecoveryCodes().remove(i);
                    userRepository.save(user);
                    break;
                }
            }
        }

        if (!verified) {
            auditService.recordEvent(user.getOrganizationId(), "MFA_FAILURE", user.getId(), user.getEmail(),
                    null, "USER", user.getId().toString(), "MFA_CHALLENGE", "FAILURE", "MFA challenge failed", null);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_MFA_CODE", "Invalid verification or recovery code.");
        }

        UserSession session = sessionService.createSession(user.getId(), user.getOrganizationId(),
                request.getRemoteAddr(), request.getHeader("User-Agent"), response);

        auditService.recordEvent(user.getOrganizationId(), "MFA_SUCCESS", user.getId(), user.getEmail(),
                user.getRoles().stream().findFirst().map(Role::name).orElse(null),
                "USER", user.getId().toString(), "MFA_CHALLENGE", "SUCCESS", "MFA verified successfully", null);

        return new LoginResult(false, session.getSessionToken(), user.getId(), user.getEmail(), user.getRoles(), "MFA verified successfully.");
    }

    @Transactional
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        String token = sessionService.extractSessionToken(request);
        if (token != null) {
            sessionService.revokeSession(token, response);
        } else {
            sessionService.clearSessionCookie(response);
        }
    }

    @Transactional
    public void requestPasswordReset(String email) {
        requestPasswordReset(email, null);
    }

    @Transactional
    public void requestPasswordReset(String email, HttpServletRequest request) {
        String normalized = email != null ? email.trim().toLowerCase(Locale.ROOT) : "";
        if (request != null) {
            rateLimiter.checkAndRecordPasswordResetAttempt(request, normalized);
        }
        Optional<User> optUser = userRepository.findByNormalizedEmail(normalized);

        // Always succeed non-enumerating
        if (optUser.isPresent()) {
            User user = optUser.get();
            byte[] rawBytes = new byte[32];
            secureRandom.nextBytes(rawBytes);
            String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(rawBytes);
            String tokenHash = sha256(rawToken);

            Instant expiresAt = Instant.now().plus(15, ChronoUnit.MINUTES);
            PasswordResetToken resetToken = new PasswordResetToken(user.getId(), tokenHash, expiresAt);
            resetTokenRepository.save(resetToken);

            auditService.recordEvent(user.getOrganizationId(), "PASSWORD_RESET_REQUESTED", user.getId(), user.getEmail(),
                    null, "USER", user.getId().toString(), "RESET_PASSWORD", "SUCCESS", "Password reset requested", null);

            if (transactionalEmailService != null) {
                transactionalEmailService.sendPasswordResetEmail(user.getOrganizationId(), user.getEmail(), user.getId(), rawToken);
            }
        }
    }

    @Transactional
    public void completePasswordReset(String rawToken, String newPassword) {
        String tokenHash = sha256(rawToken);
        PasswordResetToken resetToken = resetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN", "Invalid or expired password reset link."));

        if (!resetToken.isValid()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EXPIRED_RESET_TOKEN", "This password reset link has already been used or has expired.");
        }

        User user = userRepository.findById(resetToken.getUserId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        passwordService.validatePasswordPolicy(user.getId(), newPassword);
        String newHash = passwordService.hashPassword(newPassword);

        user.setPasswordHash(newHash);
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        passwordService.recordPasswordInHistory(user.getId(), newHash);
        resetToken.setUsedAt(Instant.now());
        resetTokenRepository.save(resetToken);

        // Invalidate all existing sessions (FR-AUTH-004, FR-AUTH-007)
        sessionService.revokeAllUserSessions(user.getId());

        auditService.recordEvent(user.getOrganizationId(), "PASSWORD_RESET_COMPLETED", user.getId(), user.getEmail(),
                null, "USER", user.getId().toString(), "RESET_PASSWORD", "SUCCESS", "Password reset completed and all sessions revoked", null);

        if (transactionalEmailService != null) {
            transactionalEmailService.sendPasswordChangedNotification(user.getOrganizationId(), user.getEmail(), user.getId());
        }
    }

    @Transactional
    public void changePassword(User currentUser, String currentPassword, String newPassword) {
        if (currentUser == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required.");
        }
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        if (!passwordService.matches(currentPassword, user.getPasswordHash())) {
            auditService.recordEvent(user.getOrganizationId(), "PASSWORD_CHANGE_FAILED", user.getId(), user.getEmail(),
                    null, "USER", user.getId().toString(), "CHANGE_PASSWORD", "FAILURE",
                    "Current password verification failed", null);
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CURRENT_PASSWORD", "Current password is incorrect.");
        }

        passwordService.validatePasswordPolicy(user.getId(), newPassword);
        String newHash = passwordService.hashPassword(newPassword);
        user.setPasswordHash(newHash);
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        passwordService.recordPasswordInHistory(user.getId(), newHash);
        auditService.recordEvent(user.getOrganizationId(), "PASSWORD_CHANGED", user.getId(), user.getEmail(),
                null, "USER", user.getId().toString(), "CHANGE_PASSWORD", "SUCCESS",
                "User changed account password", null);

        if (transactionalEmailService != null) {
            transactionalEmailService.sendPasswordChangedNotification(user.getOrganizationId(), user.getEmail(), user.getId());
        }
    }

    @Transactional
    public void updateUserStatus(UUID actingAdminId, UUID targetUserId, String newStatus, String reason) {
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Target user not found."));

        String oldStatus = target.getStatus();
        target.setStatus(newStatus.toUpperCase(Locale.ROOT));
        userRepository.save(target);

        // On suspension or deactivation, immediately revoke all active sessions (FR-AUTH-007)
        if ("SUSPENDED".equalsIgnoreCase(newStatus) || "DEACTIVATED".equalsIgnoreCase(newStatus)) {
            sessionService.revokeAllUserSessions(target.getId());
        }

        auditService.recordEvent(target.getOrganizationId(), "USER_STATUS_CHANGED", actingAdminId, null,
                "ADMINISTRATOR", "USER", target.getId().toString(), "UPDATE_STATUS", "SUCCESS",
                "User status changed from " + oldStatus + " to " + newStatus + ". Reason: " + reason, null);
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes());
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm missing", e);
        }
    }

    public record LoginResult(boolean mfaRequired, String sessionToken, UUID userId, String email, Set<Role> roles, String message) {}
}
