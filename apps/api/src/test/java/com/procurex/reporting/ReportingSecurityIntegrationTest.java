package com.procurex.reporting;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.approval.domain.ApprovalInstance;
import com.procurex.approval.domain.ApprovalStep;
import com.procurex.approval.repository.ApprovalInstanceRepository;
import com.procurex.approval.repository.ApprovalStepRepository;
import com.procurex.audit.repository.AuditEventRepository;
import com.procurex.requisition.domain.Requisition;
import com.procurex.requisition.repository.RequisitionRepository;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.order.domain.PoStatus;
import com.procurex.order.domain.PurchaseOrder;
import com.procurex.order.repository.PurchaseOrderRepository;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.reporting.dto.ReportingDtos.*;
import com.procurex.reporting.service.ReportingService;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.domain.VendorUser;
import com.procurex.vendor.repository.VendorRepository;
import com.procurex.vendor.repository.VendorUserRepository;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class ReportingSecurityIntegrationTest {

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
    private PasswordService passwordService;

    @Autowired
    private VendorRepository vendorRepository;

    @Autowired
    private VendorUserRepository vendorUserRepository;

    @Autowired
    private PurchaseOrderRepository poRepository;

    @Autowired
    private ReportingService reportingService;

    @Autowired
    private AuditEventRepository auditEventRepository;

    @Autowired
    private RequisitionRepository requisitionRepository;

    @Autowired
    private ApprovalInstanceRepository approvalInstanceRepository;

    @Autowired
    private ApprovalStepRepository approvalStepRepository;

    private Organization org;
    private Department dept;
    private User adminUser;
    private User requesterUser;
    private User approverUser;
    private User vendorUser;
    private Vendor vendor;

    private String adminSessionId;
    private String requesterSessionId;
    private String approverSessionId;
    private String vendorSessionId;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        org = organizationRepository.save(new Organization("TENANT_RPT_" + suffix, "Reporting Org " + suffix, "USD"));
        dept = departmentRepository.save(new Department(org.getId(), "FIN_" + suffix, "Finance"));

        adminUser = createUser("admin." + suffix + "@procurex.io", Set.of(Role.ADMINISTRATOR));
        adminSessionId = createSession(adminUser);

        requesterUser = createUser("req." + suffix + "@procurex.io", Set.of(Role.REQUESTER));
        requesterSessionId = createSession(requesterUser);

        approverUser = createUser("app." + suffix + "@procurex.io", Set.of(Role.APPROVER));
        approverSessionId = createSession(approverUser);

        vendorUser = createUser("ven." + suffix + "@apex.io", Set.of(Role.VENDOR_USER));
        vendorSessionId = createSession(vendorUser);

        vendor = new Vendor(org.getId(), "VEN-RPT-" + suffix, "=FormulaExploit Vendor", "Apex LLC", "TAX-RPT-" + suffix, "Contact", "vendor@apex.io");
        vendor = vendorRepository.save(vendor);
        vendorUserRepository.save(new VendorUser(vendorUser.getId(), vendor.getId()));

        // Seed some purchase orders: 2 POs for this vendor (count < 3 to test side-channel suppression FR-RPT-007)
        PurchaseOrder po1 = new PurchaseOrder(org.getId(), "PO-2026-RPT01", vendor, "USD", adminUser.getId());
        po1.setStatus(PoStatus.ISSUED);
        po1.setTotalAmount(new BigDecimal("1500.00"));
        poRepository.save(po1);

        PurchaseOrder po2 = new PurchaseOrder(org.getId(), "PO-2026-RPT02", vendor, "USD", adminUser.getId());
        po2.setStatus(PoStatus.PENDING_APPROVAL);
        po2.setTotalAmount(new BigDecimal("2500.00"));
        poRepository.save(po2);

        // Seed 1 pending approval task for approverUser
        Requisition req = new Requisition();
        req.setOrgId(org.getId());
        req.setRequisitionNumber("REQ-RPT-" + suffix);
        req.setTitle("Reporting Approval Requisition");
        req.setRequesterId(requesterUser.getId());
        req.setDepartmentId(dept.getId());
        req.setRequiredByDate(java.time.LocalDate.now().plusDays(10));
        req.setJustification("Reporting test");
        req.setCurrency("USD");
        req.setTotalAmount(new BigDecimal("2500.00"));
        req.setStatus("UNDER_APPROVAL");
        req = requisitionRepository.save(req);

        ApprovalInstance instance = new ApprovalInstance(org.getId(), req.getId(), 1, 1);
        ApprovalStep step = new ApprovalStep(1, "Finance Review", "APPROVER", approverUser.getId(), new BigDecimal("50000.00"), Instant.now().plus(2, ChronoUnit.DAYS));
        step.setStatus("IN_PROGRESS");
        instance.addStep(step);
        approvalInstanceRepository.save(instance);
    }

    private User createUser(String email, Set<Role> roles) {
        User user = new User(org.getId(), email, passwordService.hashPassword("Pass123!"), "Test", "User");
        user.setRoles(new HashSet<>(roles));
        user.setDepartmentId(dept.getId());
        return userRepository.save(user);
    }

    private String createSession(User user) {
        String token = UUID.randomUUID().toString();
        UserSession session = new UserSession(token, user.getId(), org.getId(),
                "127.0.0.1", "JUnit-Test", Instant.now().plus(24, ChronoUnit.HOURS));
        sessionRepository.save(session);
        return token;
    }

    @Test
    @DisplayName("FR-RPT-001: The system shall provide role-specific dashboards with counts and values for actionable and recent records")
    void testRoleSpecificDashboardMetrics() throws Exception {
        // 1. Admin gets org-wide counters
        mockMvc.perform(get("/api/v1/reports/dashboard-metrics")
                        .cookie(new Cookie("px_session", adminSessionId))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMINISTRATOR"))
                .andExpect(jsonPath("$.summaryCounters.orderCount").value(2));

        // 2. Requester gets requisition metrics
        mockMvc.perform(get("/api/v1/reports/dashboard-metrics")
                        .cookie(new Cookie("px_session", requesterSessionId))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("REQUESTER"));

        // 3. Approver gets approval workload
        mockMvc.perform(get("/api/v1/reports/dashboard-metrics")
                        .cookie(new Cookie("px_session", approverSessionId))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("APPROVER"))
                .andExpect(jsonPath("$.summaryCounters.pendingReviewsCount").value(1));

        // 4. Vendor user gets vendor isolated counts
        mockMvc.perform(get("/api/v1/reports/dashboard-metrics")
                        .cookie(new Cookie("px_session", vendorSessionId))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("VENDOR_USER"))
                .andExpect(jsonPath("$.summaryCounters.totalOrdersCount").value(2));
    }

    @Test
    @DisplayName("FR-RPT-002: Authorized users shall filter reports by organization, department, vendor, category, status, owner, and date range")
    void testProcurementReportFiltering() throws Exception {
        // Filter by status=ISSUED
        mockMvc.perform(get("/api/v1/reports/procurement-summary?status=ISSUED")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].referenceNumber").value("PO-2026-RPT01"));

        // Filter by status=PENDING_APPROVAL
        mockMvc.perform(get("/api/v1/reports/procurement-summary?status=PENDING_APPROVAL")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].referenceNumber").value("PO-2026-RPT02"));
    }

    @Test
    @DisplayName("FR-RPT-003: Report results shall enforce the same authorization rules as transactional screens")
    void testReportEnforcesTenantAndRoleAuthorization() throws Exception {
        // Admin gets spend by department
        mockMvc.perform(get("/api/v1/reports/spend-by-department")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Negative: Vendor user denied access to internal spend report
        mockMvc.perform(get("/api/v1/reports/spend-by-department")
                        .cookie(new Cookie("px_session", vendorSessionId)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("FR-RPT-004: The system shall export permitted report data to CSV and neutralize formula injection")
    void testSafeCsvExportWithFormulaInjectionSanitization() throws Exception {
        ExportRequest req = new ExportRequest("SPEND_REPORT", null, null, null, null, null, null);

        String responseContent = mockMvc.perform(post("/api/v1/reports/export/csv")
                        .cookie(new Cookie("px_session", adminSessionId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exportToken").isNotEmpty())
                .andExpect(jsonPath("$.rowCount").value(2))
                .andReturn().getResponse().getContentAsString();

        ExportTokenResponse tokenRes = objectMapper.readValue(responseContent, ExportTokenResponse.class);

        String csv = mockMvc.perform(get("/api/v1/reports/export/download/" + tokenRes.exportToken())
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // Formula injection neutralized: '=FormulaExploit Vendor' is escaped with single quote
        assertThat(csv).contains("PO-2026-RPT01");
        assertThat(csv).doesNotContain("\"=FormulaExploit Vendor\"");
        assertThat(csv).contains("\"'=FormulaExploit Vendor\"");
    }

    @Test
    @DisplayName("FR-RPT-005: An export shall record the requesting user, report, filters, time, and result size")
    void testExportAuditLogging() throws Exception {
        ExportRequest req = new ExportRequest("AUDIT_TEST", null, null, null, null, null, null);

        mockMvc.perform(post("/api/v1/reports/export/csv")
                        .cookie(new Cookie("px_session", adminSessionId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        // Verify export history endpoint
        mockMvc.perform(get("/api/v1/reports/export-history")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(greaterThanOrEqualTo(1)));

        // Verify audit event was logged
        var logs = auditEventRepository.findByOrganizationIdOrderByServerTimestampDesc(org.getId());
        assertThat(logs.stream().anyMatch(l -> "REPORT_EXPORTED".equals(l.getEventType()))).isTrue();
    }

    @Test
    @DisplayName("FR-RPT-006: Large exports shall run asynchronously and provide a time-limited authorized download")
    void testAsyncExportAndDownloadToken() throws Exception {
        ExportRequest req = new ExportRequest("ASYNC_REPORT", null, null, null, null, null, null);

        // Async export endpoint
        String res = mockMvc.perform(post("/api/v1/reports/export/async")
                        .cookie(new Cookie("px_session", adminSessionId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exportToken").isNotEmpty())
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        ExportTokenResponse tokenRes = objectMapper.readValue(res, ExportTokenResponse.class);

        // Download via token
        mockMvc.perform(get("/api/v1/reports/export/download/" + tokenRes.exportToken())
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("FR-RPT-007: Users shall not be able to infer restricted vendor or quotation data through counts, search suggestions, or exported fields")
    void testPreventInformationLeakageInAggregates() throws Exception {
        // Sourcing overview groups cells with count < 3 into Other / Aggregated Group
        mockMvc.perform(get("/api/v1/reports/sourcing-overview")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].categoryName").value("Other / Aggregated Group"));
    }
}
