package com.procurex.identity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.dto.OrgDtos.CreateDepartmentRequest;
import com.procurex.organization.dto.OrgDtos.InviteUserRequest;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.domain.VendorUser;
import com.procurex.vendor.dto.VendorDtos.InviteVendorRequest;
import com.procurex.vendor.repository.VendorRepository;
import com.procurex.vendor.repository.VendorUserRepository;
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
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class ConsolidatedRoleSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSessionRepository sessionRepository;

    @Autowired
    private VendorRepository vendorRepository;

    @Autowired
    private VendorUserRepository vendorUserRepository;

    @Autowired
    private PasswordService passwordService;

    private Organization testOrg;
    private Department testDept;
    private Vendor testVendor;

    private User adminUser;
    private String adminSessionToken;

    private User requesterUser;
    private String requesterSessionToken;

    private User approverUser;
    private String approverSessionToken;

    private User pmUser;
    private String pmSessionToken;

    private User vendorUser;
    private String vendorSessionToken;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        testOrg = organizationRepository.save(new Organization("ROLE_ORG_" + suffix, "Role Test Org " + suffix, "USD"));
        testDept = departmentRepository.save(new Department(testOrg.getId(), "DEPT_" + suffix, "Test Department"));

        // 1. Administrator
        adminUser = createUser("admin." + suffix + "@procurex.test", "Admin", "User", Role.ADMINISTRATOR);
        adminSessionToken = createSession(adminUser);

        // 2. Requester
        requesterUser = createUser("req." + suffix + "@procurex.test", "Rachel", "Requester", Role.REQUESTER);
        requesterSessionToken = createSession(requesterUser);

        // 3. Approver
        approverUser = createUser("approver." + suffix + "@procurex.test", "Alex", "Approver", Role.APPROVER);
        approverSessionToken = createSession(approverUser);

        // 4. Procurement Manager
        pmUser = createUser("manager." + suffix + "@procurex.test", "Margaret", "Manager", Role.PROCUREMENT_MANAGER);
        pmSessionToken = createSession(pmUser);

        // 5. Vendor User
        vendorUser = createUser("vendor." + suffix + "@apexsupplies.test", "Victor", "Vendor", Role.VENDOR_USER);
        vendorSessionToken = createSession(vendorUser);

        testVendor = new Vendor(testOrg.getId(), "VND-" + suffix, "Apex Global " + suffix, "Apex Global Inc", "EIN-" + suffix, "Victor Vendor", vendorUser.getEmail());
        testVendor = vendorRepository.save(testVendor);
        vendorUserRepository.save(new VendorUser(vendorUser.getId(), testVendor.getId()));
    }

    private User createUser(String email, String first, String last, Role role) {
        User u = new User(testOrg.getId(), email, passwordService.hashPassword("SecureDemo2026!"), first, last);
        u.setRoles(Set.of(role));
        u.setStatus("ACTIVE");
        return userRepository.save(u);
    }

    private String createSession(User user) {
        String token = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(token, user.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(60, ChronoUnit.MINUTES)));
        return token;
    }

    @Test
    @DisplayName("Verify strictly 5 permanent roles are defined in Role enum")
    void testStrictlyFivePermanentRoles() {
        List<String> roleNames = Arrays.stream(Role.values()).map(Role::name).toList();
        assertThat(roleNames).containsExactlyInAnyOrder(
                "ADMINISTRATOR",
                "REQUESTER",
                "APPROVER",
                "PROCUREMENT_MANAGER",
                "VENDOR_USER"
        );
        assertThat(roleNames).doesNotContain("ORG_ADMIN", "SYSTEM_ADMIN", "DEPARTMENT_HEAD", "FINANCE_REVIEWER", "FINANCE_MANAGER", "AUDITOR", "PROCUREMENT_OFFICER", "BUYER");
    }

    @Test
    @DisplayName("ADMINISTRATOR: Permitted to access organization admin, audit trail, and user management")
    void testAdministratorPermissions() throws Exception {
        // Can view organization
        mockMvc.perform(get("/api/v1/organization")
                        .cookie(new Cookie("px_session", adminSessionToken)))
                .andExpect(status().isOk());

        // Can access audit trail
        mockMvc.perform(get("/api/v1/audit")
                        .cookie(new Cookie("px_session", adminSessionToken)))
                .andExpect(status().isOk());

        // Can create department
        CreateDepartmentRequest deptReq = new CreateDepartmentRequest("NEW_DEPT_" + UUID.randomUUID().toString().substring(0, 4), "New Department");
        mockMvc.perform(post("/api/v1/departments")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(deptReq)))
                .andExpect(status().isCreated());

        // Can invite users
        InviteUserRequest inviteReq = new InviteUserRequest("invitee." + UUID.randomUUID().toString().substring(0, 4) + "@acme.com", "John", "Doe", null, Set.of(Role.REQUESTER));
        mockMvc.perform(post("/api/v1/users/invite")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inviteReq)))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("REQUESTER: Permitted to search requisitions; Forbidden from admin, audit, and user invitation")
    void testRequesterPermissionsAndRestrictions() throws Exception {
        // Permitted: Requisitions search
        mockMvc.perform(get("/api/v1/requisitions")
                        .cookie(new Cookie("px_session", requesterSessionToken)))
                .andExpect(status().isOk());

        // Forbidden: Audit trail
        mockMvc.perform(get("/api/v1/audit")
                        .cookie(new Cookie("px_session", requesterSessionToken)))
                .andExpect(status().isForbidden());

        // Forbidden: Create department
        CreateDepartmentRequest deptReq = new CreateDepartmentRequest("ILLEGAL_DEPT", "Illegal Department");
        mockMvc.perform(post("/api/v1/departments")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(deptReq)))
                .andExpect(status().isForbidden());

        // Forbidden: Invite user
        InviteUserRequest inviteReq = new InviteUserRequest("invitee@acme.com", "John", "Doe", null, Set.of(Role.REQUESTER));
        mockMvc.perform(post("/api/v1/users/invite")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inviteReq)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("APPROVER: Permitted to view pending approval tasks; Forbidden from user admin and audit trail")
    void testApproverPermissionsAndRestrictions() throws Exception {
        // Permitted: Approval pending tasks inbox
        mockMvc.perform(get("/api/v1/approval-tasks/pending")
                        .cookie(new Cookie("px_session", approverSessionToken)))
                .andExpect(status().isOk());

        // Forbidden: Audit trail
        mockMvc.perform(get("/api/v1/audit")
                        .cookie(new Cookie("px_session", approverSessionToken)))
                .andExpect(status().isForbidden());

        // Forbidden: Invite user
        InviteUserRequest inviteReq = new InviteUserRequest("invitee@acme.com", "John", "Doe", null, Set.of(Role.REQUESTER));
        mockMvc.perform(post("/api/v1/users/invite")
                        .with(csrf())
                        .cookie(new Cookie("px_session", approverSessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inviteReq)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("PROCUREMENT_MANAGER: Permitted to view vendors and invite vendors; Forbidden from user admin and audit")
    void testProcurementManagerPermissionsAndRestrictions() throws Exception {
        // Permitted: List vendors
        mockMvc.perform(get("/api/v1/vendors")
                        .cookie(new Cookie("px_session", pmSessionToken)))
                .andExpect(status().isOk());

        // Permitted: Invite vendor
        InviteVendorRequest inviteReq = new InviteVendorRequest("supplier." + UUID.randomUUID().toString().substring(0, 4) + "@vendor.com", "Apex Logistics");
        mockMvc.perform(post("/api/v1/vendors/invite")
                        .with(csrf())
                        .cookie(new Cookie("px_session", pmSessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inviteReq)))
                .andExpect(status().isCreated());

        // Forbidden: Audit trail
        mockMvc.perform(get("/api/v1/audit")
                        .cookie(new Cookie("px_session", pmSessionToken)))
                .andExpect(status().isForbidden());

        // Forbidden: Invite internal user
        InviteUserRequest userInvite = new InviteUserRequest("invitee@acme.com", "John", "Doe", null, Set.of(Role.REQUESTER));
        mockMvc.perform(post("/api/v1/users/invite")
                        .with(csrf())
                        .cookie(new Cookie("px_session", pmSessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(userInvite)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("VENDOR_USER: Permitted to access self profile; Forbidden from audit, org settings, and staff operations")
    void testVendorUserPermissionsAndRestrictions() throws Exception {
        // Permitted: Vendor self profile
        mockMvc.perform(get("/api/v1/vendors/me")
                        .cookie(new Cookie("px_session", vendorSessionToken)))
                .andExpect(status().isOk());

        // Forbidden: Audit trail
        mockMvc.perform(get("/api/v1/audit")
                        .cookie(new Cookie("px_session", vendorSessionToken)))
                .andExpect(status().isForbidden());

        // Forbidden: Organization departments
        CreateDepartmentRequest deptReq = new CreateDepartmentRequest("ILLEGAL_DEPT", "Illegal Department");
        mockMvc.perform(post("/api/v1/departments")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendorSessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(deptReq)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Approval Rules Authorization: Only ADMINISTRATOR can view/create; APPROVER, REQUESTER, PM, VENDOR receive 403")
    void testApprovalRulesAuthorization() throws Exception {
        // Permitted: Administrator lists approval rules
        mockMvc.perform(get("/api/v1/approval-rules")
                        .cookie(new Cookie("px_session", adminSessionToken)))
                .andExpect(status().isOk());

        // Forbidden: Approver must NOT see approval rules
        mockMvc.perform(get("/api/v1/approval-rules")
                        .cookie(new Cookie("px_session", approverSessionToken)))
                .andExpect(status().isForbidden());

        // Forbidden: Requester must NOT see approval rules
        mockMvc.perform(get("/api/v1/approval-rules")
                        .cookie(new Cookie("px_session", requesterSessionToken)))
                .andExpect(status().isForbidden());

        // Forbidden: Procurement Manager must NOT see approval rules
        mockMvc.perform(get("/api/v1/approval-rules")
                        .cookie(new Cookie("px_session", pmSessionToken)))
                .andExpect(status().isForbidden());

        // Forbidden: Vendor user must NOT see approval rules
        mockMvc.perform(get("/api/v1/approval-rules")
                        .cookie(new Cookie("px_session", vendorSessionToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Catalog Mutation Authorization: Only PM and ADMIN can mutate; REQUESTER, APPROVER, VENDOR receive 403")
    void testCatalogMutationAuthorization() throws Exception {
        String catJson = """
                {
                    "code": "TEST_CAT_%s",
                    "name": "Test Category",
                    "description": "Category for auth test"
                }
                """.formatted(UUID.randomUUID().toString().substring(0, 8).toUpperCase());

        // Permitted: Procurement Manager creates category
        mockMvc.perform(post("/api/v1/categories")
                        .with(csrf())
                        .cookie(new Cookie("px_session", pmSessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(catJson))
                .andExpect(status().isCreated());

        String catJson2 = """
                {
                    "code": "TEST_CAT_%s",
                    "name": "Test Category 2",
                    "description": "Category for auth test"
                }
                """.formatted(UUID.randomUUID().toString().substring(0, 8).toUpperCase());

        // Forbidden: Requester cannot create category
        mockMvc.perform(post("/api/v1/categories")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(catJson2))
                .andExpect(status().isForbidden());

        // Forbidden: Approver cannot create category
        mockMvc.perform(post("/api/v1/categories")
                        .with(csrf())
                        .cookie(new Cookie("px_session", approverSessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(catJson2))
                .andExpect(status().isForbidden());

        // Forbidden: Vendor cannot create category
        mockMvc.perform(post("/api/v1/categories")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendorSessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(catJson2))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Vendor Directory Isolation: Vendor user cannot access internal vendor directory (/api/v1/vendors)")
    void testVendorDirectoryAccessRestriction() throws Exception {
        // Permitted: Procurement Manager accesses vendor directory
        mockMvc.perform(get("/api/v1/vendors")
                        .cookie(new Cookie("px_session", pmSessionToken)))
                .andExpect(status().isOk());

        // Forbidden: Vendor user is blocked from viewing organization's vendor directory
        mockMvc.perform(get("/api/v1/vendors")
                        .cookie(new Cookie("px_session", vendorSessionToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Bank Details Decryption Authorization: APPROVER receives 403; only PM and ADMIN allowed")
    void testBankDetailsDecryptionRoleRestriction() throws Exception {
        testOrg.setEnableVendorBankDetails(true);
        testOrg = organizationRepository.save(testOrg);

        // Forbidden: Approver cannot view decrypted bank details
        mockMvc.perform(get("/api/v1/vendors/" + testVendor.getId() + "/bank-details/decrypted")
                        .cookie(new Cookie("px_session", approverSessionToken)))
                .andExpect(status().isForbidden());

        // Forbidden: Requester cannot view decrypted bank details
        mockMvc.perform(get("/api/v1/vendors/" + testVendor.getId() + "/bank-details/decrypted")
                        .cookie(new Cookie("px_session", requesterSessionToken)))
                .andExpect(status().isForbidden());

        // Forbidden: Vendor user cannot view decrypted bank details
        mockMvc.perform(get("/api/v1/vendors/" + testVendor.getId() + "/bank-details/decrypted")
                        .cookie(new Cookie("px_session", vendorSessionToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Cross-Tenant Isolation: User from Org A cannot access vendor of Org B")
    void testCrossTenantVendorIsolation() throws Exception {
        String suffix2 = UUID.randomUUID().toString().substring(0, 8);
        Organization org2 = organizationRepository.save(new Organization("TENANT2_" + suffix2, "Second Org " + suffix2, "USD"));
        Vendor foreignVendor = vendorRepository.save(new Vendor(org2.getId(), "VEN-TENANT2-" + suffix2, "Foreign Vendor", "Foreign Legal", "TAX999", "Foreign Contact", "contact@foreign.com"));

        // User from testOrg querying foreign vendor receives 404 (Not Found) without revealing existence
        mockMvc.perform(get("/api/v1/vendors/" + foreignVendor.getId())
                        .cookie(new Cookie("px_session", pmSessionToken)))
                .andExpect(status().isNotFound());
    }
}
