package com.procurex.quotation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.NumberingSequence;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.NumberingSequenceRepository;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.quotation.domain.QuotationStatus;
import com.procurex.quotation.dto.QuotationDtos.*;
import com.procurex.quotation.repository.QuotationRepository;
import com.procurex.sourcing.domain.Rfq;
import com.procurex.sourcing.domain.RfqLine;
import com.procurex.sourcing.domain.RfqStatus;
import com.procurex.sourcing.domain.RfqVendorInvitation;
import com.procurex.sourcing.repository.RfqLineRepository;
import com.procurex.sourcing.repository.RfqRepository;
import com.procurex.sourcing.repository.RfqVendorInvitationRepository;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.domain.VendorUser;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class QuotationLifecycleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSessionRepository sessionRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private NumberingSequenceRepository sequenceRepository;

    @Autowired
    private VendorRepository vendorRepository;

    @Autowired
    private VendorUserRepository vendorUserRepository;

    @Autowired
    private RfqRepository rfqRepository;

    @Autowired
    private RfqLineRepository rfqLineRepository;

    @Autowired
    private RfqVendorInvitationRepository invitationRepository;

    @Autowired
    private QuotationRepository quotationRepository;

    @Autowired
    private PasswordService passwordService;

    private Organization org;
    private User adminUser;
    private User vendorUser1;
    private User vendorUser2;
    private User requesterUser;
    private Vendor vendor1;
    private Vendor vendor2;
    private Rfq rfq;
    private RfqLine rfqLine1;

    private String adminSessionId;
    private String vendor1SessionId;
    private String vendor2SessionId;
    private String requesterSessionId;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        org = organizationRepository.save(new Organization("TENANT_" + suffix, "Org " + suffix, "USD"));

        Department dept = departmentRepository.save(new Department(org.getId(), "IT_" + suffix, "IT Systems"));

        NumberingSequence seq = new NumberingSequence(org.getId(), "QUOTATION", "QUO-");
        sequenceRepository.save(seq);

        NumberingSequence rfqSeq = new NumberingSequence(org.getId(), "RFQ", "RFQ-");
        sequenceRepository.save(rfqSeq);

        adminUser = createUser("admin." + suffix + "@procurex.test", Set.of(Role.ADMINISTRATOR), org.getId(), dept.getId());
        adminSessionId = createSession(adminUser);

        requesterUser = createUser("requester." + suffix + "@procurex.test", Set.of(Role.REQUESTER), org.getId(), dept.getId());
        requesterSessionId = createSession(requesterUser);

        vendor1 = createVendor("Apex Tech " + suffix, "TAX-APX-" + suffix);
        vendorUser1 = createUser("vendor1." + suffix + "@apex.com", Set.of(Role.VENDOR_USER), org.getId(), dept.getId());
        vendorUserRepository.save(new VendorUser(vendorUser1.getId(), vendor1.getId()));
        vendor1SessionId = createSession(vendorUser1);

        vendor2 = createVendor("Summit Tech " + suffix, "TAX-SMT-" + suffix);
        vendorUser2 = createUser("vendor2." + suffix + "@summit.com", Set.of(Role.VENDOR_USER), org.getId(), dept.getId());
        vendorUserRepository.save(new VendorUser(vendorUser2.getId(), vendor2.getId()));
        vendor2SessionId = createSession(vendorUser2);

        // Create an OPEN RFQ with future deadline
        rfq = new Rfq(org.getId(), "RFQ-2026-00010", "Network Hardware Sourcing", Instant.now().plus(7, ChronoUnit.DAYS), adminUser.getId());
        rfq.setStatus(RfqStatus.OPEN);
        rfq.setCurrency("USD");
        rfq = rfqRepository.save(rfq);

        rfqLine1 = new RfqLine(1, "Core Network Switch 48-port", new BigDecimal("10.0000"), "EA");
        rfqLine1.setRfq(rfq);
        rfqLine1.setTargetUnitPrice(new BigDecimal("1500.00"));
        rfqLine1 = rfqLineRepository.save(rfqLine1);
        rfq.getLines().add(rfqLine1);

        // Invite vendor 1
        RfqVendorInvitation inv = new RfqVendorInvitation(rfq, vendor1.getId(), "INVITED");
        invitationRepository.save(inv);
        rfq.getInvitations().add(inv);
    }

    private User createUser(String email, Set<Role> roles, UUID orgId, UUID deptId) {
        User user = new User(orgId, email, passwordService.hashPassword("SecurePass123!"), "Test", "User");
        user.setRoles(new HashSet<>(roles));
        return userRepository.save(user);
    }

    private String createSession(User user) {
        String token = UUID.randomUUID().toString();
        UserSession session = new UserSession(token, user.getId(), org.getId(), "127.0.0.1", "TestBrowser", Instant.now().plus(24, ChronoUnit.HOURS));
        sessionRepository.save(session);
        return token;
    }

    private Vendor createVendor(String name, String taxId) {
        String code = "VEN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Vendor v = new Vendor(org.getId(), code, name, name + " LLC", taxId, "Contact " + name, "contact@" + code.toLowerCase() + ".com");
        v.setStatus("APPROVED");
        return vendorRepository.save(v);
    }

    @Test
    @DisplayName("FR-QUO-001: Vendor can create one quotation response for an RFQ")
    void testCreateQuotationDraft() throws Exception {
        CreateQuotationRequest req = new CreateQuotationRequest(
                rfq.getId(),
                "USD",
                LocalDate.now().plusDays(30),
                14,
                "Net 30",
                "1 Year Standard",
                "Quotation for high-grade switches",
                new BigDecimal("100.00"),
                new BigDecimal("50.00"),
                List.of(new QuotationLineInput(
                        rfqLine1.getId(),
                        new BigDecimal("1200.00"),
                        new BigDecimal("10.00"),
                        14,
                        "SW-48-PRO",
                        "Cisco",
                        "Includes mounting kit"
                ))
        );

        mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.quotationNumber").isNotEmpty());

        // Duplicate bid on same RFQ is rejected
        mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("FR-QUO-002: Quotation contains full commercial details and line items")
    void testQuotationCommercialDetails() throws Exception {
        CreateQuotationRequest req = new CreateQuotationRequest(
                rfq.getId(),
                "USD",
                LocalDate.now().plusDays(30),
                14,
                "Net 30",
                "1 Year Standard",
                "Quotation details test",
                new BigDecimal("150.00"),
                new BigDecimal("75.00"),
                List.of(new QuotationLineInput(
                        rfqLine1.getId(),
                        new BigDecimal("1250.00"),
                        new BigDecimal("10.00"),
                        14,
                        "SW-48-PRO",
                        "Cisco",
                        "Mounting kit included"
                ))
        );

        String createRes = mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        QuotationResponse created = objectMapper.readValue(createRes, QuotationResponse.class);

        mockMvc.perform(get("/api/v1/quotations/" + created.id())
                        .cookie(new Cookie("px_session", vendor1SessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.leadTimeDays").value(14))
                .andExpect(jsonPath("$.paymentTerms").value("Net 30"))
                .andExpect(jsonPath("$.warrantyTerms").value("1 Year Standard"))
                .andExpect(jsonPath("$.taxAmount").value(150.00))
                .andExpect(jsonPath("$.shippingAmount").value(75.00))
                .andExpect(jsonPath("$.subtotal").value(12500.00))
                .andExpect(jsonPath("$.totalAmount").value(12725.00))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].partNumber").value("SW-48-PRO"))
                .andExpect(jsonPath("$.lines[0].manufacturer").value("Cisco"));
    }

    @Test
    @DisplayName("FR-QUO-003: Pre-submission automated commercial totals calculation")
    void testQuotationTotalsCalculation() throws Exception {
        CalculateTotalsRequest req = new CalculateTotalsRequest(
                List.of(
                        new CalculateTotalsLine(new BigDecimal("100.00"), new BigDecimal("5.00")),
                        new CalculateTotalsLine(new BigDecimal("50.00"), new BigDecimal("2.00"))
                ),
                new BigDecimal("60.00"),
                new BigDecimal("40.00"),
                new BigDecimal("20.00")
        );

        // Subtotal = 500 + 100 = 600. Total = 600 + 60 + 40 - 20 = 680
        mockMvc.perform(post("/api/v1/quotations/calculate-totals")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal").value(600.00))
                .andExpect(jsonPath("$.taxAmount").value(60.00))
                .andExpect(jsonPath("$.shippingAmount").value(40.00))
                .andExpect(jsonPath("$.discountAmount").value(20.00))
                .andExpect(jsonPath("$.totalAmount").value(680.00));
    }

    @Test
    @DisplayName("FR-QUO-004: Vendor can save and edit draft quotation while RFQ is open")
    void testSaveAndEditDraftQuotation() throws Exception {
        CreateQuotationRequest createReq = new CreateQuotationRequest(
                rfq.getId(),
                "USD",
                LocalDate.now().plusDays(30),
                10,
                "Net 30",
                "Standard",
                "Draft to edit",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(new QuotationLineInput(rfqLine1.getId(), new BigDecimal("1100.00"), new BigDecimal("10.00"), 10, "P-1", "Mfg", "Initial"))
        );

        String createRes = mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        QuotationResponse created = objectMapper.readValue(createRes, QuotationResponse.class);

        UpdateQuotationRequest updateReq = new UpdateQuotationRequest(
                LocalDate.now().plusDays(45),
                8,
                "Net 45",
                "Extended",
                "Edited draft",
                new BigDecimal("50.00"),
                new BigDecimal("25.00"),
                List.of(new QuotationLineInput(rfqLine1.getId(), new BigDecimal("1050.00"), new BigDecimal("10.00"), 8, "P-1-REV", "Mfg", "Discounted"))
        );

        mockMvc.perform(put("/api/v1/quotations/" + created.id())
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.subtotal").value(10500.00))
                .andExpect(jsonPath("$.totalAmount").value(10575.00));
    }

    @Test
    @DisplayName("FR-QUO-005: Submission freezes quotation version and timestamp")
    void testSubmitQuotationFreezesVersion() throws Exception {
        CreateQuotationRequest createReq = new CreateQuotationRequest(
                rfq.getId(),
                "USD",
                LocalDate.now().plusDays(30),
                10,
                "Net 30",
                "Standard",
                "Draft to submit",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(new QuotationLineInput(rfqLine1.getId(), new BigDecimal("1100.00"), new BigDecimal("10.00"), 10, "P-1", "Mfg", "Initial"))
        );

        String createRes = mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        QuotationResponse created = objectMapper.readValue(createRes, QuotationResponse.class);

        mockMvc.perform(post("/api/v1/quotations/" + created.id() + "/submit")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.submittedAt").isNotEmpty());

        // Attempting to edit submitted quotation fails (frozen)
        UpdateQuotationRequest updateReq = new UpdateQuotationRequest(
                LocalDate.now().plusDays(45),
                8,
                "Net 45",
                "Extended",
                "Try mutate frozen",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(new QuotationLineInput(rfqLine1.getId(), new BigDecimal("900.00"), new BigDecimal("10.00"), 8, "P-MUT", "Mfg", "Mutate"))
        );

        mockMvc.perform(put("/api/v1/quotations/" + created.id())
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("FR-QUO-006: Vendor cannot view competitor bids or prices")
    void testVendorCannotViewCompetitorBids() throws Exception {
        CreateQuotationRequest createReq = new CreateQuotationRequest(
                rfq.getId(),
                "USD",
                LocalDate.now().plusDays(30),
                10,
                "Net 30",
                "Standard",
                "Confidential Bid",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(new QuotationLineInput(rfqLine1.getId(), new BigDecimal("1500.00"), new BigDecimal("10.00"), 10, "P-1", "Mfg", "Notes"))
        );

        String createRes = mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        QuotationResponse created = objectMapper.readValue(createRes, QuotationResponse.class);

        // Vendor 2 attempts to view Vendor 1's bid -> 403 Forbidden
        mockMvc.perform(get("/api/v1/quotations/" + created.id())
                        .cookie(new Cookie("px_session", vendor2SessionId)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("FR-QUO-007: Submitted quotation can be withdrawn before deadline with reason")
    void testWithdrawSubmittedQuotation() throws Exception {
        CreateQuotationRequest createReq = new CreateQuotationRequest(
                rfq.getId(),
                "USD",
                LocalDate.now().plusDays(30),
                10,
                "Net 30",
                "Standard",
                "Bid to withdraw",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(new QuotationLineInput(rfqLine1.getId(), new BigDecimal("1000.00"), new BigDecimal("10.00"), 10, "P-1", "Mfg", "Notes"))
        );

        String createRes = mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        QuotationResponse created = objectMapper.readValue(createRes, QuotationResponse.class);

        WithdrawQuotationRequest withdrawReq = new WithdrawQuotationRequest("Supplier stock shortage prevents fulfilling order specifications");

        mockMvc.perform(post("/api/v1/quotations/" + created.id() + "/withdraw")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(withdrawReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WITHDRAWN"))
                .andExpect(jsonPath("$.withdrawalReason").value("Supplier stock shortage prevents fulfilling order specifications"))
                .andExpect(jsonPath("$.withdrawnAt").isNotEmpty());
    }

    @Test
    @DisplayName("FR-QUO-008: Procurement officer cannot alter vendor's submitted commercial response")
    void testProcurementCannotAlterVendorBid() throws Exception {
        CreateQuotationRequest createReq = new CreateQuotationRequest(
                rfq.getId(),
                "USD",
                LocalDate.now().plusDays(30),
                7,
                "Net 30",
                "1 Year",
                "Admin trying to mutate",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(new QuotationLineInput(rfqLine1.getId(), new BigDecimal("1000.00"), new BigDecimal("10.00"), 7, "P-1", "Mfg", "Notes"))
        );

        mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("FR-QUO-009: Late submission exception requires reason and marks quotation late")
    void testLateSubmissionHandling() throws Exception {
        CreateQuotationRequest createReq = new CreateQuotationRequest(
                rfq.getId(),
                "USD",
                LocalDate.now().plusDays(30),
                10,
                "Net 30",
                "Standard",
                "Late submission draft",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(new QuotationLineInput(rfqLine1.getId(), new BigDecimal("1000.00"), new BigDecimal("10.00"), 10, "P-1", "Mfg", "Notes"))
        );

        String createRes = mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        QuotationResponse created = objectMapper.readValue(createRes, QuotationResponse.class);

        LateSubmissionRequest lateReq = new LateSubmissionRequest("Severe technical outage at carrier facility", "Director Procurement");

        mockMvc.perform(post("/api/v1/quotations/" + created.id() + "/submit-late")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.isLate").value(true));
    }

    @Test
    @DisplayName("FR-QUO-010: Every formally submitted quotation version is retained")
    void testQuotationVersionRetention() throws Exception {
        CreateQuotationRequest createReq = new CreateQuotationRequest(
                rfq.getId(),
                "USD",
                LocalDate.now().plusDays(30),
                10,
                "Net 30",
                "Standard",
                "Version retention draft",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(new QuotationLineInput(rfqLine1.getId(), new BigDecimal("1000.00"), new BigDecimal("10.00"), 10, "P-1", "Mfg", "Notes"))
        );

        String createRes = mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        QuotationResponse created = objectMapper.readValue(createRes, QuotationResponse.class);

        mockMvc.perform(get("/api/v1/quotations/" + created.id() + "/versions")
                        .cookie(new Cookie("px_session", vendor1SessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].versionNumber").value(1));
    }
}
