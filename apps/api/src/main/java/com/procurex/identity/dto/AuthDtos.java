package com.procurex.identity.dto;

import com.procurex.identity.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class AuthDtos {

    public record LoginRequest(
        @NotBlank @Email String email,
        @NotBlank String password
    ) {}

    public record LoginResponse(
        boolean mfaRequired,
        boolean mfaEnrollmentRequired,
        String challengeToken,
        UUID userId,
        String email,
        Set<Role> roles,
        String message
    ) {
        public LoginResponse(boolean mfaRequired, UUID userId, String email, Set<Role> roles, String message) {
            this(mfaRequired, false, null, userId, email, roles, message);
        }

        public static LoginResponse mfaChallenge(String challengeToken) {
            return new LoginResponse(true, false, challengeToken, null, null, Set.of(), "MFA verification required.");
        }

        public static LoginResponse mfaEnrollmentRequired(String challengeToken) {
            return new LoginResponse(true, true, challengeToken, null, null, Set.of(), "Privileged role requires MFA enrollment before signing in.");
        }

        public static LoginResponse success(UUID userId, String email, Set<Role> roles, String message) {
            return new LoginResponse(false, false, null, userId, email, roles, message);
        }
    }

    public record MfaChallengeRequest(
        @NotBlank String challengeToken,
        @NotBlank String code
    ) {}

    public record MfaEnrollChallengeRequest(
        @NotBlank String challengeToken
    ) {}

    public record MfaConfirmChallengeRequest(
        @NotBlank String challengeToken,
        @NotBlank String code
    ) {}

    public record MfaDisableRequest(
        @NotBlank String currentPassword,
        @NotBlank String code
    ) {}

    public record MfaEnrollResponse(
        String secretKey,
        String otpAuthUrl,
        List<String> recoveryCodes
    ) {}

    public record ForgotPasswordRequest(
        @NotBlank @Email String email
    ) {}

    public record ResetPasswordRequest(
        @NotBlank String token,
        @NotBlank String newPassword
    ) {}

    public record ChangePasswordRequest(
        @NotBlank String currentPassword,
        @NotBlank String newPassword
    ) {}

    public record CurrentPasswordRequest(
        @NotBlank String currentPassword
    ) {}

    public record MfaRecoveryCodesResponse(
        List<String> recoveryCodes
    ) {}

    public record UserProfileDto(
        UUID id,
        UUID organizationId,
        String email,
        String firstName,
        String lastName,
        Set<Role> roles,
        boolean mfaEnabled,
        String status
    ) {}

    public record SessionDto(
        UUID id,
        String ipAddress,
        String userAgent,
        Instant createdAt,
        Instant lastActivityAt,
        Instant expiresAt,
        boolean isCurrent
    ) {}
}
