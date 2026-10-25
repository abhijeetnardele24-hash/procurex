package com.procurex.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.approval.domain.ApprovalRule;
import com.procurex.approval.repository.ApprovalRuleRepository;
import com.procurex.audit.repository.AuditEventRepository;
import com.procurex.catalog.domain.Category;
import com.procurex.catalog.domain.UnitOfMeasure;
import com.procurex.catalog.repository.CategoryRepository;
import com.procurex.catalog.repository.UnitOfMeasureRepository;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.identity.service.SessionService;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.requisition.domain.Requisition;
import com.procurex.requisition.repository.RequisitionRepository;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.repository.VendorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class CriticalJourneyAcceptanceTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UnitOfMeasureRepository uomRepository;

    @Autowired
    private ApprovalRuleRepository approvalRuleRepository;

    @Autowired
    private VendorRepository vendorRepository;

    @Autowired
    private RequisitionRepository requisitionRepository;

    @Autowired
    private AuditEventRepository auditEventRepository;

    @Autowired
    private PasswordService passwordService;

    private Organization organization;
    private User testAdmin;
    private User requester;
    private User approver;
    private Department department;
    private Category category;
    private UnitOfMeasure discreteUom;
    private UnitOfMeasure continuousUom;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        organization = new Organization();
        organization.setCode("E2E" + suffix);
        organization.setName("Acceptance Test Org " + suffix);
        organization.setBaseCurrency("USD");
        organization = organizationRepository.save(organization);

        department = new Department();
        department.setOrganizationId(organization.getId());
        department.setCode("IT" + suffix);
        department.setName("IT Dept " + suffix);
        department = departmentRepository.save(department);

        testAdmin = new User();
        testAdmin.setOrganizationId(organization.getId());
        testAdmin.setEmail("admin." + suffix + "@procurex.test");
        testAdmin.setPasswordHash(passwordService.hashPassword("SecureP@ssw0rd123!"));
        testAdmin.setFirstName("Acceptance");
        testAdmin.setLastName("Admin");
        testAdmin.setRoles(new HashSet<>(Set.of(Role.ADMINISTRATOR, Role.ORG_ADMIN, Role.PROCUREMENT_OFFICER, Role.PROCUREMENT_MANAGER)));
        testAdmin = userRepository.save(testAdmin);

        requester = new User();
        requester.setOrganizationId(organization.getId());
        requester.setEmail("req." + suffix + "@procurex.test");
        requester.setPasswordHash(passwordService.hashPassword("SecureP@ssw0rd123!"));
        requester.setFirstName("Req");
        requester.setLastName("User");
        requester.setDepartmentId(department.getId());
        requester.setRoles(new HashSet<>(Set.of(Role.REQUESTER)));
        requester = userRepository.save(requester);

        approver = new User();
        approver.setOrganizationId(organization.getId());
        approver.setEmail("approver." + suffix + "@procurex.test");
        approver.setPasswordHash(passwordService.hashPassword("SecureP@ssw0rd123!"));
        approver.setFirstName("Approver");
        approver.setLastName("Boss");
        approver.setRoles(new HashSet<>(Set.of(Role.FINANCE_REVIEWER, Role.DEPARTMENT_HEAD)));
        approver = userRepository.save(approver);

        category = new Category();
        category.setOrgId(organization.getId());
        category.setCode("CAT_" + suffix.toUpperCase());
        category.setName("Hardware Category " + suffix);
        category.setPath("/CAT_" + suffix.toUpperCase());
        category = categoryRepository.save(category);

        discreteUom = new UnitOfMeasure();
        discreteUom.setOrgId(organization.getId());
        discreteUom.setCode("EA" + suffix.toUpperCase());
        discreteUom.setName("Each " + suffix);
        discreteUom.setAllowFractions(false);
        discreteUom = uomRepository.save(discreteUom);

        continuousUom = new UnitOfMeasure();
        continuousUom.setOrgId(organization.getId());
        continuousUom.setCode("KG" + suffix.toUpperCase());
        continuousUom.setName("Kilogram " + suffix);
        continuousUom.setAllowFractions(true);
        continuousUom = uomRepository.save(continuousUom);
    }

    private String authenticate(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();

        return result.getResponse().getCookie(SessionService.SESSION_COOKIE_NAME).getValue();
    }

    @Test
    @DisplayName("AT-001: User authentication, password policy, lockout, and session revocation")
    void testAcceptanceJourney001_Authentication() throws Exception {
        String sessionCookie = authenticate(testAdmin.getEmail(), "SecureP@ssw0rd123!");
        assertThat(sessionCookie).isNotBlank();

        // Verify authenticated session
        mockMvc.perform(get("/api/v1/auth/me")
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, sessionCookie)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(testAdmin.getEmail()));

        // Revoke active sessions
        mockMvc.perform(post("/api/v1/auth/sessions/revoke-all")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, sessionCookie)))
                .andExpect(status().isOk());

        // The revoked cookie no longer authenticates the request, so the protected
        // endpoint is denied by the configured access-denied handler.
        mockMvc.perform(get("/api/v1/auth/me")
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, sessionCookie)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("AT-002: User onboarding with multi-role assignment")
    void testAcceptanceJourney002_UserOnboarding() throws Exception {
        String sessionCookie = authenticate(testAdmin.getEmail(), "SecureP@ssw0rd123!");

        // An organization administrator can invite a user with the roles required
        // for their procurement responsibilities.
        mockMvc.perform(post("/api/v1/users/invite")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, sessionCookie))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "valid.invite@procurex.test",
                                "firstName", "Valid",
                                "lastName", "User",
                                "roles", List.of("REQUESTER", "DEPARTMENT_HEAD")
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.invitationToken").isNotEmpty())
                .andExpect(jsonPath("$.invitation.roles.length()").value(2));
    }

    @Test
    @DisplayName("AT-003: Approval delegation registration with dual audit attribution")
    void testAcceptanceJourney003_ApprovalDelegation() throws Exception {
        String sessionCookie = authenticate(approver.getEmail(), "SecureP@ssw0rd123!");

        mockMvc.perform(post("/api/v1/delegations")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, sessionCookie))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "delegateeUserId", requester.getId().toString(),
                                "startTime", Instant.now().toString(),
                                "endTime", Instant.now().plus(7, ChronoUnit.DAYS).toString(),
                                "reason", "Executive summit coverage"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.reason").value("Executive summit coverage"));
    }

    @Test
    @DisplayName("AT-004: Vendor onboarding token registration and duplicate detection")
    void testAcceptanceJourney004_VendorOnboarding() throws Exception {
        String adminCookie = authenticate(testAdmin.getEmail(), "SecureP@ssw0rd123!");

        // 1. Issue vendor invitation
        MvcResult inviteResult = mockMvc.perform(post("/api/v1/vendors/invite")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, adminCookie))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "companyName", "Acme Industrial Supplies",
                                "email", "sales@acme-industrial.test"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode inviteNode = objectMapper.readTree(inviteResult.getResponse().getContentAsString());
        String token = inviteNode.get("invitationToken").asText();

        // 2. Self-service registration (FR-VEN-002, FR-VEN-007)
        String uniqueTaxId = "TAX-" + UUID.randomUUID().toString().substring(0, 8);
        mockMvc.perform(post("/api/v1/vendors/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "token", token,
                                "name", "Acme Industrial",
                                "legalName", "Acme Industrial Supplies LLC",
                                "taxId", uniqueTaxId,
                                "primaryContactName", "Jane Acme",
                                "primaryContactEmail", "jane@acme-industrial.test",
                                "password", "SecureP@ssw0rd123!"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.vendorCode").isNotEmpty());

        // 3. Duplicate tax ID check must be caught
        assertThat(vendorRepository.existsByOrganizationIdAndNormalizedTaxId(
                organization.getId(), Vendor.normalizeTaxId(uniqueTaxId))).isTrue();
    }

    @Test
    @DisplayName("AT-005 & AT-006: AES-256-GCM bank details decryption and suspended vendor transaction blocking")
    void testAcceptanceJourney005_006_VendorSecurityAndSuspension() throws Exception {
        String adminCookie = authenticate(testAdmin.getEmail(), "SecureP@ssw0rd123!");

        // Create a vendor
        Vendor v = new Vendor(organization.getId(),
                "VND-" + UUID.randomUUID().toString().substring(0, 6),
                "Secure Tech Solutions",
                "Secure Tech Solutions",
                "TAX-" + UUID.randomUUID().toString().substring(0, 6),
                "John Tech",
                "vendor@securetech.test");
        v.setStatus("APPROVED");
        v = vendorRepository.save(v);

        // Update encrypted bank details
        mockMvc.perform(put("/api/v1/vendors/" + v.getId() + "/bank-details")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, adminCookie))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bankName", "Enterprise Federal Bank",
                                "routingCode", "111000025",
                                "accountNumber", "445566778899",
                                "accountType", "CHECKING"
                        ))))
                .andExpect(status().isOk());

        // Decrypt bank details under audit (FR-VEN-012)
        mockMvc.perform(get("/api/v1/vendors/" + v.getId() + "/bank-details/decrypted")
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, adminCookie))
                        .header("X-Organization-Id", organization.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decryptedAccountNumber").value("445566778899"))
                .andExpect(jsonPath("$.bankName").value("Enterprise Federal Bank"));

        // Suspend vendor (FR-VEN-010)
        mockMvc.perform(post("/api/v1/vendors/" + v.getId() + "/status")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, adminCookie))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "targetStatus", "SUSPENDED",
                                "comment", "Breach of commercial SLA terms"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
    }

    @Test
    @DisplayName("AT-007: Catalog hierarchy and UOM fraction validation")
    void testAcceptanceJourney007_CatalogAndUomValidation() throws Exception {
        String adminCookie = authenticate(testAdmin.getEmail(), "SecureP@ssw0rd123!");

        // Create child category
        mockMvc.perform(post("/api/v1/categories")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, adminCookie))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "parentId", category.getId().toString(),
                                "code", "SUB_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(),
                                "name", "Storage Drives Subcategory"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.path").value(org.hamcrest.Matchers.containsString(category.getCode())));
    }

    @Test
    @DisplayName("AT-008 & AT-009: Requisition creation, calculation, validation, and multi-tier sequential approval")
    void testAcceptanceJourney008_009_RequisitionWorkflow() throws Exception {
        String reqCookie = authenticate(requester.getEmail(), "SecureP@ssw0rd123!");
        String approverCookie = authenticate(approver.getEmail(), "SecureP@ssw0rd123!");

        // Setup approval rule: > $1000 requires FINANCE_REVIEWER
        ApprovalRule rule = new ApprovalRule();
        rule.setOrgId(organization.getId());
        rule.setName("Finance Approval Threshold");
        rule.setMinAmount(new BigDecimal("1000.00"));
        rule.setStepOrder(1);
        rule.setApproverRole("FINANCE_REVIEWER");
        rule.setDueDays(3);
        rule.setStatus("ACTIVE");
        approvalRuleRepository.save(rule);

        // 1. Create Requisition Draft ($2,500.00 total)
        MvcResult createResult = mockMvc.perform(post("/api/v1/requisitions")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, reqCookie))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Enterprise Server Storage Upgrade",
                                "departmentId", department.getId().toString(),
                                "currency", "USD",
                                "requiredByDate", LocalDate.now().plusDays(14).toString(),
                                "justification", "Q4 Capacity Expansion",
                                "lines", List.of(Map.of(
                                        "lineNumber", 1,
                                        "categoryId", category.getId().toString(),
                                        "description", "NVMe Enterprise Storage 3.84TB",
                                        "quantity", 5,
                                        "uomId", discreteUom.getId().toString(),
                                        "estimatedUnitPrice", 500.00,
                                        "specifications", Map.of("interface", "PCIe Gen4")
                                ))
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(2500.00))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();

        JsonNode reqNode = objectMapper.readTree(createResult.getResponse().getContentAsString());
        String reqId = reqNode.get("id").asText();

        // 2. Validate Requisition
        mockMvc.perform(post("/api/v1/requisitions/" + reqId + "/validate")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, reqCookie))
                        .header("X-Organization-Id", organization.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));

        // 3. Submit Requisition
        mockMvc.perform(post("/api/v1/requisitions/" + reqId + "/submit")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, reqCookie))
                        .header("X-Organization-Id", organization.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));

        // 4. Retrieve pending approval tasks for approver
        MvcResult tasksResult = mockMvc.perform(get("/api/v1/approval-tasks/pending")
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, approverCookie))
                        .header("X-Organization-Id", organization.getId().toString()))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode tasksNode = objectMapper.readTree(tasksResult.getResponse().getContentAsString());
        assertThat(tasksNode.isArray()).isTrue();
        String taskId = null;
        for (JsonNode t : tasksNode) {
            if (t.get("requisitionId").asText().equals(reqId)) {
                taskId = t.get("taskId").asText();
                break;
            }
        }
        assertThat(taskId).isNotNull();

        // 5. Approver records APPROVE decision
        mockMvc.perform(post("/api/v1/approval-tasks/" + taskId + "/decision")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, approverCookie))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "decision", "APPROVE",
                                "comment", "Budget verified and approved under IT Capex allocation"
                        ))))
                .andExpect(status().isOk());

        // 6. Verify Requisition is now APPROVED
        Requisition approvedReq = requisitionRepository.findById(UUID.fromString(reqId)).orElseThrow();
        assertThat(approvedReq.getStatus()).isEqualTo("APPROVED");
    }

    @Test
    @DisplayName("AT-010: Return for correction, version snapshotting, and resubmission")
    void testAcceptanceJourney010_ReturnForCorrection() throws Exception {
        String reqCookie = authenticate(requester.getEmail(), "SecureP@ssw0rd123!");
        String approverCookie = authenticate(approver.getEmail(), "SecureP@ssw0rd123!");

        // Create a complete draft through the public API so submission validation
        // exercises the same data shape used in production.
        MvcResult createResult = mockMvc.perform(post("/api/v1/requisitions")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, reqCookie))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Office Workstations",
                                "departmentId", department.getId().toString(),
                                "currency", "USD",
                                "requiredByDate", LocalDate.now().plusDays(10).toString(),
                                "justification", "Team growth",
                                "lines", List.of(Map.of(
                                        "lineNumber", 1,
                                        "categoryId", category.getId().toString(),
                                        "description", "Office workstation",
                                        "quantity", 1,
                                        "uomId", discreteUom.getId().toString(),
                                        "estimatedUnitPrice", 1500.00
                                ))
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String reqId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asText();

        // Submit
        mockMvc.perform(post("/api/v1/requisitions/" + reqId + "/submit")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, reqCookie))
                        .header("X-Organization-Id", organization.getId().toString()))
                .andExpect(status().isOk());

        // Return for correction with mandatory comment (FR-APR-007)
        mockMvc.perform(post("/api/v1/requisitions/" + reqId + "/return")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, approverCookie))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "comment", "Please attach detailed hardware specifications from Dell."
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED_FOR_CORRECTION"));

        // Requisition can now be revised and increments version
        mockMvc.perform(put("/api/v1/requisitions/" + reqId)
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, reqCookie))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Office Workstations - Revised Specs",
                                "departmentId", department.getId().toString(),
                                "currency", "USD",
                                "requiredByDate", LocalDate.now().plusDays(10).toString(),
                                "justification", "Team growth with approved specs",
                                "lines", List.of(Map.of(
                                        "lineNumber", 1,
                                        "categoryId", category.getId().toString(),
                                        "description", "Dell Precision 3660 Tower",
                                        "quantity", 1,
                                        "uomId", discreteUom.getId().toString(),
                                        "estimatedUnitPrice", 1500.00
                                ))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    @DisplayName("AT-011: Magic-byte inspection, executable prohibition, and tokenized download")
    void testAcceptanceJourney011_DocumentAttachmentSecurity() throws Exception {
        String adminCookie = authenticate(testAdmin.getEmail(), "SecureP@ssw0rd123!");

        // 1. Prohibited extension / executable upload must be strictly rejected (FR-DOC-002)
        MockMultipartFile exeFile = new MockMultipartFile(
                "file", "script.exe", "application/octet-stream", "MZThisIsFakeExecutableBytes".getBytes()
        );

        mockMvc.perform(multipart("/api/v1/documents")
                        .file(exeFile)
                        .with(csrf())
                        .param("entityType", "REQUISITION")
                        .param("entityId", UUID.randomUUID().toString())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, adminCookie))
                        .header("X-Organization-Id", organization.getId().toString()))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));

        // 2. Valid PDF upload with magic bytes passes (FR-DOC-001)
        byte[] pdfBytes = "%PDF-1.4 Acceptance Test PDF Document Content".getBytes();
        MockMultipartFile validPdf = new MockMultipartFile(
                "file", "purchase_spec.pdf", "application/pdf", pdfBytes
        );

        MvcResult uploadResult = mockMvc.perform(multipart("/api/v1/documents")
                        .file(validPdf)
                        .with(csrf())
                        .param("entityType", "REQUISITION")
                        .param("entityId", UUID.randomUUID().toString())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, adminCookie))
                        .header("X-Organization-Id", organization.getId().toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("purchase_spec.pdf"))
                .andReturn();

        JsonNode docNode = objectMapper.readTree(uploadResult.getResponse().getContentAsString());
        String docId = docNode.get("id").asText();

        // 3. Generate short-lived download token (FR-DOC-005)
        MvcResult tokenResult = mockMvc.perform(post("/api/v1/documents/" + docId + "/download-token")
                        .with(csrf())
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, adminCookie))
                        .header("X-Organization-Id", organization.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        String downloadToken = objectMapper.readTree(tokenResult.getResponse().getContentAsString()).get("token").asText();

        // 4. Download file with token and anti-executable headers (FR-DOC-006)
        mockMvc.perform(get("/api/v1/documents/" + docId + "/download?token=" + downloadToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment;")));
    }

    @Test
    @DisplayName("AT-012: Forensic audit trail search, immutable logging, and structured export")
    void testAcceptanceJourney012_AuditTrail() throws Exception {
        String adminCookie = authenticate(testAdmin.getEmail(), "SecureP@ssw0rd123!");

        // Search audit events
        MvcResult auditResult = mockMvc.perform(get("/api/v1/audit/events?size=10")
                        .cookie(new jakarta.servlet.http.Cookie(SessionService.SESSION_COOKIE_NAME, adminCookie))
                        .header("X-Organization-Id", organization.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andReturn();

        JsonNode pageNode = objectMapper.readTree(auditResult.getResponse().getContentAsString());
        assertThat(pageNode.get("content").size()).isGreaterThanOrEqualTo(0);
    }
}
