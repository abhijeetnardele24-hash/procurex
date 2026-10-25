package com.procurex.identity.controller;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.User;
import com.procurex.identity.dto.AuthDtos.*;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.service.AuthenticationService;
import com.procurex.identity.service.MfaService;
import com.procurex.identity.service.PasswordService;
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

    public AuthController(AuthenticationService authService,
                          MfaService mfaService,
                          PasswordService passwordService,
                          UserRepository userRepository,
                          AuditService auditService) {
        this.authService = authService;
        this.mfaService = mfaService;
        this.passwordService = passwordService;
        this.userRepository = userRepository;
        this.auditService = auditService;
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
        String secret = mfaService.generateSecretKey();
        String otpUrl = mfaService.getOtpAuthUrl("ProcureX", currentUser.getEmail(), secret);
        List<String> rawRecoveryCodes = mfaService.generateRecoveryCodes(8);

        // Temporarily store secret on user pending confirmation
        currentUser.setMfaSecret(secret);
        // Store hashed recovery codes
        List<String> hashedCodes = rawRecoveryCodes.stream()
                .map(passwordService::hashPassword)
                .toList();
        currentUser.setMfaRecoveryCodes(hashedCodes);
        userRepository.save(currentUser);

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

        try {
            int code = Integer.parseInt(codeStr.trim());
            if (!mfaService.verifyCode(currentUser.getMfaSecret(), code)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "Invalid verification code.");
            }
        } catch (NumberFormatException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CODE", "Code must be numeric.");
        }

        currentUser.setMfaEnabled(true);
        userRepository.save(currentUser);

        auditService.recordEvent(currentUser.getOrganizationId(), "MFA_ENROLLED", currentUser.getId(),
                currentUser.getEmail(), null, "USER", currentUser.getId().toString(), "ENROLL_MFA",
                "SUCCESS", "User enrolled in TOTP MFA", null);

        return ResponseEntity.ok(Map.of("message", "MFA successfully enabled."));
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
    public ResponseEntity<Map<String, String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.requestPasswordReset(request.email());
        return ResponseEntity.ok(Map.of("message", "If an account matches that email, a password reset link has been dispatched."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.completePasswordReset(request.token(), request.newPassword());
        return ResponseEntity.ok(Map.of("message", "Password reset successfully. You may now log in with your new credentials."));
    }
}
