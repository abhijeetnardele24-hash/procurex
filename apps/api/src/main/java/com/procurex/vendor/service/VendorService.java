package com.procurex.vendor.service;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.PasswordHistory;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.PasswordHistoryRepository;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.service.NumberingSequenceService;
import com.procurex.notification.service.TransactionalEmailService;
import com.procurex.vendor.domain.*;
import com.procurex.vendor.dto.VendorDtos.*;
import com.procurex.vendor.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Transactional
public class VendorService {

    private final VendorRepository vendorRepository;
    private final VendorInvitationRepository invitationRepository;
    private final VendorUserRepository vendorUserRepository;
    private final VendorDocumentRepository documentRepository;
    private final VendorBankDetailsRepository bankDetailsRepository;
    private final UserRepository userRepository;
    private final PasswordService passwordService;
    private final PasswordHistoryRepository passwordHistoryRepository;
    private final BankEncryptionService bankEncryptionService;
    private final NumberingSequenceService numberingSequenceService;
    private final AuditService auditService;
    private final com.procurex.organization.repository.OrganizationRepository organizationRepository;
    private final TransactionalEmailService transactionalEmailService;
    private final SecureRandom secureRandom = new SecureRandom();

    public VendorService(
        VendorRepository vendorRepository,
        VendorInvitationRepository invitationRepository,
        VendorUserRepository vendorUserRepository,
        VendorDocumentRepository documentRepository,
        VendorBankDetailsRepository bankDetailsRepository,
        UserRepository userRepository,
        PasswordService passwordService,
        PasswordHistoryRepository passwordHistoryRepository,
        BankEncryptionService bankEncryptionService,
        NumberingSequenceService numberingSequenceService,
        AuditService auditService,
        com.procurex.organization.repository.OrganizationRepository organizationRepository
    ) {
        this(vendorRepository, invitationRepository, vendorUserRepository, documentRepository, bankDetailsRepository, userRepository, passwordService, passwordHistoryRepository, bankEncryptionService, numberingSequenceService, auditService, organizationRepository, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public VendorService(
        VendorRepository vendorRepository,
        VendorInvitationRepository invitationRepository,
        VendorUserRepository vendorUserRepository,
        VendorDocumentRepository documentRepository,
        VendorBankDetailsRepository bankDetailsRepository,
        UserRepository userRepository,
        PasswordService passwordService,
        PasswordHistoryRepository passwordHistoryRepository,
        BankEncryptionService bankEncryptionService,
        NumberingSequenceService numberingSequenceService,
        AuditService auditService,
        com.procurex.organization.repository.OrganizationRepository organizationRepository,
        TransactionalEmailService transactionalEmailService
    ) {
        this.vendorRepository = vendorRepository;
        this.invitationRepository = invitationRepository;
        this.vendorUserRepository = vendorUserRepository;
        this.documentRepository = documentRepository;
        this.bankDetailsRepository = bankDetailsRepository;
        this.userRepository = userRepository;
        this.passwordService = passwordService;
        this.passwordHistoryRepository = passwordHistoryRepository;
        this.bankEncryptionService = bankEncryptionService;
        this.numberingSequenceService = numberingSequenceService;
        this.auditService = auditService;
        this.organizationRepository = organizationRepository;
        this.transactionalEmailService = transactionalEmailService;
    }

    public record VendorInviteResult(VendorInvitationDto invitation, String rawToken) {}

    public VendorInviteResult inviteVendor(UUID organizationId, InviteVendorRequest req, UUID actorUserId) {
        String email = req.email().trim().toLowerCase();

        // Generate 64-character token
        byte[] tokenBytes = new byte[32];
        secureRandom.nextBytes(tokenBytes);
        String rawToken = HexFormat.of().formatHex(tokenBytes);
        String tokenHash = hashToken(rawToken);

        Instant expiresAt = Instant.now().plus(7, ChronoUnit.DAYS);

        VendorInvitation invitation = new VendorInvitation(
            organizationId,
            email,
            req.companyName().trim(),
            tokenHash,
            expiresAt,
            actorUserId
        );

        VendorInvitation saved = invitationRepository.save(invitation);

        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "VENDOR_INVITED",
            "VENDOR_INVITATION",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("email", email, "companyName", req.companyName().trim(), "expiresAt", expiresAt.toString())
        );

        if (transactionalEmailService != null) {
            String inviter = actorUserId != null ? "Administrator" : "ProcureX Operations";
            transactionalEmailService.sendVendorInvitationEmail(organizationId, email, req.companyName().trim(), rawToken, inviter);
        }

        VendorInvitationDto dto = new VendorInvitationDto(
            saved.getId(),
            saved.getEmail(),
            saved.getCompanyName(),
            saved.getStatus(),
            saved.getExpiresAt(),
            saved.getCreatedAt()
        );

        return new VendorInviteResult(dto, rawToken);
    }

    @Transactional(readOnly = true)
    public VendorInvitationDto verifyInvitationToken(String rawToken) {
        String tokenHash = hashToken(rawToken.trim());
        VendorInvitation invitation = invitationRepository.findByTokenHash(tokenHash)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "INVALID_TOKEN", "Invitation token not found"));

        if (!"PENDING".equalsIgnoreCase(invitation.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVITATION_INACTIVE", "Invitation is already " + invitation.getStatus().toLowerCase());
        }

        if (invitation.isExpired()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVITATION_EXPIRED", "Invitation token has expired");
        }

        return new VendorInvitationDto(
            invitation.getId(),
            invitation.getEmail(),
            invitation.getCompanyName(),
            invitation.getStatus(),
            invitation.getExpiresAt(),
            invitation.getCreatedAt()
        );
    }

    public VendorDetailDto registerVendor(RegisterVendorRequest req) {
        String tokenHash = hashToken(req.token().trim());
        VendorInvitation invitation = invitationRepository.findByTokenHash(tokenHash)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "INVALID_TOKEN", "Invalid invitation token"));

        if (!"PENDING".equalsIgnoreCase(invitation.getStatus()) || invitation.isExpired()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVITATION_INVALID", "Invitation token is expired or inactive");
        }

        UUID orgId = invitation.getOrganizationId();

        // FR-VEN-004: Duplicate Detection
        String normTaxId = Vendor.normalizeTaxId(req.taxId());
        if (vendorRepository.existsByOrganizationIdAndNormalizedTaxId(orgId, normTaxId)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_TAX_ID", "A vendor with this Tax ID / GSTIN is already registered");
        }

        String normName = Vendor.normalizeString(req.name());
        if (vendorRepository.existsByOrganizationIdAndNormalizedName(orgId, normName)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_VENDOR_NAME", "A vendor with a matching company name already exists in this organization");
        }

        // Validate password
        passwordService.validatePasswordPolicy(null, req.password());

        // Generate vendor code atomically
        String vendorCode = numberingSequenceService.nextFormattedNumber(orgId, "VENDOR");

        // Create Vendor record
        Vendor vendor = new Vendor(
            orgId,
            vendorCode,
            req.name(),
            req.legalName(),
            req.taxId(),
            req.primaryContactName(),
            req.primaryContactEmail()
        );
        vendor.setRegistrationNumber(req.registrationNumber());
        if (req.businessType() != null && !req.businessType().isBlank()) {
            vendor.setBusinessType(req.businessType().trim().toUpperCase());
        }
        vendor.setPrimaryContactPhone(req.primaryContactPhone());
        vendor.setAddressLine1(req.addressLine1());
        vendor.setAddressLine2(req.addressLine2());
        vendor.setCity(req.city());
        vendor.setState(req.state());
        vendor.setPostalCode(req.postalCode());
        if (req.country() != null && !req.country().isBlank()) vendor.setCountry(req.country().trim());
        if (req.paymentTermsDays() != null) vendor.setPaymentTermsDays(req.paymentTermsDays());
        vendor.setStatus("PENDING_APPROVAL");

        Vendor savedVendor = vendorRepository.save(vendor);

        // Create Vendor User
        String passwordHash = passwordService.hashPassword(req.password());
        User vendorUser = new User(
            orgId,
            req.primaryContactEmail().trim().toLowerCase(),
            passwordHash,
            req.primaryContactName().trim(),
            "(Vendor)"
        );
        vendorUser.setRoles(Set.of(Role.VENDOR_USER));
        vendorUser.setStatus("ACTIVE");
        User savedUser = userRepository.save(vendorUser);

        passwordHistoryRepository.save(new PasswordHistory(savedUser.getId(), passwordHash));

        // Map User to Vendor for tenant isolation (FR-VEN-011)
        vendorUserRepository.save(new VendorUser(savedUser.getId(), savedVendor.getId()));

        // Mark invitation accepted
        invitation.setStatus("ACCEPTED");
        invitation.setAcceptedAt(Instant.now());
        invitationRepository.save(invitation);

        auditService.logEvent(
            orgId,
            vendorUser.getEmail(),
            "VENDOR_REGISTERED",
            "VENDOR",
            savedVendor.getId().toString(),
            "SUCCESS",
            Map.of("vendorCode", savedVendor.getVendorCode(), "name", savedVendor.getName(), "taxId", savedVendor.getTaxId())
        );

        return toDetailDto(savedVendor, null, List.of());
    }

    @Transactional(readOnly = true)
    public List<VendorSummaryDto> getVendors(UUID organizationId, String statusFilter) {
        List<Vendor> vendors;
        if (statusFilter != null && !statusFilter.isBlank()) {
            vendors = vendorRepository.findByOrganizationIdAndStatusOrderByNameAsc(organizationId, statusFilter.trim().toUpperCase());
        } else {
            vendors = vendorRepository.findByOrganizationIdOrderByNameAsc(organizationId);
        }

        return vendors.stream()
            .map(this::toSummaryDto)
            .toList();
    }

    @Transactional(readOnly = true)
    public VendorDetailDto getVendorDetails(UUID organizationId, UUID vendorId, User currentUser) {
        // FR-VEN-011: Strict Vendor Tenant Isolation
        if (currentUser.getRoles().contains(Role.VENDOR_USER)) {
            boolean belongsToVendor = vendorUserRepository.existsByUserIdAndVendorId(currentUser.getId(), vendorId);
            if (!belongsToVendor) {
                throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You do not have access to view this vendor profile");
            }
        }

        Vendor vendor = vendorRepository.findByIdAndOrganizationId(vendorId, organizationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor not found"));

        VendorBankDetailsDto bankDto = bankDetailsRepository.findByVendorId(vendorId)
            .map(this::toBankDto)
            .orElse(null);

        List<VendorDocumentDto> docs = documentRepository.findByVendorIdOrderByCreatedAtDesc(vendorId).stream()
            .map(this::toDocumentDto)
            .toList();

        return toDetailDto(vendor, bankDto, docs);
    }

    @Transactional(readOnly = true)
    public VendorDetailDto getMyVendorProfile(User currentUser) {
        VendorUser mapping = vendorUserRepository.findFirstByUserId(currentUser.getId())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "VENDOR_NOT_FOUND", "No vendor profile linked to current user"));

        return getVendorDetails(currentUser.getOrganizationId(), mapping.getVendorId(), currentUser);
    }

    @Transactional
    public VendorDetailDto updateMyVendorProfile(User currentUser, UpdateVendorProfileRequest req) {
        if (currentUser == null || !currentUser.getRoles().contains(Role.VENDOR_USER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Only vendor users may update their own vendor profile");
        }

        VendorUser mapping = vendorUserRepository.findFirstByUserId(currentUser.getId())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "VENDOR_NOT_FOUND", "No vendor profile linked to current user"));

        Vendor vendor = vendorRepository.findByIdAndOrganizationId(mapping.getVendorId(), currentUser.getOrganizationId())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "VENDOR_NOT_FOUND", "Vendor profile not found"));

        vendor.setPrimaryContactName(req.primaryContactName().trim());
        vendor.setPrimaryContactEmail(req.primaryContactEmail().trim());
        vendor.setPrimaryContactPhone(req.primaryContactPhone() != null ? req.primaryContactPhone().trim() : null);
        vendor.setAddressLine1(req.addressLine1() != null ? req.addressLine1().trim() : null);
        vendor.setAddressLine2(req.addressLine2() != null ? req.addressLine2().trim() : null);
        vendor.setCity(req.city() != null ? req.city().trim() : null);
        vendor.setState(req.state() != null ? req.state().trim() : null);
        vendor.setPostalCode(req.postalCode() != null ? req.postalCode().trim() : null);
        if (req.country() != null && !req.country().isBlank()) {
            vendor.setCountry(req.country().trim());
        }

        Vendor saved = vendorRepository.save(vendor);

        auditService.logEvent(
            currentUser.getOrganizationId(),
            currentUser.getId().toString(),
            "VENDOR_SELF_PROFILE_UPDATED",
            "VENDOR",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("vendorCode", saved.getVendorCode(), "primaryContactEmail", saved.getPrimaryContactEmail())
        );

        return getVendorDetails(currentUser.getOrganizationId(), saved.getId(), currentUser);
    }

    public VendorDetailDto updateVendorMaster(UUID organizationId, UUID vendorId, UpdateVendorMasterRequest req, UUID actorUserId) {
        Vendor vendor = vendorRepository.findByIdAndOrganizationId(vendorId, organizationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor not found"));

        String normTaxId = Vendor.normalizeTaxId(req.taxId());
        if (!normTaxId.equalsIgnoreCase(vendor.getNormalizedTaxId())) {
            if (vendorRepository.existsByOrganizationIdAndNormalizedTaxId(organizationId, normTaxId)) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_TAX_ID", "Another vendor has already registered this Tax ID");
            }
            vendor.setTaxId(req.taxId());
        }

        vendor.setName(req.name());
        vendor.setLegalName(req.legalName());
        vendor.setRegistrationNumber(req.registrationNumber());
        if (req.businessType() != null && !req.businessType().isBlank()) {
            vendor.setBusinessType(req.businessType().trim().toUpperCase());
        }
        vendor.setPrimaryContactName(req.primaryContactName());
        vendor.setPrimaryContactEmail(req.primaryContactEmail());
        vendor.setPrimaryContactPhone(req.primaryContactPhone());
        vendor.setAddressLine1(req.addressLine1());
        vendor.setAddressLine2(req.addressLine2());
        vendor.setCity(req.city());
        vendor.setState(req.state());
        vendor.setPostalCode(req.postalCode());
        if (req.country() != null && !req.country().isBlank()) vendor.setCountry(req.country().trim());
        if (req.paymentTermsDays() != null) vendor.setPaymentTermsDays(req.paymentTermsDays());

        Vendor saved = vendorRepository.save(vendor);

        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "VENDOR_MASTER_UPDATED",
            "VENDOR",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("vendorCode", saved.getVendorCode(), "name", saved.getName())
        );

        return getVendorDetails(organizationId, saved.getId(), userRepository.findById(actorUserId).orElse(null));
    }

    public VendorDetailDto transitionVendorStatus(UUID organizationId, UUID vendorId, VendorStatusTransitionRequest req, UUID actorUserId) {
        Vendor vendor = vendorRepository.findByIdAndOrganizationId(vendorId, organizationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor not found"));

        String target = req.targetStatus().trim().toUpperCase();
        String current = vendor.getStatus();

        if (!Set.of("APPROVED", "RETURNED", "SUSPENDED", "REJECTED", "PENDING_APPROVAL").contains(target)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS", "Invalid target status: " + target);
        }

        // Validate state transitions (FR-VEN-008, FR-VEN-009)
        if ("APPROVED".equals(target) && !"PENDING_APPROVAL".equals(current) && !"SUSPENDED".equals(current)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TRANSITION", "Cannot approve vendor from status: " + current);
        }
        if ("SUSPENDED".equals(target) && !"APPROVED".equals(current)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TRANSITION", "Only approved vendors can be suspended");
        }

        vendor.setStatus(target);
        vendor.setStatusReason(req.comment().trim());
        vendor.setReviewedByUserId(actorUserId);
        vendor.setReviewedAt(Instant.now());

        Vendor saved = vendorRepository.save(vendor);

        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "VENDOR_STATUS_CHANGED",
            "VENDOR",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("fromStatus", current, "toStatus", target, "reason", req.comment().trim())
        );

        return toDetailDto(saved, null, List.of());
    }

    @Transactional(readOnly = true)
    public void assertVendorApprovedForTransaction(UUID organizationId, UUID vendorId) {
        Vendor vendor = vendorRepository.findByIdAndOrganizationId(vendorId, organizationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor not found"));

        if (!"APPROVED".equalsIgnoreCase(vendor.getStatus())) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "VENDOR_TRANSACTION_BLOCKED",
                "Transactions cannot be created for vendor " + vendor.getName() + " because vendor is in " + vendor.getStatus() + " status (FR-VEN-010)"
            );
        }
    }

    public VendorBankDetailsDto saveBankDetails(UUID vendorId, SaveVendorBankDetailsRequest req, UUID actorUserId, User currentUser) {
        // Strict tenant isolation (FR-VEN-011)
        Vendor vendor = vendorRepository.findByIdAndOrganizationId(vendorId, currentUser.getOrganizationId())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor not found"));

        Organization org = organizationRepository.findById(currentUser.getOrganizationId())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Organization not found"));
        if (!org.isEnableVendorBankDetails()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Vendor bank details are disabled for this organization");
        }

        if (currentUser.getRoles().contains(Role.VENDOR_USER)) {
            if (!vendorUserRepository.existsByUserIdAndVendorId(currentUser.getId(), vendorId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You cannot update bank details for another vendor");
            }
        } else if (!currentUser.getRoles().contains(Role.ADMINISTRATOR)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only administrators or the vendor itself may update bank details");
        }

        // FR-VEN-012: Encrypt account number with AES-256-GCM
        String encrypted = bankEncryptionService.encrypt(req.accountNumber().trim());
        String mask = BankEncryptionService.maskAccountNumber(req.accountNumber().trim());

        VendorBankDetails details = bankDetailsRepository.findByVendorId(vendorId)
            .orElseGet(() -> new VendorBankDetails(vendorId, req.bankName().trim(), encrypted, mask, req.routingCode().trim(), req.branchName(), req.accountType()));

        details.setBankName(req.bankName().trim());
        details.setEncryptedAccountNumber(encrypted);
        details.setAccountNumberMask(mask);
        details.setRoutingCode(req.routingCode().trim().toUpperCase());
        details.setBranchName(req.branchName());
        if (req.accountType() != null) details.setAccountType(req.accountType().trim().toUpperCase());

        VendorBankDetails saved = bankDetailsRepository.save(details);

        auditService.logEvent(
            currentUser.getOrganizationId(),
            actorUserId != null ? actorUserId.toString() : "system",
            "VENDOR_BANK_DETAILS_UPDATED",
            "VENDOR_BANK_DETAILS",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("vendorId", vendorId.toString(), "mask", mask, "bankName", saved.getBankName())
        );

        return toBankDto(saved);
    }

    public DecryptedBankDetailsDto getDecryptedBankDetails(UUID organizationId, UUID vendorId, UUID actorUserId) {
        Vendor vendor = vendorRepository.findByIdAndOrganizationId(vendorId, organizationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Vendor not found"));

        Organization org = organizationRepository.findById(organizationId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Organization not found"));
        if (!org.isEnableVendorBankDetails()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Vendor bank details are disabled for this organization");
        }

        VendorBankDetails details = bankDetailsRepository.findByVendorId(vendorId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bank details not found for vendor"));

        String decryptedAccount = bankEncryptionService.decrypt(details.getEncryptedAccountNumber());

        // FR-VEN-012: Mandatory audit trail on decrypted bank details access
        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "VENDOR_BANK_DETAILS_ACCESSED",
            "VENDOR",
            vendorId.toString(),
            "SUCCESS",
            Map.of("vendorId", vendorId.toString(), "mask", details.getAccountNumberMask())
        );

        return new DecryptedBankDetailsDto(
            details.getId(),
            details.getVendorId(),
            details.getBankName(),
            decryptedAccount,
            details.getRoutingCode(),
            details.getBranchName(),
            details.getAccountType()
        );
    }

    public VendorDocumentDto uploadDocument(UUID vendorId, String documentType, String fileName, String filePath,
                                           long fileSizeBytes, String contentType, String checksumSha256,
                                           LocalDate issueDate, LocalDate expirationDate, UUID actorUserId) {
        VendorDocument doc = new VendorDocument(
            vendorId,
            documentType.trim().toUpperCase(),
            fileName,
            filePath,
            fileSizeBytes,
            contentType,
            checksumSha256,
            issueDate,
            expirationDate
        );

        VendorDocument saved = documentRepository.save(doc);

        auditService.logEvent(
            null,
            actorUserId != null ? actorUserId.toString() : "system",
            "VENDOR_DOCUMENT_UPLOADED",
            "VENDOR_DOCUMENT",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("vendorId", vendorId.toString(), "documentType", saved.getDocumentType(), "fileName", saved.getFileName())
        );

        return toDocumentDto(saved);
    }

    public VendorDocumentDto verifyDocument(UUID organizationId, UUID documentId, VerifyDocumentRequest req, UUID actorUserId) {
        VendorDocument doc = documentRepository.findById(documentId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Document not found"));

        String status = req.verificationStatus().trim().toUpperCase();
        if (!Set.of("VERIFIED", "REJECTED").contains(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid verification status: " + status);
        }

        doc.setVerificationStatus(status);
        doc.setVerificationComments(req.comments());
        doc.setVerifiedByUserId(actorUserId);
        doc.setVerifiedAt(Instant.now());

        VendorDocument saved = documentRepository.save(doc);

        auditService.logEvent(
            organizationId,
            actorUserId != null ? actorUserId.toString() : "system",
            "VENDOR_DOCUMENT_VERIFIED",
            "VENDOR_DOCUMENT",
            saved.getId().toString(),
            "SUCCESS",
            Map.of("documentId", saved.getId().toString(), "status", status)
        );

        return toDocumentDto(saved);
    }

    @Transactional(readOnly = true)
    public List<VendorDocumentDto> listExpiringDocuments(UUID organizationId, int withinDays) {
        LocalDate threshold = LocalDate.now().plusDays(withinDays);
        return documentRepository.findExpiringOrExpiredDocuments(threshold).stream()
            .map(this::toDocumentDto)
            .toList();
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private VendorSummaryDto toSummaryDto(Vendor v) {
        return new VendorSummaryDto(
            v.getId(),
            v.getVendorCode(),
            v.getName(),
            v.getLegalName(),
            v.getTaxId(),
            v.getBusinessType(),
            v.getPrimaryContactName(),
            v.getPrimaryContactEmail(),
            v.getStatus(),
            v.getCreatedAt()
        );
    }

    private VendorBankDetailsDto toBankDto(VendorBankDetails b) {
        return new VendorBankDetailsDto(
            b.getId(),
            b.getVendorId(),
            b.getBankName(),
            b.getAccountNumberMask(),
            b.getRoutingCode(),
            b.getBranchName(),
            b.getAccountType()
        );
    }

    private VendorDocumentDto toDocumentDto(VendorDocument d) {
        return new VendorDocumentDto(
            d.getId(),
            d.getVendorId(),
            d.getDocumentType(),
            d.getFileName(),
            d.getFileSizeBytes(),
            d.getContentType(),
            d.getIssueDate(),
            d.getExpirationDate(),
            d.getVerificationStatus(),
            d.getVerificationComments(),
            d.isExpired(),
            d.isExpiringWithinDays(30),
            d.getCreatedAt()
        );
    }

    private VendorDetailDto toDetailDto(Vendor v, VendorBankDetailsDto bank, List<VendorDocumentDto> docs) {
        return new VendorDetailDto(
            v.getId(),
            v.getOrganizationId(),
            v.getVendorCode(),
            v.getName(),
            v.getLegalName(),
            v.getTaxId(),
            v.getRegistrationNumber(),
            v.getBusinessType(),
            v.getPrimaryContactName(),
            v.getPrimaryContactEmail(),
            v.getPrimaryContactPhone(),
            v.getAddressLine1(),
            v.getAddressLine2(),
            v.getCity(),
            v.getState(),
            v.getPostalCode(),
            v.getCountry(),
            v.getPaymentTermsDays(),
            v.getStatus(),
            v.getStatusReason(),
            v.getReviewedByUserId(),
            v.getReviewedAt(),
            v.getCreatedAt(),
            v.getUpdatedAt(),
            bank,
            docs
        );
    }
}
