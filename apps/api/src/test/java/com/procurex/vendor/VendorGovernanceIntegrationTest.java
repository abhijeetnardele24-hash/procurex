package com.procurex.vendor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.audit.repository.AuditEventRepository;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.organization.domain.NumberingSequence;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.NumberingSequenceRepository;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.domain.VendorDocument;
import com.procurex.vendor.domain.VendorUser;
import com.procurex.vendor.dto.VendorDtos.*;
import com.procurex.vendor.repository.VendorBankDetailsRepository;
import com.procurex.vendor.repository.VendorDocumentRepository;
import com.procurex.vendor.repository.VendorRepository;
import com.procurex.vendor.repository.VendorUserRepository;
import com.procurex.vendor.service.VendorService;
import com.procurex.vendor.service.VendorService.VendorInviteResult;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VendorGovernanceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private NumberingSequenceRepository numberingSequenceRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSessionRepository sessionRepository;

    @Autowired
    private VendorRepository vendorRepository;

    @Autowired
    private VendorUserRepository vendorUserRepository;

    @Autowired
    private VendorDocumentRepository documentRepository;

    @Autowired
    private VendorBankDetailsRepository bankDetailsRepository;

    @Autowired
    private AuditEventRepository auditEventRepository;

    @Autowired
    private VendorService vendorService;

    @Autowired
    private PasswordService passwordService;

    private Organization testOrg;
    private User procurementManager;
    private User financeReviewer;
    private String pmSessionToken;
    private String financeSessionToken;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        testOrg = organizationRepository.save(new Organization("VORG-" + suffix, "Vendor Test Corp " + suffix, "INR"));

        // Initialize vendor numbering sequence
        NumberingSequence seq = new NumberingSequence(testOrg.getId(), "VENDOR", "VEN-");
        seq.setPaddingZeros(5);
        numberingSequenceRepository.save(seq);

        // Create Procurement Manager User
        procurementManager = new User(testOrg.getId(), "pm." + suffix + "@acme.com", passwordService.hashPassword("ManagerPass123!@#"), "Paul", "Administrator");
        procurementManager.setRoles(Set.of(Role.ADMINISTRATOR));
        procurementManager.setStatus("ACTIVE");
        procurementManager = userRepository.save(procurementManager);

        pmSessionToken = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(pmSessionToken, procurementManager.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(30, ChronoUnit.MINUTES)));

        // Create Approver User (formerly Finance Reviewer)
        financeReviewer = new User(testOrg.getId(), "fin." + suffix + "@acme.com", passwordService.hashPassword("FinancePass123!@#"), "Fiona", "Approver");
        financeReviewer.setRoles(Set.of(Role.APPROVER));
        financeReviewer.setStatus("ACTIVE");
        financeReviewer = userRepository.save(financeReviewer);

        financeSessionToken = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(financeSessionToken, financeReviewer.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(30, ChronoUnit.MINUTES)));
    }

    @Test
    @DisplayName("FR-VEN-001, FR-VEN-002, FR-VEN-004: Vendor invitation, registration, and duplicate detection")
    void testVendorInvitationRegistrationAndDuplicateDetection() throws Exception {
        String email = "supplier." + UUID.randomUUID().toString().substring(0, 6) + "@supplier.com";
        InviteVendorRequest inviteReq = new InviteVendorRequest(email, "Tata Steel Suppliers");

        // Staff invites vendor
        String inviteResp = mockMvc.perform(post("/api/v1/vendors/invite")
                .with(csrf())
                .cookie(new Cookie("px_session", pmSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(inviteReq)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.invitationToken").isNotEmpty())
            .andReturn().getResponse().getContentAsString();

        String token = objectMapper.readTree(inviteResp).get("invitationToken").asText();

        // Vendor verifies token publicly
        mockMvc.perform(get("/api/v1/vendors/invitations/verify?token=" + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(email))
            .andExpect(jsonPath("$.companyName").value("Tata Steel Suppliers"));

        // Vendor completes self-registration
        RegisterVendorRequest regReq = new RegisterVendorRequest(
            token,
            "Tata Steel Suppliers Ltd",
            "Tata Steel Suppliers Private Limited",
            "GSTIN27AABCT1234M1Z5",
            "CIN-U12345MH2020PTC123456",
            "CORPORATION",
            "Rajesh Sharma",
            email,
            "+919876543210",
            "Plot 42, Industrial Area",
            "Phase 2",
            "Mumbai",
            "Maharashtra",
            "400001",
            "India",
            45,
            "SupplierPass2026!#"
        );

        String regResp = mockMvc.perform(post("/api/v1/vendors/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(regReq)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.vendorCode").value("VEN-00001"))
            .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
            .andExpect(jsonPath("$.legalName").value("Tata Steel Suppliers Private Limited"))
            .andReturn().getResponse().getContentAsString();

        UUID createdVendorId = UUID.fromString(objectMapper.readTree(regResp).get("id").asText());

        // FR-VEN-004: Duplicate Detection by Tax ID with fresh invitation
        VendorInviteResult invite2 = vendorService.inviteVendor(testOrg.getId(), new InviteVendorRequest("supplier2@supplier.com", "Second Supplier"), procurementManager.getId());
        RegisterVendorRequest dupTaxReq = new RegisterVendorRequest(
            invite2.rawToken(),
            "Another Company Name",
            "Another Legal Name",
            "GSTIN27AABCT1234M1Z5", // Same tax ID
            null,
            "CORPORATION",
            "Another Person",
            "another@supplier.com",
            null, null, null, null, null, null, null, null,
            "SupplierPass2026!#"
        );

        assertThatThrownBy(() -> vendorService.registerVendor(dupTaxReq))
            .isInstanceOf(ApiException.class)
            .hasMessageContaining("already registered");

        // FR-VEN-004: Duplicate Detection by Normalized Name with fresh invitation
        VendorInviteResult invite3 = vendorService.inviteVendor(testOrg.getId(), new InviteVendorRequest("supplier3@supplier.com", "Third Supplier"), procurementManager.getId());
        RegisterVendorRequest dupNameReq = new RegisterVendorRequest(
            invite3.rawToken(),
            "tata steel suppliers ltd", // Normalized matches existing
            "Different Legal Name",
            "GSTIN29XYZAB5678C1Z2",
            null,
            "CORPORATION",
            "Another Person",
            "another2@supplier.com",
            null, null, null, null, null, null, null, null,
            "SupplierPass2026!#"
        );

        assertThatThrownBy(() -> vendorService.registerVendor(dupNameReq))
            .isInstanceOf(ApiException.class)
            .hasMessageContaining("matching company name already exists");
    }

    @Test
    @DisplayName("FR-VEN-008, FR-VEN-009, FR-VEN-010: Staff review, suspension, reactivation, and transaction blocking")
    void testVendorApprovalSuspensionAndTransactionBlock() throws Exception {
        Vendor vendor = new Vendor(testOrg.getId(), "VEN-00002", "Apex Supplies", "Apex Supplies Pvt Ltd", "GSTIN29APEX1234A1Z1", "Anand", "anand@apex.com");
        vendor.setStatus("PENDING_APPROVAL");
        final Vendor savedVendor = vendorRepository.save(vendor);

        // Transaction blocked while PENDING_APPROVAL
        assertThatThrownBy(() -> vendorService.assertVendorApprovedForTransaction(testOrg.getId(), savedVendor.getId()))
            .isInstanceOf(ApiException.class)
            .hasMessageContaining("Transactions cannot be created for vendor");

        // Procurement manager approves vendor
        VendorStatusTransitionRequest approveReq = new VendorStatusTransitionRequest("APPROVED", "All compliance checks passed");
        mockMvc.perform(post("/api/v1/vendors/" + savedVendor.getId() + "/status")
                .with(csrf())
                .cookie(new Cookie("px_session", pmSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(approveReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("APPROVED"));

        // Transaction permitted when APPROVED
        vendorService.assertVendorApprovedForTransaction(testOrg.getId(), savedVendor.getId());

        // Procurement manager suspends vendor
        VendorStatusTransitionRequest suspendReq = new VendorStatusTransitionRequest("SUSPENDED", "Quality audit failure in plant 2");
        mockMvc.perform(post("/api/v1/vendors/" + savedVendor.getId() + "/status")
                .with(csrf())
                .cookie(new Cookie("px_session", pmSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(suspendReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("SUSPENDED"));

        // FR-VEN-010: Transaction blocked when SUSPENDED
        assertThatThrownBy(() -> vendorService.assertVendorApprovedForTransaction(testOrg.getId(), savedVendor.getId()))
            .isInstanceOf(ApiException.class)
            .hasMessageContaining("Transactions cannot be created for vendor");

        // Reactivate vendor
        VendorStatusTransitionRequest reactivateReq = new VendorStatusTransitionRequest("APPROVED", "Re-audit completed satisfactorily");
        mockMvc.perform(post("/api/v1/vendors/" + savedVendor.getId() + "/status")
                .with(csrf())
                .cookie(new Cookie("px_session", pmSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(reactivateReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    @DisplayName("FR-VEN-011: Strict vendor tenant isolation between separate vendor users")
    void testVendorTenantIsolation() throws Exception {
        Vendor vendorA = vendorRepository.save(new Vendor(testOrg.getId(), "VEN-00003", "Vendor Alpha", "Vendor Alpha Ltd", "GSTIN29ALPH1234A1Z1", "Alice", "alice@alpha.com"));
        Vendor vendorB = vendorRepository.save(new Vendor(testOrg.getId(), "VEN-00004", "Vendor Beta", "Vendor Beta Ltd", "GSTIN29BETA1234A1Z1", "Bob", "bob@beta.com"));

        // Create User A for Vendor A
        User userA = new User(testOrg.getId(), "user.alpha@alpha.com", passwordService.hashPassword("AlphaPass2026!#"), "Alice", "Vendor");
        userA.setRoles(Set.of(Role.VENDOR_USER));
        userA.setStatus("ACTIVE");
        userA = userRepository.save(userA);
        vendorUserRepository.save(new VendorUser(userA.getId(), vendorA.getId()));

        String sessionA = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(sessionA, userA.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(30, ChronoUnit.MINUTES)));

        // User A viewing own vendor profile -> 200 OK
        mockMvc.perform(get("/api/v1/vendors/" + vendorA.getId())
                .cookie(new Cookie("px_session", sessionA)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Vendor Alpha"));

        // User A viewing /me -> 200 OK
        mockMvc.perform(get("/api/v1/vendors/me")
                .cookie(new Cookie("px_session", sessionA)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Vendor Alpha"));

        // User A attempting to view Vendor B -> 403 Forbidden
        mockMvc.perform(get("/api/v1/vendors/" + vendorB.getId())
                .cookie(new Cookie("px_session", sessionA)))
            .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("FR-VEN-012: AES-256-GCM bank encryption, masking, and authorized decrypted access with audit")
    void testVendorBankEncryptionAndMasking() throws Exception {
        Vendor vendor = vendorRepository.save(new Vendor(testOrg.getId(), "VEN-00005", "Global Hardware", "Global Hardware Pvt Ltd", "GSTIN29GLOB1234A1Z1", "George", "george@global.com"));

        SaveVendorBankDetailsRequest saveReq = new SaveVendorBankDetailsRequest(
            "HDFC Bank",
            "50100456789012",
            "HDFC0001234",
            "Koramangala Branch",
            "CURRENT"
        );

        // 1. By default, vendor bank details are disabled at organization level -> 403 Forbidden
        mockMvc.perform(put("/api/v1/vendors/" + vendor.getId() + "/bank-details")
                .with(csrf())
                .cookie(new Cookie("px_session", pmSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(saveReq)))
            .andExpect(status().isForbidden());

        // 2. Enable bank details feature for testOrg
        testOrg.setEnableVendorBankDetails(true);
        testOrg = organizationRepository.save(testOrg);

        // 3. Staff saves bank details -> succeeds
        mockMvc.perform(put("/api/v1/vendors/" + vendor.getId() + "/bank-details")
                .with(csrf())
                .cookie(new Cookie("px_session", pmSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(saveReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.bankName").value("HDFC Bank"))
            .andExpect(jsonPath("$.accountNumberMask").value("****9012"));

        // 4. Standard vendor details endpoint only returns masked account number
        mockMvc.perform(get("/api/v1/vendors/" + vendor.getId())
                .cookie(new Cookie("px_session", pmSessionToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.bankDetails.accountNumberMask").value("****9012"));

        // 5. APPROVER attempts to call decrypted endpoint -> must be 403 Forbidden
        mockMvc.perform(get("/api/v1/vendors/" + vendor.getId() + "/bank-details/decrypted")
                .cookie(new Cookie("px_session", financeSessionToken)))
            .andExpect(status().isForbidden());

        // 6. Procurement Manager calls decrypted endpoint -> returns full account number
        mockMvc.perform(get("/api/v1/vendors/" + vendor.getId() + "/bank-details/decrypted")
                .cookie(new Cookie("px_session", pmSessionToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.decryptedAccountNumber").value("50100456789012"))
            .andExpect(jsonPath("$.routingCode").value("HDFC0001234"));

        // 7. Verify audit event VENDOR_BANK_DETAILS_ACCESSED was recorded
        assertThat(auditEventRepository.findByEventTypeOrderByServerTimestampDesc("VENDOR_BANK_DETAILS_ACCESSED"))
            .isNotEmpty();
    }

    @Test
    @DisplayName("FR-VEN-005, FR-VEN-006, FR-VEN-007: Document upload, expiration tracking, and verification")
    void testComplianceDocumentLifecycle() throws Exception {
        Vendor vendor = vendorRepository.save(new Vendor(testOrg.getId(), "VEN-00006", "Metro Cables", "Metro Cables Pvt Ltd", "GSTIN29METR1234A1Z1", "Manoj", "manoj@metro.com"));

        // Upload document expiring in 15 days
        LocalDate expDate = LocalDate.now().plusDays(15);
        VendorDocumentDto doc = vendorService.uploadDocument(
            vendor.getId(),
            "TAX_CERTIFICATE",
            "gst_certificate_2026.pdf",
            "/storage/vendors/gst_certificate_2026.pdf",
            204800L,
            "application/pdf",
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            LocalDate.now().minusMonths(6),
            expDate,
            procurementManager.getId()
        );

        // Verification endpoint
        VerifyDocumentRequest verifyReq = new VerifyDocumentRequest("VERIFIED", "GST portal verification matched");
        mockMvc.perform(post("/api/v1/vendors/" + vendor.getId() + "/documents/" + doc.id() + "/verify")
                .with(csrf())
                .cookie(new Cookie("px_session", pmSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(verifyReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));

        // FR-VEN-006: Expiring documents check
        mockMvc.perform(get("/api/v1/vendors/documents/expiring?withinDays=30")
                .cookie(new Cookie("px_session", pmSessionToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].fileName").value("gst_certificate_2026.pdf"))
            .andExpect(jsonPath("$[0].expiringSoon").value(true));
    }

    @Test
    @DisplayName("Vendor self-service profile update permits contact/address fields only and never exposes decrypted bank details")
    void testVendorSelfServiceProfileUpdateAndIsolation() throws Exception {
        Vendor vendor = vendorRepository.save(new Vendor(testOrg.getId(), "VEN-00007", "SelfServe Co", "SelfServe Co LLC", "GSTIN29SELF1234A1Z1", "Sam", "sam@selfserve.com"));
        vendor.setStatus("APPROVED");
        vendor = vendorRepository.save(vendor);

        User vendorUser = new User(testOrg.getId(), "sam@selfserve.com", passwordService.hashPassword("SelfServe2026!#"), "Sam", "Vendor");
        vendorUser.setRoles(Set.of(Role.VENDOR_USER));
        vendorUser.setStatus("ACTIVE");
        vendorUser = userRepository.save(vendorUser);
        vendorUserRepository.save(new VendorUser(vendorUser.getId(), vendor.getId()));

        String vendorSession = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(vendorSession, vendorUser.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(30, ChronoUnit.MINUTES)));

        UpdateVendorProfileRequest updateReq = new UpdateVendorProfileRequest(
            "Sam Updated",
            "sam.updated@selfserve.com",
            "+1-415-555-0144",
            "500 Market St",
            "Suite 400",
            "San Francisco",
            "CA",
            "94105",
            "USA"
        );

        mockMvc.perform(put("/api/v1/vendors/me")
                .with(csrf())
                .cookie(new Cookie("px_session", vendorSession))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.primaryContactName").value("Sam Updated"))
            .andExpect(jsonPath("$.primaryContactEmail").value("sam.updated@selfserve.com"))
            .andExpect(jsonPath("$.primaryContactPhone").value("+1-415-555-0144"))
            .andExpect(jsonPath("$.city").value("San Francisco"))
            .andExpect(jsonPath("$.status").value("APPROVED"));

        // Vendor cannot access decrypted bank details
        mockMvc.perform(get("/api/v1/vendors/" + vendor.getId() + "/bank-details/decrypted")
                .cookie(new Cookie("px_session", vendorSession)))
            .andExpect(status().isForbidden());

        // Internal staff cannot call /vendors/me
        mockMvc.perform(put("/api/v1/vendors/me")
                .with(csrf())
                .cookie(new Cookie("px_session", pmSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateReq)))
            .andExpect(status().isForbidden());
    }
}
