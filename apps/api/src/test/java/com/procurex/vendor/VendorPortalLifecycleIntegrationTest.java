package com.procurex.vendor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.common.bootstrap.DemoDataSeeder;
import com.procurex.common.bootstrap.DemoLifecycleSeeder;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.order.repository.PurchaseOrderRepository;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.NumberingSequence;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.NumberingSequenceRepository;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.performance.repository.VendorPerformanceReviewRepository;
import com.procurex.sourcing.repository.RfqRepository;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.domain.VendorUser;
import com.procurex.vendor.repository.VendorRepository;
import com.procurex.vendor.repository.VendorUserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "demo"})
class VendorPortalLifecycleIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private DemoDataSeeder demoDataSeeder;
    @Autowired private DemoLifecycleSeeder demoLifecycleSeeder;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private NumberingSequenceRepository sequenceRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserSessionRepository sessionRepository;
    @Autowired private PasswordService passwordService;
    @Autowired private VendorRepository vendorRepository;
    @Autowired private VendorUserRepository vendorUserRepository;
    @Autowired private RfqRepository rfqRepository;
    @Autowired private PurchaseOrderRepository poRepository;
    @Autowired private VendorPerformanceReviewRepository reviewRepository;

    private Organization org;
    private User adminUser;
    private User approverUser;
    private User vendorUser;
    private Vendor vendor;
    private String adminSession;
    private String approverSession;
    private String vendorSession;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        org = organizationRepository.save(new Organization("SYNC_ORG_" + suffix, "Sync Org " + suffix, "USD"));
        Department dept = departmentRepository.save(new Department(org.getId(), "IT_" + suffix, "IT"));

        for (String seqType : new String[]{"REQUISITION", "RFQ", "QUOTATION", "PURCHASE_ORDER", "RECEIPT", "VENDOR"}) {
            if (sequenceRepository.findByOrganizationIdAndSequenceType(org.getId(), seqType).isEmpty()) {
                NumberingSequence seq = new NumberingSequence(org.getId(), seqType, seqType.substring(0, 3));
                seq.setPaddingZeros(5);
                seq.setCurrentNumber(1);
                seq.setFiscalYear(java.time.Year.now().getValue());
                sequenceRepository.save(seq);
            }
        }

        String hash = passwordService.hashPassword("Demo@ProcureX2026!");
        adminUser = saveUser("admin.sync." + suffix + "@procurex.io", hash, dept.getId(), Set.of(Role.ADMINISTRATOR));
        approverUser = saveUser("approver.sync." + suffix + "@procurex.io", hash, dept.getId(), Set.of(Role.APPROVER));
        vendorUser = saveUser("vendor.sync." + suffix + "@apexsupplies.com", hash, null, Set.of(Role.VENDOR_USER));

        vendor = new Vendor(org.getId(), "VND-" + suffix, "Sync Vendor " + suffix, "Sync Vendor Inc " + suffix,
                "EIN-" + suffix, "Victor", vendorUser.getEmail());
        vendor.setStatus("APPROVED");
        vendor = vendorRepository.save(vendor);
        vendorUserRepository.save(new VendorUser(vendorUser.getId(), vendor.getId()));

        adminSession = createSession(adminUser);
        approverSession = createSession(approverUser);
        vendorSession = createSession(vendorUser);
    }

    private User saveUser(String email, String hash, UUID deptId, Set<Role> roles) {
        User u = new User(org.getId(), email, hash, "Test", "User");
        u.setDepartmentId(deptId);
        u.setRoles(new HashSet<>(roles));
        u.setStatus("ACTIVE");
        return userRepository.save(u);
    }

    private String createSession(User user) {
        String token = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(token, user.getId(), org.getId(),
                "127.0.0.1", "IntegrationTest", Instant.now().plus(2, ChronoUnit.HOURS)));
        return token;
    }

    @Test
    @DisplayName("DemoLifecycleSeeder is idempotent even when canonical users already exist")
    void testDemoLifecycleSeederIdempotency() throws Exception {
        demoDataSeeder.run(new DefaultApplicationArguments());

        User canonicalAdmin = userRepository.findByNormalizedEmail("admin@procurex.io").orElseThrow();
        UUID demoOrgId = canonicalAdmin.getOrganizationId();
        Vendor apex = vendorRepository.findByOrganizationIdAndVendorCode(demoOrgId, "VND-000101").orElseThrow();

        long rfqCountBefore = rfqRepository.findByOrgId(demoOrgId, PageRequest.of(0, 100)).getTotalElements();
        long poCountBefore = poRepository.findByOrgIdOrderByCreatedAtDesc(demoOrgId).size();
        long reviewCountBefore = reviewRepository.findByOrgIdAndVendorIdOrderByCreatedAtDesc(demoOrgId, apex.getId()).size();

        assertThat(rfqCountBefore).isGreaterThanOrEqualTo(3);
        assertThat(poCountBefore).isGreaterThanOrEqualTo(5);
        assertThat(reviewCountBefore).isGreaterThanOrEqualTo(2);

        // Second run must not create duplicates
        demoLifecycleSeeder.seedLifecycleIfMissing(demoOrgId);
        assertThat(rfqRepository.findByOrgId(demoOrgId, PageRequest.of(0, 100)).getTotalElements()).isEqualTo(rfqCountBefore);
        assertThat(poRepository.findByOrgIdOrderByCreatedAtDesc(demoOrgId).size()).isEqualTo(poCountBefore);
        assertThat(reviewRepository.findByOrgIdAndVendorIdOrderByCreatedAtDesc(demoOrgId, apex.getId()).size()).isEqualTo(reviewCountBefore);
    }

    @Test
    @DisplayName("Cross-role PostgreSQL sync: RFQ invite -> Vendor quote -> Award & Issue PO -> Vendor ack -> Scorecard -> Reporting")
    void testCrossRoleVendorSynchronization() throws Exception {
        // 1. Admin creates & publishes RFQ inviting vendor
        String rfqPayload = """
            {
              "title": "Cross-Role Sync Hardware RFQ",
              "description": "Verification of DB sync across roles",
              "responseDeadline": "%s",
              "currency": "USD",
              "lines": [{"description": "Server Rack Unit", "quantity": 2, "unitOfMeasure": "EA", "targetUnitPrice": 1200.00}],
              "initialVendorIds": ["%s"]
            }
            """.formatted(Instant.now().plus(7, ChronoUnit.DAYS), vendor.getId());

        MvcResult rfqCreateRes = mockMvc.perform(post("/api/v1/rfqs")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSession))
                .contentType(MediaType.APPLICATION_JSON)
                .content(rfqPayload))
            .andExpect(status().isCreated())
            .andReturn();

        JsonNode rfqJson = objectMapper.readTree(rfqCreateRes.getResponse().getContentAsString());
        String rfqId = rfqJson.get("id").asText();
        String rfqLineId = rfqJson.get("lines").get(0).get("id").asText();

        mockMvc.perform(post("/api/v1/rfqs/" + rfqId + "/publish")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSession)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("OPEN"));

        // Vendor sees invited RFQ
        mockMvc.perform(get("/api/v1/rfqs/vendor/me")
                .cookie(new Cookie("px_session", vendorSession)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(rfqId));

        // 2. Vendor creates & submits quotation -> Admin sees it after close/unseal
        String quotePayload = """
            {
              "rfqId": "%s",
              "currency": "USD",
              "validUntil": "%s",
              "leadTimeDays": 5,
              "paymentTerms": "Net 30",
              "lines": [{"rfqLineId": "%s", "unitPrice": 1150.00, "quantity": 2, "leadTimeDays": 5}]
            }
            """.formatted(rfqId, LocalDate.now().plusDays(20), rfqLineId);

        MvcResult quoteRes = mockMvc.perform(post("/api/v1/quotations")
                .with(csrf())
                .cookie(new Cookie("px_session", vendorSession))
                .contentType(MediaType.APPLICATION_JSON)
                .content(quotePayload))
            .andExpect(status().isCreated())
            .andReturn();
        String quoteId = objectMapper.readTree(quoteRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/quotations/" + quoteId + "/submit")
                .with(csrf())
                .cookie(new Cookie("px_session", vendorSession)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("SUBMITTED"));

        mockMvc.perform(put("/api/v1/rfqs/" + rfqId + "/status")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSession))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"CLOSED\",\"reason\":\"Evaluation started\"}"))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/rfqs/" + rfqId + "/unseal-bids")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSession)))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/quotations/rfq/" + rfqId)
                .cookie(new Cookie("px_session", adminSession)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(quoteId));

        // 3. Admin scores, awards, and issues PO -> Vendor sees ISSUED PO
        mockMvc.perform(post("/api/v1/rfqs/" + rfqId + "/evaluations")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSession))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"quotationId\":\"" + quoteId + "\",\"technicalScore\":92,\"commercialScore\":95,\"deliveryScore\":90,\"qualityScore\":94}"))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/rfqs/" + rfqId + "/award")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSession))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"awardType\":\"FULL_AWARD\",\"quotationId\":\"" + quoteId + "\",\"decisionRationale\":\"Best value\"}"))
            .andExpect(status().isOk());

        MvcResult poRes = mockMvc.perform(post("/api/v1/purchase-orders/from-award")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSession))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"rfqId\":\"" + rfqId + "\",\"shippingAddress\":\"HQ Dock\",\"billingAddress\":\"AP Dept\",\"deliveryTerms\":\"FOB\",\"promisedDeliveryDate\":\"" + LocalDate.now().plusDays(10) + "\"}"))
            .andExpect(status().isCreated())
            .andReturn();
        String poId = objectMapper.readTree(poRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/purchase-orders/" + poId + "/submit-for-approval")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSession))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"assignedApproverId\":\"" + approverUser.getId() + "\"}"))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/purchase-orders/" + poId + "/approve")
                .with(csrf())
                .cookie(new Cookie("px_session", approverSession)))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/purchase-orders/" + poId + "/issue")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSession)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ISSUED"));

        mockMvc.perform(get("/api/v1/purchase-orders")
                .cookie(new Cookie("px_session", vendorSession)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(poId))
            .andExpect(jsonPath("$[0].status").value("ISSUED"));

        // 4. Vendor acknowledges PO -> Internal roles see ACKNOWLEDGED
        mockMvc.perform(post("/api/v1/purchase-orders/" + poId + "/acknowledge")
                .with(csrf())
                .cookie(new Cookie("px_session", vendorSession))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"acknowledgementRef\":\"ACK-SYNC-01\",\"promisedDeliveryDate\":\"" + LocalDate.now().plusDays(9) + "\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ACKNOWLEDGED"));

        mockMvc.perform(get("/api/v1/purchase-orders/" + poId)
                .cookie(new Cookie("px_session", adminSession)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ACKNOWLEDGED"))
            .andExpect(jsonPath("$.vendorAcknowledgementRef").value("ACK-SYNC-01"));

        // 5. Admin publishes scorecard -> Vendor sees it
        MvcResult revRes = mockMvc.perform(post("/api/v1/vendors/" + vendor.getId() + "/reviews")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSession))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"vendorId\":\"" + vendor.getId() + "\",\"reviewPeriod\":\"2026-Q2\",\"timelinessScore\":92,\"qualityScore\":94,\"commercialScore\":90,\"supportScore\":91,\"complianceScore\":95,\"vendorFeedback\":\"Great job\"}"))
            .andExpect(status().isCreated())
            .andReturn();
        String revId = objectMapper.readTree(revRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/vendors/" + vendor.getId() + "/reviews/" + revId + "/publish")
                .with(csrf())
                .cookie(new Cookie("px_session", adminSession)))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/vendors/me/scorecards")
                .cookie(new Cookie("px_session", vendorSession)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].reviewPeriod").value("2026-Q2"));

        // 6. Reporting dashboard reflects PostgreSQL state
        mockMvc.perform(get("/api/v1/reports/dashboard-metrics")
                .cookie(new Cookie("px_session", adminSession)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.summaryCounters.orderCount").value(1));
    }
}
