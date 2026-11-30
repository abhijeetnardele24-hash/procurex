package com.procurex.vendor.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class VendorDtos {

    public record InviteVendorRequest(
        @NotBlank @Email String email,
        @NotBlank String companyName
    ) {}

    public record VendorInvitationDto(
        UUID id,
        String email,
        String companyName,
        String status,
        Instant expiresAt,
        Instant createdAt
    ) {}

    public record RegisterVendorRequest(
        @NotBlank String token,
        @NotBlank String name,
        @NotBlank String legalName,
        @NotBlank String taxId,
        String registrationNumber,
        String businessType,
        @NotBlank String primaryContactName,
        @NotBlank @Email String primaryContactEmail,
        String primaryContactPhone,
        String addressLine1,
        String addressLine2,
        String city,
        String state,
        String postalCode,
        String country,
        Integer paymentTermsDays,
        @NotBlank String password
    ) {}

    public record UpdateVendorMasterRequest(
        @NotBlank String name,
        @NotBlank String legalName,
        @NotBlank String taxId,
        String registrationNumber,
        String businessType,
        @NotBlank String primaryContactName,
        @NotBlank @Email String primaryContactEmail,
        String primaryContactPhone,
        String addressLine1,
        String addressLine2,
        String city,
        String state,
        String postalCode,
        String country,
        Integer paymentTermsDays
    ) {}

    public record UpdateVendorProfileRequest(
        @NotBlank String primaryContactName,
        @NotBlank @Email String primaryContactEmail,
        String primaryContactPhone,
        String addressLine1,
        String addressLine2,
        String city,
        String state,
        String postalCode,
        String country
    ) {}

    public record VendorSummaryDto(
        UUID id,
        String vendorCode,
        String name,
        String legalName,
        String taxId,
        String businessType,
        String primaryContactName,
        String primaryContactEmail,
        String status,
        Instant createdAt
    ) {}

    public record VendorBankDetailsDto(
        UUID id,
        UUID vendorId,
        String bankName,
        String accountNumberMask,
        String routingCode,
        String branchName,
        String accountType
    ) {}

    public record DecryptedBankDetailsDto(
        UUID id,
        UUID vendorId,
        String bankName,
        String decryptedAccountNumber,
        String routingCode,
        String branchName,
        String accountType
    ) {}

    public record SaveVendorBankDetailsRequest(
        @NotBlank String bankName,
        @NotBlank String accountNumber,
        @NotBlank String routingCode,
        String branchName,
        String accountType
    ) {}

    public record VendorDocumentDto(
        UUID id,
        UUID vendorId,
        String documentType,
        String fileName,
        long fileSizeBytes,
        String contentType,
        LocalDate issueDate,
        LocalDate expirationDate,
        String verificationStatus,
        String verificationComments,
        boolean expired,
        boolean expiringSoon,
        Instant createdAt
    ) {}

    public record VerifyDocumentRequest(
        @NotBlank String verificationStatus,
        String comments
    ) {}

    public record VendorStatusTransitionRequest(
        @NotBlank String targetStatus,
        @NotBlank String comment
    ) {}

    public record VendorDetailDto(
        UUID id,
        UUID organizationId,
        String vendorCode,
        String name,
        String legalName,
        String taxId,
        String registrationNumber,
        String businessType,
        String primaryContactName,
        String primaryContactEmail,
        String primaryContactPhone,
        String addressLine1,
        String addressLine2,
        String city,
        String state,
        String postalCode,
        String country,
        int paymentTermsDays,
        String status,
        String statusReason,
        UUID reviewedByUserId,
        Instant reviewedAt,
        Instant createdAt,
        Instant updatedAt,
        VendorBankDetailsDto bankDetails,
        List<VendorDocumentDto> documents
    ) {}
}
