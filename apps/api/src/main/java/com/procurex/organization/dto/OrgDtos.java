package com.procurex.organization.dto;

import com.procurex.identity.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public class OrgDtos {

    public record OrganizationDto(
        UUID id,
        String code,
        String name,
        String legalName,
        String taxId,
        String baseCurrency,
        int currencyPrecision,
        int fiscalYearStartMonth,
        String timeZone,
        boolean enableVendorBankDetails,
        String status
    ) {}

    public record UpdateOrganizationRequest(
        @NotBlank String name,
        String legalName,
        String taxId,
        String baseCurrency,
        Integer currencyPrecision,
        Integer fiscalYearStartMonth,
        String timeZone,
        Boolean enableVendorBankDetails
    ) {}

    public record DepartmentDto(
        UUID id,
        String code,
        String name,
        String status
    ) {}

    public record CreateDepartmentRequest(
        @NotBlank String code,
        @NotBlank String name
    ) {}

    public record UpdateDepartmentRequest(
        @NotBlank String name,
        String status
    ) {}

    public record LocationDto(
        UUID id,
        String code,
        String name,
        String addressLine1,
        String addressLine2,
        String city,
        String state,
        String postalCode,
        String country,
        String status
    ) {}

    public record CreateLocationRequest(
        @NotBlank String code,
        @NotBlank String name,
        String addressLine1,
        String addressLine2,
        String city,
        String state,
        String postalCode,
        String country
    ) {}

    public record UpdateLocationRequest(
        @NotBlank String name,
        String addressLine1,
        String addressLine2,
        String city,
        String state,
        String postalCode,
        String country,
        String status
    ) {}

    public record InviteUserRequest(
        @NotBlank @Email String email,
        @NotBlank String firstName,
        @NotBlank String lastName,
        UUID departmentId,
        @NotEmpty Set<Role> roles
    ) {}

    public record UserInvitationDto(
        UUID id,
        String email,
        String firstName,
        String lastName,
        UUID departmentId,
        Set<Role> roles,
        String status,
        Instant expiresAt,
        Instant createdAt
    ) {}

    public record AcceptInvitationRequest(
        @NotBlank String token,
        @NotBlank String password
    ) {}

    public record UserSummaryDto(
        UUID id,
        String email,
        String firstName,
        String lastName,
        UUID departmentId,
        String departmentName,
        Set<Role> roles,
        String status,
        boolean mfaEnabled,
        Instant lockedUntil,
        Instant createdAt
    ) {}

    public record UpdateUserStatusRequest(
        @NotBlank String status
    ) {}

    public record UpdateUserRolesRequest(
        @NotEmpty Set<Role> roles
    ) {}

    public record CreateDelegationRequest(
        @NotNull UUID delegateeUserId,
        @NotNull Instant startTime,
        @NotNull Instant endTime,
        @NotBlank String reason
    ) {}

    public record DelegationDto(
        UUID id,
        UUID delegatorUserId,
        String delegatorName,
        UUID delegateeUserId,
        String delegateeName,
        Instant startTime,
        Instant endTime,
        String reason,
        String status,
        Instant createdAt
    ) {}

    public record NumberingSequenceDto(
        UUID id,
        String entityType,
        String prefix,
        String yearFormat,
        int sequenceLength,
        long currentValue,
        String preview
    ) {}

    public record UpdateNumberingSequenceRequest(
        String prefix,
        String yearFormat,
        Integer sequenceLength
    ) {}
}
