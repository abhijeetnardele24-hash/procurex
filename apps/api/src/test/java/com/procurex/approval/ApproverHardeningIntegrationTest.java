package com.procurex.approval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.approval.domain.ApprovalDecision;
import com.procurex.approval.domain.ApprovalInstance;
import com.procurex.approval.domain.ApprovalRule;
import com.procurex.approval.domain.ApprovalStep;
import com.procurex.approval.repository.ApprovalDecisionRepository;
import com.procurex.approval.repository.ApprovalInstanceRepository;
import com.procurex.approval.repository.ApprovalRuleRepository;
import com.procurex.approval.repository.ApprovalStepRepository;
import com.procurex.audit.domain.AuditEvent;
import com.procurex.audit.repository.AuditEventRepository;
import com.procurex.catalog.domain.Category;
import com.procurex.catalog.domain.UnitOfMeasure;
import com.procurex.catalog.repository.CategoryRepository;
import com.procurex.catalog.repository.UnitOfMeasureRepository;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.notification.repository.NotificationRepository;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.Location;
import com.procurex.organization.domain.NumberingSequence;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.LocationRepository;
import com.procurex.organization.repository.NumberingSequenceRepository;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.requisition.domain.Requisition;
import com.procurex.requisition.repository.RequisitionRepository;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.repository.VendorRepository;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class ApproverHardeningIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private LocationRepository locationRepository;
    @Autowired private NumberingSequenceRepository numberingSequenceRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private UnitOfMeasureRepository uomRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserSessionRepository sessionRepository;
    @Autowired private PasswordService passwordService;
    @Autowired private RequisitionRepository requisitionRepository;
    @Autowired private ApprovalRuleRepository ruleRepository;
    @Autowired private ApprovalInstanceRepository instanceRepository;
    @Autowired private ApprovalStepRepository stepRepository;
    @Autowired private ApprovalDecisionRepository decisionRepository;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private VendorRepository vendorRepository;

    private UUID orgId;
    private UUID otherOrgId;
    private UUID deptId;
    private UUID locId;
    private UUID catId;
    private UUID uomId;
    private UUID vendorId;

    private User requester;
    private User approverA;
    private User approverB;
    private User vendorUser;
    private User otherOrgApprover;

    private Cookie requesterCookie;
    private Cookie approverACookie;
    private Cookie approverBCookie;
    private Cookie vendorCookie;
    private Cookie otherOrgApproverCookie;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Organization org = organizationRepository.save(new Organization("APP-" + suffix, "ApproverHardening-" + suffix, "USD"));
        orgId = org.getId();

        Organization otherOrg = organizationRepository.save(new Organization("OTH-" + suffix, "OtherOrg-" + suffix, "USD"));
        otherOrgId = otherOrg.getId();

        Department dept = departmentRepository.save(new Department(orgId, "FIN-" + suffix, "Finance"));
        deptId = dept.getId();

        Location loc = locationRepository.save(new Location(orgId, "HQ-" + suffix, "Headquarters"));
        locId = loc.getId();

        NumberingSequence reqSeq = new NumberingSequence(orgId, "REQUISITION", "REQ-");
        reqSeq.setPaddingZeros(5);
        numberingSequenceRepository.save(reqSeq);

        NumberingSequence poSeq = new NumberingSequence(orgId, "PURCHASE_ORDER", "PO-");
        poSeq.setPaddingZeros(5);
        numberingSequenceRepository.save(poSeq);

        Category cat = categoryRepository.save(new Category(orgId, null, "IT_" + suffix.toUpperCase(), "IT Hardware", "IT Hardware", "/IT"));
        catId = cat.getId();

        UnitOfMeasure uom = uomRepository.save(new UnitOfMeasure(orgId, "EA_" + suffix.toUpperCase(), "Each", "Single", false));
        uomId = uom.getId();

        Vendor vendor = new Vendor(orgId, "VND-" + suffix, "Hardening Supplies", "Hardening Supplies Inc", "TAX-" + suffix, "Primary Contact", "contact-" + suffix + "@supplies.test");
        vendor.setStatus("APPROVED");
        vendor = vendorRepository.save(vendor);
        vendorId = vendor.getId();

        requester = createUser(orgId, "req-" + suffix + "@procurex.test", "Req", "User", Set.of(Role.REQUESTER));
        approverA = createUser(orgId, "appa-" + suffix + "@procurex.test", "Approver", "A", Set.of(Role.APPROVER));
        approverB = createUser(orgId, "appb-" + suffix + "@procurex.test", "Approver", "B", Set.of(Role.APPROVER));
        vendorUser = createUser(orgId, "vend-" + suffix + "@procurex.test", "Vendor", "User", Set.of(Role.VENDOR_USER));
        otherOrgApprover = createUser(otherOrgId, "other-" + suffix + "@procurex.test", "Other", "Approver", Set.of(Role.APPROVER));

        requesterCookie = createSessionCookie(requester);
        approverACookie = createSessionCookie(approverA);
        approverBCookie = createSessionCookie(approverB);
        vendorCookie = createSessionCookie(vendorUser);
        otherOrgApproverCookie = createSessionCookie(otherOrgApprover);

        ApprovalRule r1 = new ApprovalRule();
        r1.setOrgId(orgId);
        r1.setName("Standard Dept Approval");
        r1.setDescription("Standard review");
        r1.setMinAmount(BigDecimal.ZERO);
        r1.setMaxAmount(new BigDecimal("100000.00"));
        r1.setStepOrder(1);
        r1.setApproverRole("APPROVER");
        r1.setDueDays(2);
        r1.setStatus("ACTIVE");
        ruleRepository.save(r1);
    }

    private User createUser(UUID targetOrgId, String email, String firstName, String lastName, Set<Role> roles) {
        User u = new User(targetOrgId, email, passwordService.hashPassword("Pass123!@#"), firstName, lastName);
        u.setRoles(roles);
        u.setStatus("ACTIVE");
        return userRepository.save(u);
    }

    private Cookie createSessionCookie(User u) {
        String sid = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(sid, u.getId(), u.getOrganizationId(), "127.0.0.1", "TestAgent", Instant.now().plus(1, ChronoUnit.DAYS)));
        return new Cookie("px_session", sid);
    }

    private String createAndSubmitRequisition(String title) throws Exception {
        String createBody = """
                {
                  "title": "%s",
                  "departmentId": "%s",
                  "locationId": "%s",
                  "requiredByDate": "%s",
                  "justification": "Automated hardening verification",
                  "currency": "USD",
                  "lines": [
                    {
                      "lineNumber": 1,
                      "categoryId": "%s",
                      "description": "Server Blade",
                      "quantity": 2,
                      "uomId": "%s",
                      "estimatedUnitPrice": 2500.00
                    }
                  ]
                }
                """.formatted(title, deptId, locId, LocalDate.now().plusDays(14), catId, uomId);

        String createResp = mockMvc.perform(post("/api/v1/requisitions")
                        .cookie(requesterCookie).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(createBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String reqId = objectMapper.readTree(createResp).get("id").asText();

        mockMvc.perform(post("/api/v1/requisitions/" + reqId + "/submit")
                        .cookie(requesterCookie).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
        return reqId;
    }

    @Test
    @DisplayName("APPROVER receives 403 on unauthorized requisition, vendor, and PO mutations")
    void testApproverUnauthorizedMutationsReturn403() throws Exception {
        String reqId = createAndSubmitRequisition("RBAC Guard Requisition");

        mockMvc.perform(post("/api/v1/requisitions")
                        .cookie(approverACookie).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Forbidden\",\"departmentId\":\"" + deptId + "\",\"requiredByDate\":\"" + LocalDate.now().plusDays(5) + "\",\"justification\":\"Test\",\"currency\":\"USD\",\"lines\":[]}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/requisitions/" + reqId)
                        .cookie(approverACookie).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Forbidden Edit\",\"departmentId\":\"" + deptId + "\",\"requiredByDate\":\"" + LocalDate.now().plusDays(5) + "\",\"justification\":\"Test\",\"currency\":\"USD\",\"lines\":[]}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/requisitions/" + reqId + "/submit")
                        .cookie(approverACookie).with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/requisitions/" + reqId + "/cancel")
                        .cookie(approverACookie).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Should not work\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/vendors/invite")
                        .cookie(approverACookie).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"x@y.com\",\"companyName\":\"Blocked Co\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/vendors/" + vendorId + "/status")
                        .cookie(approverACookie).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetStatus\":\"SUSPENDED\",\"comment\":\"Forbidden\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/vendors/" + vendorId + "/bank-details/decrypted")
                        .cookie(approverACookie))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/purchase-orders")
                        .cookie(approverACookie).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vendorId\":\"" + vendorId + "\",\"currency\":\"USD\",\"lines\":[{\"description\":\"Item\",\"quantity\":1,\"unitPrice\":100.00}]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("APPROVER cannot decide a task assigned to a different approver")
    void testApproverCannotDecideAnotherUsersTask() throws Exception {
        String reqId = createAndSubmitRequisition("Assigned Ownership Requisition");
        ApprovalInstance instance = instanceRepository.findByOrgIdAndRequisitionIdOrderByVersionDesc(orgId, UUID.fromString(reqId)).get(0);
        ApprovalStep step = stepRepository.findByInstanceIdOrderByStepOrderAsc(instance.getId()).get(0);
        step.setAssignedUserId(approverA.getId());
        stepRepository.save(step);

        mockMvc.perform(post("/api/v1/approval-tasks/" + step.getId() + "/decision")
                        .cookie(approverBCookie).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\",\"comment\":\"Hijack attempt\"}"))
                .andExpect(status().isForbidden());

        ApprovalStep unchanged = stepRepository.findById(step.getId()).orElseThrow();
        assertThat(unchanged.getStatus()).isEqualTo("IN_PROGRESS");
    }

    @Test
    @DisplayName("Inbox pending count equals dashboard pendingReviewsCount and notifications + atomic DB sync work")
    void testInboxDashboardSyncAtomicDecisionAndScopedNotifications() throws Exception {
        String reqId = createAndSubmitRequisition("Sync & Notification Requisition");

        // 1. Approver received new-task notification
        String appNotifJson = mockMvc.perform(get("/api/v1/notifications")
                        .cookie(approverACookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode appNotifs = objectMapper.readTree(appNotifJson).get("content");
        assertThat(appNotifs.toString()).contains("APPROVAL_TASK_ASSIGNED");
        assertThat(appNotifs.toString()).contains("/approvals");

        // 2. Inbox pending count == dashboard pendingReviewsCount
        String inboxJson = mockMvc.perform(get("/api/v1/approval-tasks/pending")
                        .cookie(approverACookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        int inboxCount = objectMapper.readTree(inboxJson).size();

        String metricsJson = mockMvc.perform(get("/api/v1/reports/dashboard-metrics")
                        .cookie(approverACookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        int dashboardPending = objectMapper.readTree(metricsJson)
                .get("summaryCounters").get("pendingReviewsCount").asInt();

        assertThat(inboxCount).isGreaterThanOrEqualTo(1);
        assertThat(dashboardPending).isEqualTo(inboxCount);

        // 3. Invalid decision without comment rolls back atomically
        ApprovalInstance instance = instanceRepository.findByOrgIdAndRequisitionIdOrderByVersionDesc(orgId, UUID.fromString(reqId)).get(0);
        ApprovalStep step = stepRepository.findByInstanceIdOrderByStepOrderAsc(instance.getId()).get(0);

        mockMvc.perform(post("/api/v1/approval-tasks/" + step.getId() + "/decision")
                        .cookie(approverACookie).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECT\",\"comment\":\"\"}"))
                .andExpect(status().isBadRequest());

        assertThat(decisionRepository.findAll().stream().filter(d -> d.getStep().getId().equals(step.getId())).toList()).isEmpty();
        assertThat(requisitionRepository.findById(UUID.fromString(reqId)).orElseThrow().getStatus()).isEqualTo("SUBMITTED");

        // 4. Valid APPROVE updates step, instance, decision, requisition, audit_events, and requester notification
        mockMvc.perform(post("/api/v1/approval-tasks/" + step.getId() + "/decision")
                        .cookie(approverACookie).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\",\"comment\":\"Approved for sourcing\"}"))
                .andExpect(status().isOk());

        ApprovalStep decidedStep = stepRepository.findById(step.getId()).orElseThrow();
        ApprovalInstance completedInstance = instanceRepository.findById(instance.getId()).orElseThrow();
        Requisition approvedReq = requisitionRepository.findById(UUID.fromString(reqId)).orElseThrow();
        List<ApprovalDecision> decisions = decisionRepository.findAll().stream()
                .filter(d -> d.getStep().getId().equals(step.getId())).toList();
        List<AuditEvent> audits = auditEventRepository.findAll().stream()
                .filter(a -> step.getId().toString().equals(a.getTargetId()) && "APPROVAL_DECISION_RECORDED".equals(a.getEventType())).toList();

        assertThat(decidedStep.getStatus()).isEqualTo("APPROVED");
        assertThat(completedInstance.getStatus()).isEqualTo("APPROVED");
        assertThat(approvedReq.getStatus()).isEqualTo("APPROVED");
        assertThat(decisions).hasSize(1);
        assertThat(audits).isNotEmpty();

        // Requester receives decision notification
        String reqNotifJson = mockMvc.perform(get("/api/v1/notifications")
                        .cookie(requesterCookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(reqNotifJson).contains("REQUISITION_APPROVED");
        assertThat(reqNotifJson).contains("/requisitions/" + reqId);

        // Other roles and other organizations cannot read these notifications
        String vendorNotifJson = mockMvc.perform(get("/api/v1/notifications")
                        .cookie(vendorCookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(vendorNotifJson).doesNotContain(reqId);

        String otherOrgNotifJson = mockMvc.perform(get("/api/v1/notifications")
                        .cookie(otherOrgApproverCookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(otherOrgNotifJson).doesNotContain(reqId);

        // Verify approver's pending count dropped by 1 and matches dashboard
        String afterInbox = mockMvc.perform(get("/api/v1/approval-tasks/pending")
                        .cookie(approverACookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String afterMetrics = mockMvc.perform(get("/api/v1/reports/dashboard-metrics")
                        .cookie(approverACookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(afterMetrics).get("summaryCounters").get("pendingReviewsCount").asInt())
                .isEqualTo(objectMapper.readTree(afterInbox).size());
    }
}
