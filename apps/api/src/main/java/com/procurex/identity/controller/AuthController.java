package com.procurex.identity.controller;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.User;
import com.procurex.identity.dto.AuthDtos.*;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.service.AuthenticationService;
import com.procurex.identity.service.MfaService;
import com.procurex.identity.service.PasswordService;
import com.procurex.notification.service.TransactionalEmailService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthenticationService authService;
    private final MfaService mfaService;
    private final PasswordService passwordService;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final TransactionalEmailService transactionalEmailService;

    public AuthController(AuthenticationService authService,
                          MfaService mfaService,
                          PasswordService passwordService,
                          UserRepository userRepository,
                          AuditService auditService) {
        this(authService, mfaService, passwordService, userRepository, auditService, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public AuthController(AuthenticationService authService,
                          MfaService mfaService,
                          PasswordService passwordService,
                          UserRepository userRepository,
                          AuditService auditService,
                          TransactionalEmailService transactionalEmailService) {
        this.authService = authService;
        this.mfaService = mfaService;
        this.passwordService = passwordService;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.transactionalEmailService = transactionalEmailService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request,
                                               HttpServletRequest httpRequest,
                                               HttpServletResponse httpResponse) {
        AuthenticationService.LoginResult result = authService.login(request.email(), request.password(), httpRequest, httpResponse);
        return ResponseEntity.ok(new LoginResponse(result.mfaRequired(), result.userId(), result.email(), result.roles(), result.message()));
    }

    @PostMapping("/mfa/challenge")
    public ResponseEntity<LoginResponse> mfaChallenge(@Valid @RequestBody MfaChallengeRequest request,
                                                      HttpServletRequest httpRequest,
                                                      HttpServletResponse httpResponse) {
        AuthenticationService.LoginResult result = authService.verifyMfa(request.userId(), request.code(), httpRequest, httpResponse);
        return ResponseEntity.ok(new LoginResponse(result.mfaRequired(), result.userId(), result.email(), result.roles(), result.message()));
    }

    @PostMapping("/mfa/enroll")
    public ResponseEntity<MfaEnrollResponse> enrollMfa(@AuthenticationPrincipal User currentUser) {
        if (currentUser == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required.");
        }
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        String secret = mfaService.generateSecretKey();
        String otpUrl = mfaService.getOtpAuthUrl("ProcureX", user.getEmail(), secret);
        List<String> rawRecoveryCodes = mfaService.generateRecoveryCodes(8);

        // Store encrypted pending secret so incomplete enrollment never corrupts existing state
        user.setMfaPendingSecret(mfaService.encryptSecret(secret));
        // Store hashed recovery codes
        List<String> hashedCodes = rawRecoveryCodes.stream()
                .map(passwordService::hashPassword)
                .toList();
        user.setMfaRecoveryCodes(hashedCodes);
        userRepository.save(user);

        return ResponseEntity.ok(new MfaEnrollResponse(secret, otpUrl, rawRecoveryCodes));
    }

    @PostMapping("/mfa/confirm")
    public ResponseEntity<Map<String, String>> confirmMfaEnrollment(@AuthenticationPrincipal User currentUser,
                                                                    @RequestBody Map<String, String> body) {
        if (currentUser == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required.");
        }
        String codeStr = body.get("code");
        if (codeStr == null || codeStr.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MISSING_CODE", "Verification code is required.");
        }

        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        if ((user.getMfaPendingSecret() == null || user.getMfaPendingSecret().isBlank()) &&
                (user.getMfaSecret() == null || user.getMfaSecret().isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NO_PENDING_MFA", "No pending MFA enrollment found. Please start enrollment again.");
        }

        try {
            int code = Integer.parseInt(codeStr.trim());
            boolean verified = false;
            if (user.getMfaPendingSecret() != null && !user.getMfaPendingSecret().isBlank()) {
                verified = mfaService.verifyPendingTotpWithReplayProtection(user, code);
            } else if (user.getMfaSecret() != null && !user.getMfaSecret().isBlank()) {
                verified = mfaService.verifyTotpWithReplayProtection(user, code);
            }

            if (!verified) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "Invalid verification code.");
            }
        } catch (NumberFormatException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "Code must be numeric.");
        }

        if (user.getMfaPendingSecret() != null && !user.getMfaPendingSecret().isBlank()) {
            user.setMfaSecret(user.getMfaPendingSecret());
            user.setMfaPendingSecret(null);
        }
        user.setMfaEnabled(true);
        userRepository.save(user);

        auditService.recordEvent(user.getOrganizationId(), "MFA_ENROLLED", user.getId(),
                user.getEmail(), null, "USER", user.getId().toString(), "ENROLL_MFA",
                "SUCCESS", "User enrolled in TOTP MFA", null);

        if (transactionalEmailService != null) {
            transactionalEmailService.sendMfaStatusChangedNotification(user.getOrganizationId(), user.getEmail(), user.getId(), "ENROLLED");
        }

        return ResponseEntity.ok(Map.of("message", "MFA successfully enabled."));
    }

    @PostMapping("/mfa/disable")
    public ResponseEntity<Map<String, String>> disableMfa(@AuthenticationPrincipal User currentUser,
                                                          @Valid @RequestBody CurrentPasswordRequest request) {
        if (currentUser == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required.");
        }
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));
        if (!passwordService.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CURRENT_PASSWORD", "Current password is incorrect.");
        }
        user.setMfaEnabled(false);
        user.setMfaSecret(null);
        user.setMfaPendingSecret(null);
        user.setMfaLastTotpStep(null);
        user.setMfaRecoveryCodes(List.of());
        userRepository.save(user);

        auditService.recordEvent(user.getOrganizationId(), "MFA_DISABLED", user.getId(),
                user.getEmail(), null, "USER", user.getId().toString(), "DISABLE_MFA",
                "SUCCESS", "User disabled TOTP MFA", null);

        if (transactionalEmailService != null) {
            transactionalEmailService.sendMfaStatusChangedNotification(user.getOrganizationId(), user.getEmail(), user.getId(), "DISABLED");
        }

        return ResponseEntity.ok(Map.of("message", "Two-factor authentication has been disabled."));
    }

    @PostMapping("/mfa/recovery-codes/regenerate")
    public ResponseEntity<MfaRecoveryCodesResponse> regenerateRecoveryCodes(@AuthenticationPrincipal User currentUser,
                                                                            @Valid @RequestBody CurrentPasswordRequest request) {
        if (currentUser == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required.");
        }
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));
        if (!user.isMfaEnabled()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MFA_NOT_ENABLED", "Enable TOTP MFA before regenerating recovery codes.");
        }
        if (!passwordService.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CURRENT_PASSWORD", "Current password is incorrect.");
        }
        List<String> rawRecoveryCodes = mfaService.generateRecoveryCodes(8);
        List<String> hashedCodes = rawRecoveryCodes.stream()
                .map(passwordService::hashPassword)
                .toList();
        user.setMfaRecoveryCodes(hashedCodes);
        userRepository.save(user);

        auditService.recordEvent(user.getOrganizationId(), "MFA_RECOVERY_CODES_REGENERATED", user.getId(),
                user.getEmail(), null, "USER", user.getId().toString(), "REGENERATE_MFA_RECOVERY_CODES",
                "SUCCESS", "User regenerated MFA backup recovery codes", null);

        if (transactionalEmailService != null) {
            transactionalEmailService.sendMfaStatusChangedNotification(user.getOrganizationId(), user.getEmail(), user.getId(), "RECOVERY_CODES_REGENERATED");
        }

        return ResponseEntity.ok(new MfaRecoveryCodesResponse(rawRecoveryCodes));
    }

    @PostMapping("/change-password")
    public ResponseEntity<Map<String, String>> changePassword(@AuthenticationPrincipal User currentUser,
                                                              @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(currentUser, request.currentPassword(), request.newPassword());
        return ResponseEntity.ok(Map.of("message", "Password updated successfully."));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(HttpServletRequest request, HttpServletResponse response) {
        authService.logout(request, response);
        return ResponseEntity.ok(Map.of("message", "Logged out successfully."));
    }

    @GetMapping("/me")
    public ResponseEntity<UserProfileDto> getCurrentUser(@AuthenticationPrincipal User currentUser) {
        if (currentUser == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Not authenticated.");
        }
        return ResponseEntity.ok(new UserProfileDto(
                currentUser.getId(),
                currentUser.getOrganizationId(),
                currentUser.getEmail(),
                currentUser.getFirstName(),
                currentUser.getLastName(),
                currentUser.getRoles(),
                currentUser.isMfaEnabled(),
                currentUser.getStatus()
        ));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request,
                                                              HttpServletRequest httpRequest) {
        authService.requestPasswordReset(request.email(), httpRequest);
        return ResponseEntity.ok(Map.of("message", "If an account matches that email, a password reset link has been dispatched."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.completePasswordReset(request.token(), request.newPassword());
        return ResponseEntity.ok(Map.of("message", "Password reset successfully. You may now log in with your new credentials."));
    }
}
