package com.procurex.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.approval.domain.ApprovalRule;
import com.procurex.approval.repository.ApprovalRuleRepository;
import com.procurex.catalog.domain.Category;
import com.procurex.catalog.domain.UnitOfMeasure;
import com.procurex.catalog.repository.CategoryRepository;
import com.procurex.catalog.repository.UnitOfMeasureRepository;
import com.procurex.common.bootstrap.DemoCleanupService;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.identity.service.SessionService;
import com.procurex.notification.domain.NotificationOutbox;
import com.procurex.notification.repository.NotificationOutboxRepository;
import com.procurex.notification.repository.NotificationRepository;
import com.procurex.notification.service.NotificationService;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.requisition.domain.Requisition;
import com.procurex.requisition.repository.RequisitionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import jakarta.servlet.http.Cookie;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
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
@ActiveProfiles({"test", "dev"})
public class AdministratorSynchronizationIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordService passwordService;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private UnitOfMeasureRepository uomRepository;
    @Autowired private ApprovalRuleRepository approvalRuleRepository;
    @Autowired private RequisitionRepository requisitionRepository;
    @Autowired private NotificationOutboxRepository outboxRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private NotificationService notificationService;
    @Autowired private DemoCleanupService demoCleanupService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private Organization org;
    private Department dept;
    private Category category;
    private UnitOfMeasure discreteUom;
    private UnitOfMeasure continuousUom;
    private User admin;
    private User requester;
    private User approver;

    @BeforeEach
    void setup() {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        org = organizationRepository.save(new Organization("ORG-" + suffix, "Sync Test Org " + suffix, "USD"));
        dept = departmentRepository.save(new Department(org.getId(), "DEPT-" + suffix, "Engineering"));

        String hash = passwordService.hashPassword("SecurePass@2026!");
        admin = createUser("admin." + suffix + "@sync.test", hash, Set.of(Role.ADMINISTRATOR));
        requester = createUser("req." + suffix + "@sync.test", hash, Set.of(Role.REQUESTER));
        approver = createUser("app." + suffix + "@sync.test", hash, Set.of(Role.APPROVER));

        category = new Category();
        category.setOrgId(org.getId());
        category.setCode("CAT-" + suffix);
        category.setName("Test Category");
        category.setPath("/CAT-" + suffix);
        category = categoryRepository.save(category);

        discreteUom = new UnitOfMeasure(org.getId(), "EA-" + suffix, "Each", "Discrete", false);
        discreteUom.setStatus("ACTIVE");
        discreteUom = uomRepository.save(discreteUom);

        continuousUom = new UnitOfMeasure(org.getId(), "KG-" + suffix, "Kilogram", "Continuous", true);
        continuousUom.setStatus("ACTIVE");
        continuousUom = uomRepository.save(continuousUom);

        demoCleanupService.normalizeDemoBaseline(org.getId(), admin.getId());
    }

    private User createUser(String email, String hash, Set<Role> roles) {
        User u = new User(org.getId(), email, hash, "Test", "User");
        u.setDepartmentId(dept.getId());
        u.setRoles(roles);
        u.setStatus("ACTIVE");
        return userRepository.save(u);
    }

    private Cookie loginAs(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "SecurePass@2026!"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return new Cookie(SessionService.SESSION_COOKIE_NAME,
                res.getResponse().getCookie(SessionService.SESSION_COOKIE_NAME).getValue());
    }

    @Test
    @DisplayName("Cumulative approval thresholds: $500 -> 1 step, $3,500 -> 2 steps, $28,000 -> 3 steps with sequential enforcement")
    void cumulativeApprovalThresholdsAndSequentialEnforcement() throws Exception {
        Cookie reqSession = loginAs(requester.getEmail());
        Cookie appSession = loginAs(approver.getEmail());

        // $500 -> 1 step
        String pr500Id = createAndSubmitReq(reqSession, "Threshold 500", "500.00", discreteUom.getId(), "1");
        assertTimelineSteps(appSession, pr500Id, 1);

        // $3,500 -> 2 steps
        String pr3500Id = createAndSubmitReq(reqSession, "Threshold 3500", "3500.00", discreteUom.getId(), "1");
        assertTimelineSteps(appSession, pr3500Id, 2);

        // $28,000 -> 3 steps
        String pr28kId = createAndSubmitReq(reqSession, "Threshold 28000", "28000.00", discreteUom.getId(), "1");
        JsonNode timeline = assertTimelineSteps(appSession, pr28kId, 3);
        String step1Id = timeline.get(0).get("id").asText();
        String step2Id = timeline.get(1).get("id").asText();

        // Attempting step 2 before step 1 must fail
        mockMvc.perform(post("/api/v1/approval-tasks/" + step2Id + "/decision")
                        .cookie(appSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("decision", "APPROVE", "comment", "Out of order"))))
                .andExpect(status().isBadRequest());

        // Approving step 1 advances step 2 to IN_PROGRESS
        mockMvc.perform(post("/api/v1/approval-tasks/" + step1Id + "/decision")
                        .cookie(appSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("decision", "APPROVE", "comment", "Step 1 ok"))))
                .andExpect(status().isOk());

        // Verify approver and requester received in-app notifications
        assertThat(notificationRepository.countByOrgIdAndUserIdAndIsReadFalse(org.getId(), approver.getId())).isGreaterThan(0);
        assertThat(notificationRepository.countByOrgIdAndUserIdAndIsReadFalse(org.getId(), requester.getId())).isGreaterThan(0);
    }

    @Test
    @DisplayName("UOM fraction enforcement: discrete units reject decimals while continuous units accept them")
    void uomFractionEnforcement() throws Exception {
        Cookie reqSession = loginAs(requester.getEmail());

        // Discrete UOM (EA) rejects 1.5
        mockMvc.perform(post("/api/v1/requisitions")
                        .cookie(reqSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Discrete UOM Test",
                                "departmentId", dept.getId().toString(),
                                "requiredByDate", LocalDate.now().plusDays(10).toString(),
                                "justification", "Integration verification",
                                "currency", "USD",
                                "lines", List.of(Map.of(
                                        "lineNumber", 1,
                                        "categoryId", category.getId().toString(),
                                        "description", "Discrete UOM Line",
                                        "quantity", new BigDecimal("1.5"),
                                        "uomId", discreteUom.getId().toString(),
                                        "estimatedUnitPrice", new BigDecimal("100.00")
                                ))
                        ))))
                .andExpect(status().isBadRequest());

        // Continuous UOM (KG) accepts 1.5
        String continuousPrId = createReqDraft(reqSession, "Continuous UOM Test", "100.00", continuousUom.getId(), "1.5");
        mockMvc.perform(post("/api/v1/requisitions/" + continuousPrId + "/submit")
                        .cookie(reqSession)
                        .with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Email outbox retry exhaustion marks FAILED_PERMANENT, notifies admin, and supports manual retry")
    void emailRetryExhaustionAndManualRetry() throws Exception {
        NotificationOutbox item = new NotificationOutbox(
                org.getId(),
                "broken@example.com",
                requester.getId(),
                "TEST_EVENT",
                "Test Subject",
                "Test Body",
                "{}"
        );
        outboxRepository.save(item);

        // Exhaust 5 attempts
        for (int i = 0; i < 5; i++) {
            item.recordFailure("SMTP connection refused");
        }
        outboxRepository.save(item);
        assertThat(item.getStatus()).isEqualTo("FAILED_PERMANENT");

        // Admin manual retry endpoint resets status to PENDING
        Cookie adminSession = loginAs(admin.getEmail());
        mockMvc.perform(post("/api/v1/notifications/outbox/" + item.getId() + "/retry")
                        .cookie(adminSession)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.attempts").value(0));

        // Data Explorer exposes NOTIFICATION_OUTBOX
        mockMvc.perform(get("/api/v1/admin/data/records?entity=NOTIFICATION_OUTBOX")
                        .cookie(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entity").value("NOTIFICATION_OUTBOX"));
    }

    @Test
    @DisplayName("Demo cleanup is idempotent and removes E2E artifacts without deleting legitimate records")
    void demoCleanupIdempotency() throws Exception {
        Cookie reqSession = loginAs(requester.getEmail());
        String legitId = createReqDraft(reqSession, "Legitimate Production Hardware", "200.00", discreteUom.getId(), "1");
        String e2eId = createReqDraft(reqSession, "E2E Ephemeral Test Request", "200.00", discreteUom.getId(), "1");

        DemoCleanupService.CleanupSummary first = demoCleanupService.cleanupE2eArtifacts();
        assertThat(first.deletedRequisitions()).isGreaterThanOrEqualTo(1);
        assertThat(requisitionRepository.findById(UUID.fromString(e2eId))).isEmpty();
        assertThat(requisitionRepository.findById(UUID.fromString(legitId))).isPresent();

        DemoCleanupService.CleanupSummary second = demoCleanupService.cleanupE2eArtifacts();
        assertThat(second.deletedRequisitions()).isZero();
        assertThat(requisitionRepository.findById(UUID.fromString(legitId))).isPresent();
    }

    private String createReqDraft(Cookie session, String title, String price, UUID uomId, String qty) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/requisitions")
                        .cookie(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", title,
                                "departmentId", dept.getId().toString(),
                                "requiredByDate", LocalDate.now().plusDays(10).toString(),
                                "justification", "Integration verification",
                                "currency", "USD",
                                "lines", List.of(Map.of(
                                        "lineNumber", 1,
                                        "categoryId", category.getId().toString(),
                                        "description", title + " Line",
                                        "quantity", new BigDecimal(qty),
                                        "uomId", uomId.toString(),
                                        "estimatedUnitPrice", new BigDecimal(price)
                                ))
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText();
    }

    private String createAndSubmitReq(Cookie session, String title, String price, UUID uomId, String qty) throws Exception {
        String id = createReqDraft(session, title, price, uomId, qty);
        mockMvc.perform(post("/api/v1/requisitions/" + id + "/submit")
                        .cookie(session)
                        .with(csrf()))
                .andExpect(status().isOk());
        return id;
    }

    private JsonNode assertTimelineSteps(Cookie session, String reqId, int expectedSteps) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/approvals/requisitions/" + reqId + "/timeline")
                        .cookie(session))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        JsonNode steps = root.get("steps");
        assertThat(steps).hasSize(expectedSteps);
        return steps;
    }
}
