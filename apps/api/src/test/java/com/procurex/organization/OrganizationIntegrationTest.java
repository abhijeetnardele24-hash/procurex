package com.procurex.organization;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.Location;
import com.procurex.organization.domain.NumberingSequence;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.dto.OrgDtos.*;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.LocationRepository;
import com.procurex.organization.repository.NumberingSequenceRepository;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.organization.service.DelegationService;
import com.procurex.organization.service.UserManagementService;
import com.procurex.organization.service.UserManagementService.InviteResult;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrganizationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private LocationRepository locationRepository;

    @Autowired
    private NumberingSequenceRepository numberingSequenceRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSessionRepository sessionRepository;

    @Autowired
    private UserManagementService userManagementService;

    @Autowired
    private DelegationService delegationService;

    @Autowired
    private PasswordService passwordService;

    private Organization testOrg;
    private User adminUser;
    private User standardUser;
    private String adminSessionToken;
    private String standardSessionToken;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        testOrg = organizationRepository.save(new Organization("ORG-" + suffix, "Acme Corp " + suffix, "INR"));

        // Initialize numbering sequences
        NumberingSequence seq = new NumberingSequence(testOrg.getId(), "REQUISITION", "REQ-");
        seq.setPaddingZeros(5);
        numberingSequenceRepository.save(seq);

        // Create Admin User
        adminUser = new User(testOrg.getId(), "admin." + suffix + "@acme.com", passwordService.hashPassword("AdminPass123!@#"), "Alice", "Admin");
        adminUser.setRoles(Set.of(Role.ADMINISTRATOR));
        adminUser.setStatus("ACTIVE");
        adminUser = userRepository.save(adminUser);

        // Create Standard User
        standardUser = new User(testOrg.getId(), "user." + suffix + "@acme.com", passwordService.hashPassword("UserPass123!@#"), "Bob", "Requester");
        standardUser.setRoles(Set.of(Role.REQUESTER));
        standardUser.setStatus("ACTIVE");
        standardUser = userRepository.save(standardUser);

        // Create Sessions
        adminSessionToken = UUID.randomUUID().toString();
        UserSession adminSession = new UserSession(adminSessionToken, adminUser.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(30, ChronoUnit.MINUTES));
        sessionRepository.save(adminSession);

        standardSessionToken = UUID.randomUUID().toString();
        UserSession standardSession = new UserSession(standardSessionToken, standardUser.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(30, ChronoUnit.MINUTES));
        sessionRepository.save(standardSession);
    }

    @Test
    @DisplayName("FR-ORG-001: Admin can update organization settings and view details")
    void testOrganizationSettings() throws Exception {
        mockMvc.perform(get("/api/v1/organization")
                .cookie(new Cookie("px_session", adminSessionToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(testOrg.getCode()))
            .andExpect(jsonPath("$.name").value(testOrg.getName()));

        UpdateOrganizationRequest updateReq = new UpdateOrganizationRequest(
            "Acme Global Inc",
            "Acme Global Private Limited",
            "GSTIN29AAACA1234A1Z5",
            "USD",
            2,
            1,
            "America/New_York",
            true
        );

        mockMvc.perform(put("/api/v1/organization")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Acme Global Inc"))
            .andExpect(jsonPath("$.taxId").value("GSTIN29AAACA1234A1Z5"))
            .andExpect(jsonPath("$.baseCurrency").value("USD"))
            .andExpect(jsonPath("$.enableVendorBankDetails").value(true));
    }

    @Test
    @DisplayName("FR-ORG-002: Admin can create departments and locations with unique code validation")
    void testDepartmentAndLocationLifecycle() throws Exception {
        CreateDepartmentRequest deptReq = new CreateDepartmentRequest("ENG", "Engineering");
        mockMvc.perform(post("/api/v1/organization/departments")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(deptReq)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.code").value("ENG"))
            .andExpect(jsonPath("$.name").value("Engineering"));

        // Duplicate code within same org rejected
        mockMvc.perform(post("/api/v1/organization/departments")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(deptReq)))
            .andExpect(status().isConflict());

        CreateLocationRequest locReq = new CreateLocationRequest("BLR-HQ", "Bengaluru Tech Park", "Whitefield", null, "Bengaluru", "Karnataka", "560066", "India");
        mockMvc.perform(post("/api/v1/organization/locations")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(locReq)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.code").value("BLR-HQ"))
            .andExpect(jsonPath("$.city").value("Bengaluru"));
    }

    @Test
    @DisplayName("FR-ORG-003: User invitation and token redemption workflow")
    void testUserInvitationAndRedemption() throws Exception {
        InviteUserRequest inviteReq = new InviteUserRequest(
            "newjoiner." + UUID.randomUUID().toString().substring(0, 6) + "@acme.com",
            "Charlie",
            "Manager",
            null,
            Set.of(Role.PROCUREMENT_MANAGER)
        );

        String responseStr = mockMvc.perform(post("/api/v1/users/invite")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(inviteReq)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.invitation.email").value(inviteReq.email()))
            .andExpect(jsonPath("$.invitationToken").isNotEmpty())
            .andReturn().getResponse().getContentAsString();

        String rawToken = objectMapper.readTree(responseStr).get("invitationToken").asText();

        // Accept invitation with secure password
        AcceptInvitationRequest acceptReq = new AcceptInvitationRequest(rawToken, "SecretPass2026!#");
        mockMvc.perform(post("/api/v1/auth/invitations/accept")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(acceptReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(inviteReq.email()))
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andExpect(jsonPath("$.roles[0]").value("PROCUREMENT_MANAGER"));

        // Second redemption attempt rejected
        mockMvc.perform(post("/api/v1/auth/invitations/accept")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(acceptReq)))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("FR-ORG-004: Sole admin protection and session revocation on status change")
    void testAdminProtectionAndSessionRevocation() throws Exception {
        // Attempting to deactivate oneself as sole admin is blocked
        mockMvc.perform(patch("/api/v1/users/" + adminUser.getId() + "/status")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new UpdateUserStatusRequest("INACTIVE"))))
            .andExpect(status().isBadRequest());

        // Admin deactivates standard user
        mockMvc.perform(patch("/api/v1/users/" + standardUser.getId() + "/status")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new UpdateUserStatusRequest("INACTIVE"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("INACTIVE"));

        // Verify standard user's active sessions were revoked
        assertThat(sessionRepository.findByUserIdOrderByCreatedAtDesc(standardUser.getId())).isEmpty();
    }

    @Test
    @DisplayName("FR-ORG-005: Delegation creation, self-delegation prohibition, and active query")
    void testDelegationWorkflow() throws Exception {
        Instant start = Instant.now().minus(1, ChronoUnit.HOURS);
        Instant end = Instant.now().plus(7, ChronoUnit.DAYS);

        // Self-delegation blocked
        CreateDelegationRequest selfReq = new CreateDelegationRequest(adminUser.getId(), start, end, "Self cover");
        mockMvc.perform(post("/api/v1/delegations")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(selfReq)))
            .andExpect(status().isBadRequest());

        // Valid delegation to standard user
        CreateDelegationRequest validReq = new CreateDelegationRequest(standardUser.getId(), start, end, "Annual Leave Cover");
        mockMvc.perform(post("/api/v1/delegations")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validReq)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.delegatorUserId").value(adminUser.getId().toString()))
            .andExpect(jsonPath("$.delegateeUserId").value(standardUser.getId().toString()))
            .andExpect(jsonPath("$.status").value("ACTIVE"));

        // Verify active delegation check via service
        boolean isDelegated = delegationService.isDelegated(testOrg.getId(), adminUser.getId(), standardUser.getId(), Instant.now());
        assertThat(isDelegated).isTrue();
    }

    @Test
    @DisplayName("FR-ORG-006: Numbering sequence configuration and preview")
    void testNumberingSequenceConfig() throws Exception {
        NumberingSequence seq = numberingSequenceRepository.findByOrganizationIdAndSequenceType(testOrg.getId(), "REQUISITION")
            .orElseThrow();

        mockMvc.perform(get("/api/v1/organization/numbering-sequences/preview?entityType=REQUISITION")
                .cookie(new Cookie("px_session", adminSessionToken)))
            .andExpect(status().isOk());

        UpdateNumberingSequenceRequest updateReq = new UpdateNumberingSequenceRequest("PR-", "YYYY", 6);
        mockMvc.perform(put("/api/v1/organization/numbering-sequences/" + seq.getId())
                .with(csrf())
                .cookie(new Cookie("px_session", adminSessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateReq)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.prefix").value("PR-"))
            .andExpect(jsonPath("$.sequenceLength").value(6));
    }
}
