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
        UUID userId,
        String email,
        Set<Role> roles,
        String message
    ) {}

    public record MfaChallengeRequest(
        @NotNull UUID userId,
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
