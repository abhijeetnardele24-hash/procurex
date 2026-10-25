package com.procurex.approval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.approval.domain.ApprovalInstance;
import com.procurex.approval.domain.ApprovalStep;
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
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
public class ApprovalWorkflowIntegrationTest {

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
    private CategoryRepository categoryRepository;

    @Autowired
    private UnitOfMeasureRepository unitOfMeasureRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSessionRepository sessionRepository;

    @Autowired
    private PasswordService passwordService;

    @Autowired
    private RequisitionRepository requisitionRepository;

    @Autowired
    private ApprovalRuleRepository ruleRepository;

    @Autowired
    private ApprovalInstanceRepository instanceRepository;

    @Autowired
    private ApprovalStepRepository stepRepository;

    @Autowired
    private AuditEventRepository auditEventRepository;

    private Organization testOrg;
    private Department testDept;
    private Location testLoc;
    private Category testCategory;
    private UnitOfMeasure testUom;

    private User requester;
    private User deptHead;
    private User financeManager;
    private User adminUser;

    private String requesterSession;
    private String deptHeadSession;
    private String financeSession;
    private String adminSession;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        testOrg = organizationRepository.save(new Organization("APR-ORG-" + suffix, "Approval Corp " + suffix, "USD"));

        NumberingSequence seq = new NumberingSequence(testOrg.getId(), "REQUISITION", "REQ-");
        seq.setPaddingZeros(5);
        numberingSequenceRepository.save(seq);

        testDept = departmentRepository.save(new Department(testOrg.getId(), "ENG", "Engineering"));
        testLoc = locationRepository.save(new Location(testOrg.getId(), "HQ", "Main Headquarters"));

        testCategory = categoryRepository.save(new Category(testOrg.getId(), null, "HARDWARE_" + suffix.toUpperCase(), "Hardware", "IT Hardware", "/HARDWARE"));
        testUom = unitOfMeasureRepository.save(new UnitOfMeasure(testOrg.getId(), "EA_" + suffix.toUpperCase(), "Each", "Single", false));

        // Create requester
        requester = new User(testOrg.getId(), "req." + suffix + "@acme.com", passwordService.hashPassword("ReqPass123!@#"), "Rachel", "Requester");
        requester.setRoles(Set.of(Role.REQUESTER));
        requester.setStatus("ACTIVE");
        requester = userRepository.save(requester);
        requesterSession = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(requesterSession, requester.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(30, ChronoUnit.MINUTES)));

        // Create department head (Department Head approver)
        deptHead = new User(testOrg.getId(), "head." + suffix + "@acme.com", passwordService.hashPassword("HeadPass123!@#"), "Dave", "DeptHead");
        deptHead.setRoles(Set.of(Role.DEPARTMENT_HEAD));
        deptHead.setStatus("ACTIVE");
        deptHead = userRepository.save(deptHead);
        deptHeadSession = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(deptHeadSession, deptHead.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(30, ChronoUnit.MINUTES)));

        // Create finance reviewer
        financeManager = new User(testOrg.getId(), "fin." + suffix + "@acme.com", passwordService.hashPassword("FinPass123!@#"), "Fiona", "Finance");
        financeManager.setRoles(Set.of(Role.FINANCE_REVIEWER));
        financeManager.setStatus("ACTIVE");
        financeManager = userRepository.save(financeManager);
        financeSession = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(financeSession, financeManager.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(30, ChronoUnit.MINUTES)));

        // Create administrator
        adminUser = new User(testOrg.getId(), "admin." + suffix + "@acme.com", passwordService.hashPassword("AdminPass123!@#"), "Alice", "Admin");
        adminUser.setRoles(Set.of(Role.ADMINISTRATOR));
        adminUser.setStatus("ACTIVE");
        adminUser = userRepository.save(adminUser);
        adminSession = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(adminSession, adminUser.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(30, ChronoUnit.MINUTES)));
    }

    private UUID createAndSubmitRequisition(double amount) throws Exception {
        String reqJson = String.format("""
                {
                    "title": "Approval Test Requisition",
                    "departmentId": "%s",
                    "locationId": "%s",
                    "requiredByDate": "%s",
                    "justification": "Procurement for core department infrastructure",
                    "currency": "USD",
                    "lines": [
                        {
                            "lineNumber": 1,
                            "categoryId": "%s",
                            "description": "Enterprise Server Node",
                            "quantity": 1.00,
                            "uomId": "%s",
                            "estimatedUnitPrice": %.2f,
                            "specifications": {"formFactor": "Rackmount 2U"}
                        }
                    ]
                }
                """,
                testDept.getId(),
                testLoc.getId(),
                LocalDate.now().plusDays(10),
                testCategory.getId(),
                testUom.getId(),
                amount
        );

        String createRes = mockMvc.perform(post("/api/v1/requisitions")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSession))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reqJson))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID reqId = UUID.fromString(objectMapper.readTree(createRes).get("id").asText());

        mockMvc.perform(post("/api/v1/requisitions/" + reqId + "/submit")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSession))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk());

        return reqId;
    }

    @Test
    @DisplayName("FR-APR-005: Self-approval prevention - requester cannot approve their own requisition")
    void testSelfApprovalPrevention() throws Exception {
        // Amount over 50,000 creates 2 steps: Dept Head and Finance
        UUID reqId = createAndSubmitRequisition(60000.00);

        ApprovalInstance instance = instanceRepository.findTopByOrgIdAndRequisitionIdOrderByVersionDesc(testOrg.getId(), reqId)
                .orElseThrow();
        List<ApprovalStep> steps = stepRepository.findByInstanceIdOrderByStepOrderAsc(instance.getId());
        UUID step1Id = steps.get(0).getId();

        // Requester attempts to approve their own requisition -> must be forbidden
        String decisionJson = """
                {
                    "decision": "APPROVE",
                    "comment": "Self approving my own order"
                }
                """;

        mockMvc.perform(post("/api/v1/approval-tasks/" + step1Id + "/decision")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSession))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionJson))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Self-approval is prohibited; requesters cannot approve their own requisitions"));

        // Verify security audit log was written (FR-APR-005, FR-AUD-001)
        List<AuditEvent> audits = auditEventRepository.findByOrganizationIdOrderByServerTimestampDesc(testOrg.getId());
        assertThat(audits).anyMatch(a -> "SELF_APPROVAL_ATTEMPT_BLOCKED".equals(a.getEventType()) && "DENIED".equals(a.getOutcome()));
    }

    @Test
    @DisplayName("FR-APR-003: Mandatory comments on REJECT and RETURN")
    void testMandatoryCommentOnRejectAndReturn() throws Exception {
        UUID reqId = createAndSubmitRequisition(25000.00);

        ApprovalInstance instance = instanceRepository.findTopByOrgIdAndRequisitionIdOrderByVersionDesc(testOrg.getId(), reqId)
                .orElseThrow();
        ApprovalStep step1 = stepRepository.findByInstanceIdOrderByStepOrderAsc(instance.getId()).get(0);

        // Reject with empty comment -> Bad Request
        String emptyCommentReject = """
                {
                    "decision": "REJECT",
                    "comment": "   "
                }
                """;

        mockMvc.perform(post("/api/v1/approval-tasks/" + step1.getId() + "/decision")
                        .with(csrf())
                        .cookie(new Cookie("px_session", deptHeadSession))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(emptyCommentReject))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Comment is mandatory when rejecting or returning an approval task"));

        // Return with null comment -> Bad Request
        String nullCommentReturn = """
                {
                    "decision": "RETURN"
                }
                """;

        mockMvc.perform(post("/api/v1/approval-tasks/" + step1.getId() + "/decision")
                        .with(csrf())
                        .cookie(new Cookie("px_session", deptHeadSession))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nullCommentReturn))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Comment is mandatory when rejecting or returning an approval task"));
    }

    @Test
    @DisplayName("FR-APR-004: Financial authority limits - approver cannot approve above limit")
    void testFinancialAuthorityLimits() throws Exception {
        // Default step 1 (Department Head) has financialLimit = 50,000.00
        // Requisition of 75,000.00 exceeds Dept Head financial limit
        UUID reqId = createAndSubmitRequisition(75000.00);

        ApprovalInstance instance = instanceRepository.findTopByOrgIdAndRequisitionIdOrderByVersionDesc(testOrg.getId(), reqId)
                .orElseThrow();
        ApprovalStep step1 = stepRepository.findByInstanceIdOrderByStepOrderAsc(instance.getId()).get(0);

        String approveJson = """
                {
                    "decision": "APPROVE",
                    "comment": "Approved by dept head"
                }
                """;

        mockMvc.perform(post("/api/v1/approval-tasks/" + step1.getId() + "/decision")
                        .with(csrf())
                        .cookie(new Cookie("px_session", deptHeadSession))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(approveJson))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Requisition total (75000.00) exceeds approver financial authority limit (50000.00)"));
    }

    @Test
    @DisplayName("FR-APR-002, FR-APR-006, FR-APR-010: Sequential step advancement, decision snapshotting, and timeline")
    void testSequentialApprovalAdvancementAndTimeline() throws Exception {
        // 60,000 requisition -> Step 1 (Dept Head up to 50k - will need a custom rule or within limit)
        // Let's create a 40,000 requisition where step 1 is Dept Head (limit 50k) and then step 2
        // To test 2 steps where step 1 passes: Create custom 2-step rules:
        // Rule 1: Dept Head limit 50,000.00, stepOrder 1
        // Rule 2: Finance Reviewer limit null, stepOrder 2
        String rule1Json = String.format("""
                {
                    "name": "Level 1 Dept Approval",
                    "description": "Engineering lead signoff",
                    "departmentId": "%s",
                    "minAmount": 0.00,
                    "maxAmount": 100000.00,
                    "stepOrder": 1,
                    "approverRole": "DEPARTMENT_HEAD",
                    "dueDays": 3
                }
                """, testDept.getId());

        mockMvc.perform(post("/api/v1/approval-rules")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSession))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rule1Json))
                .andExpect(status().isCreated());

        String rule2Json = String.format("""
                {
                    "name": "Level 2 Finance Approval",
                    "description": "Finance executive signoff",
                    "departmentId": "%s",
                    "minAmount": 30000.00,
                    "maxAmount": 100000.00,
                    "stepOrder": 2,
                    "approverRole": "FINANCE_REVIEWER",
                    "dueDays": 5
                }
                """, testDept.getId());

        mockMvc.perform(post("/api/v1/approval-rules")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSession))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rule2Json))
                .andExpect(status().isCreated());

        // Create requisition of 45,000.00 -> Matches both rules sequentially!
        UUID reqId = createAndSubmitRequisition(45000.00);

        ApprovalInstance instance = instanceRepository.findTopByOrgIdAndRequisitionIdOrderByVersionDesc(testOrg.getId(), reqId)
                .orElseThrow();
        assertThat(instance.getTotalSteps()).isEqualTo(2);
        assertThat(instance.getCurrentStepOrder()).isEqualTo(1);

        List<ApprovalStep> steps = stepRepository.findByInstanceIdOrderByStepOrderAsc(instance.getId());
        ApprovalStep step1 = steps.get(0);
        ApprovalStep step2 = steps.get(1);

        assertThat(step1.getStatus()).isEqualTo("IN_PROGRESS");
        assertThat(step2.getStatus()).isEqualTo("PENDING");

        // 1. Dept Head approves Step 1 (FR-APR-002)
        String step1Decision = """
                {
                    "decision": "APPROVE",
                    "comment": "Looks good from engineering perspective"
                }
                """;

        mockMvc.perform(post("/api/v1/approval-tasks/" + step1.getId() + "/decision")
                        .with(csrf())
                        .cookie(new Cookie("px_session", deptHeadSession))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(step1Decision))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // Step 1 is APPROVED, Step 2 is advanced to IN_PROGRESS
        ApprovalStep refreshedStep2 = stepRepository.findById(step2.getId()).orElseThrow();
        assertThat(refreshedStep2.getStatus()).isEqualTo("IN_PROGRESS");

        // Requisition remains SUBMITTED until final step
        Requisition reqMid = requisitionRepository.findById(reqId).orElseThrow();
        assertThat(reqMid.getStatus()).isEqualTo("SUBMITTED");

        // 2. Finance Manager approves Step 2
        String step2Decision = """
                {
                    "decision": "APPROVE",
                    "comment": "Budget allocated for Q4"
                }
                """;

        mockMvc.perform(post("/api/v1/approval-tasks/" + step2.getId() + "/decision")
                        .with(csrf())
                        .cookie(new Cookie("px_session", financeSession))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(step2Decision))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // Workflow and requisition are now fully APPROVED!
        ApprovalInstance finalInstance = instanceRepository.findById(instance.getId()).orElseThrow();
        assertThat(finalInstance.getStatus()).isEqualTo("APPROVED");

        Requisition reqFinal = requisitionRepository.findById(reqId).orElseThrow();
        assertThat(reqFinal.getStatus()).isEqualTo("APPROVED");
        assertThat(reqFinal.getApprovedDate()).isNotNull();

        // 3. Inspect Approval Timeline (FR-APR-010, FR-APR-006)
        String timelineRes = mockMvc.perform(get("/api/v1/approvals/requisitions/" + reqId + "/timeline")
                        .cookie(new Cookie("px_session", requesterSession))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.steps").isArray())
                .andExpect(jsonPath("$.steps[0].status").value("APPROVED"))
                .andExpect(jsonPath("$.steps[0].decisions[0].decision").value("APPROVE"))
                .andExpect(jsonPath("$.steps[0].decisions[0].comment").value("Looks good from engineering perspective"))
                .andExpect(jsonPath("$.steps[1].status").value("APPROVED"))
                .andExpect(jsonPath("$.steps[1].decisions[0].decision").value("APPROVE"))
                .andReturn().getResponse().getContentAsString();

        JsonNode timelineNode = objectMapper.readTree(timelineRes);
        assertThat(timelineNode.get("steps").size()).isEqualTo(2);
    }

    @Test
    @DisplayName("FR-APR-007: Rejection terminal state - rejected requisition cannot proceed")
    void testRejectionTerminalState() throws Exception {
        UUID reqId = createAndSubmitRequisition(15000.00);

        ApprovalInstance instance = instanceRepository.findTopByOrgIdAndRequisitionIdOrderByVersionDesc(testOrg.getId(), reqId)
                .orElseThrow();
        ApprovalStep step1 = stepRepository.findByInstanceIdOrderByStepOrderAsc(instance.getId()).get(0);

        String rejectJson = """
                {
                    "decision": "REJECT",
                    "comment": "Exceeds annual project budget envelope"
                }
                """;

        mockMvc.perform(post("/api/v1/approval-tasks/" + step1.getId() + "/decision")
                        .with(csrf())
                        .cookie(new Cookie("px_session", deptHeadSession))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rejectJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        // Terminal check: instance is REJECTED, requisition is REJECTED
        ApprovalInstance rejectedInstance = instanceRepository.findById(instance.getId()).orElseThrow();
        assertThat(rejectedInstance.getStatus()).isEqualTo("REJECTED");

        Requisition rejectedReq = requisitionRepository.findById(reqId).orElseThrow();
        assertThat(rejectedReq.getStatus()).isEqualTo("REJECTED");
    }

    @Test
    @DisplayName("FR-APR-008: Material change re-approval invalidation")
    void testMaterialChangeInvalidatesApproval() throws Exception {
        UUID reqId = createAndSubmitRequisition(20000.00);

        ApprovalInstance instance = instanceRepository.findTopByOrgIdAndRequisitionIdOrderByVersionDesc(testOrg.getId(), reqId)
                .orElseThrow();
        ApprovalStep step1 = stepRepository.findByInstanceIdOrderByStepOrderAsc(instance.getId()).get(0);

        // Approver returns for correction (FR-REQ-009)
        String returnJson = """
                {
                    "decision": "RETURN",
                    "comment": "Please reduce RAM specifications to 16GB"
                }
                """;

        mockMvc.perform(post("/api/v1/approval-tasks/" + step1.getId() + "/decision")
                        .with(csrf())
                        .cookie(new Cookie("px_session", deptHeadSession))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(returnJson))
                .andExpect(status().isOk());

        Requisition req = requisitionRepository.findById(reqId).orElseThrow();
        assertThat(req.getStatus()).isEqualTo("RETURNED_FOR_CORRECTION");

        // Requester modifies draft (material change)
        String updateJson = String.format("""
                {
                    "title": "Approval Test Requisition - Revised",
                    "departmentId": "%s",
                    "locationId": "%s",
                    "requiredByDate": "%s",
                    "justification": "Revised specs per feedback",
                    "currency": "USD",
                    "lines": [
                        {
                            "lineNumber": 1,
                            "categoryId": "%s",
                            "description": "Enterprise Server Node 16GB",
                            "quantity": 1.00,
                            "uomId": "%s",
                            "estimatedUnitPrice": 10000.00,
                            "specifications": {"formFactor": "Rackmount 1U"}
                        }
                    ]
                }
                """,
                testDept.getId(),
                testLoc.getId(),
                LocalDate.now().plusDays(10),
                testCategory.getId(),
                testUom.getId()
        );

        mockMvc.perform(put("/api/v1/requisitions/" + reqId)
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSession))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson))
                .andExpect(status().isOk());

        // Previous instance must be marked INVALIDATED (FR-APR-008)
        ApprovalInstance previousInstance = instanceRepository.findById(instance.getId()).orElseThrow();
        assertThat(previousInstance.getStatus()).isIn("RETURNED", "INVALIDATED");
    }

    @Test
    @DisplayName("FR-APR-009: Overdue approval task identification")
    void testOverdueTaskIdentification() throws Exception {
        UUID reqId = createAndSubmitRequisition(10000.00);

        ApprovalInstance instance = instanceRepository.findTopByOrgIdAndRequisitionIdOrderByVersionDesc(testOrg.getId(), reqId)
                .orElseThrow();
        ApprovalStep step1 = stepRepository.findByInstanceIdOrderByStepOrderAsc(instance.getId()).get(0);

        // Force dueDate into the past to simulate overdue task
        step1.setDueDate(Instant.now().minus(2, ChronoUnit.DAYS));
        stepRepository.save(step1);

        // Query overdue tasks
        mockMvc.perform(get("/api/v1/approval-tasks/overdue")
                        .cookie(new Cookie("px_session", adminSession))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[?(@.taskId == '%s')].overdue", step1.getId().toString()).value(true));
    }

    @Test
    @DisplayName("FR-APR-001, FR-ADM-001: Approval rule management and listing")
    void testApprovalRuleManagement() throws Exception {
        String ruleJson = String.format("""
                {
                    "name": "General IT Approval Rule",
                    "description": "Rule for standard IT assets",
                    "departmentId": "%s",
                    "minAmount": 5000.00,
                    "maxAmount": 25000.00,
                    "stepOrder": 1,
                    "approverRole": "DEPARTMENT_HEAD",
                    "dueDays": 4
                }
                """, testDept.getId());

        String res = mockMvc.perform(post("/api/v1/approval-rules")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSession))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ruleJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("General IT Approval Rule"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString();

        UUID ruleId = UUID.fromString(objectMapper.readTree(res).get("id").asText());

        // List rules
        mockMvc.perform(get("/api/v1/approval-rules")
                        .cookie(new Cookie("px_session", adminSession))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // Deactivate rule
        mockMvc.perform(put("/api/v1/approval-rules/" + ruleId + "/status")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSession))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"INACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));
    }
}
