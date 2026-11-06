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
@Transactional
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
    @DisplayName("FR-QUO-001..003: Vendor can create draft quotation with automated commercial calculations")
    void testCreateDraftQuotationWithCalculations() throws Exception {
        CreateQuotationRequest req = new CreateQuotationRequest(
                rfq.getId(),
                "USD",
                LocalDate.now().plusDays(30),
                14,
                "Net 30",
                "1 Year Standard",
                "Quotation for high-grade switches",
                new BigDecimal("100.00"), // Tax
                new BigDecimal("50.00"),  // Shipping
                List.of(new QuotationLineInput(
                        rfqLine1.getId(),
                        new BigDecimal("1200.00"), // Unit price
                        new BigDecimal("10.00"),   // Quantity: 10 * 1200 = 12000 subtotal
                        14,
                        "SW-48-PRO",
                        "Cisco",
                        "Includes mounting kit"
                ))
        );

        // Subtotal = 12000, Total = 12000 + 100 + 50 = 12150
        mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.subtotal").value(12000.00))
                .andExpect(jsonPath("$.taxAmount").value(100.00))
                .andExpect(jsonPath("$.shippingAmount").value(50.00))
                .andExpect(jsonPath("$.totalAmount").value(12150.00))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.lines[0].lineTotal").value(12000.00));
    }

    @Test
    @DisplayName("FR-QUO-001: Uninvited vendor cannot submit quotation; duplicate bid is rejected")
    void testInvitationRestrictionAndUniqueness() throws Exception {
        // Vendor 2 is not invited
        CreateQuotationRequest req = new CreateQuotationRequest(
                rfq.getId(),
                "USD",
                LocalDate.now().plusDays(30),
                7,
                "Net 15",
                "90 Days",
                "Uninvited bid",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(new QuotationLineInput(rfqLine1.getId(), new BigDecimal("1000.00"), new BigDecimal("10.00"), 7, "P-1", "Mfg", "Notes"))
        );

        mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor2SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());

        // Now Vendor 1 creates a valid draft
        mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        // Vendor 1 attempts to create a second quotation on the same RFQ -> 409 Conflict
        mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("FR-QUO-008: Internal procurement staff strictly prohibited from creating quotations")
    void testInternalStaffProhibitedFromCreatingQuotations() throws Exception {
        CreateQuotationRequest req = new CreateQuotationRequest(
                rfq.getId(),
                "USD",
                LocalDate.now().plusDays(30),
                7,
                "Net 30",
                "1 Year",
                "Admin trying to create quote",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(new QuotationLineInput(rfqLine1.getId(), new BigDecimal("1000.00"), new BigDecimal("10.00"), 7, "P-1", "Mfg", "Notes"))
        );

        mockMvc.perform(post("/api/v1/quotations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("FR-QUO-004..005: Draft editing increments version; submission freezes quotation")
    void testDraftEditingAndSubmissionFreezing() throws Exception {
        CreateQuotationRequest createReq = new CreateQuotationRequest(
                rfq.getId(),
                "USD",
                LocalDate.now().plusDays(30),
                10,
                "Net 30",
                "Standard",
                "Initial Draft",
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
        UUID quotationId = created.id();
        assertThat(created.version()).isEqualTo(1);

        // FR-QUO-004 & FR-QUO-010: Update draft with revised pricing
        UpdateQuotationRequest updateReq = new UpdateQuotationRequest(
                LocalDate.now().plusDays(45),
                8,
                "Net 45",
                "Extended 2 Year",
                "Revised competitive pricing",
                new BigDecimal("50.00"),
                new BigDecimal("25.00"),
                List.of(new QuotationLineInput(rfqLine1.getId(), new BigDecimal("1050.00"), new BigDecimal("10.00"), 8, "P-1-REV", "Mfg", "Discounted"))
        );

        mockMvc.perform(put("/api/v1/quotations/" + quotationId)
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.subtotal").value(10500.00))
                .andExpect(jsonPath("$.totalAmount").value(10575.00));

        // FR-QUO-005: Submit quotation
        mockMvc.perform(post("/api/v1/quotations/" + quotationId + "/submit")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.submittedAt").isNotEmpty());

        // Attempting to edit submitted quotation must be rejected (frozen)
        mockMvc.perform(put("/api/v1/quotations/" + quotationId)
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("FR-QUO-006: Sealed bid isolation conceals prices from internal staff and blocks peer vendors")
    void testSealedBidIsolation() throws Exception {
        // Vendor 1 creates and submits a quotation
        CreateQuotationRequest createReq = new CreateQuotationRequest(
                rfq.getId(),
                "USD",
                LocalDate.now().plusDays(30),
                10,
                "Net 30",
                "Standard",
                "Confidential Bid",
                new BigDecimal("200.00"),
                new BigDecimal("100.00"),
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
        UUID quotationId = created.id();

        // 1. Vendor 1 views their own quotation -> sees full pricing
        mockMvc.perform(get("/api/v1/quotations/" + quotationId)
                        .cookie(new Cookie("px_session", vendor1SessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(15300.00))
                .andExpect(jsonPath("$.lines[0].unitPrice").value(1500.00));

        // 2. Vendor 2 attempts to view Vendor 1's quotation -> 403 Forbidden
        mockMvc.perform(get("/api/v1/quotations/" + quotationId)
                        .cookie(new Cookie("px_session", vendor2SessionId)))
                .andExpect(status().isForbidden());

        // 3. Administrator views quotation while RFQ is OPEN before deadline -> Pricing is REDACTED (null)
        mockMvc.perform(get("/api/v1/quotations/" + quotationId)
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").isEmpty())
                .andExpect(jsonPath("$.subtotal").isEmpty())
                .andExpect(jsonPath("$.lines[0].unitPrice").isEmpty());
    }

    @Test
    @DisplayName("FR-QUO-007: Vendor can withdraw quotation before deadline with reason")
    void testWithdrawQuotation() throws Exception {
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
        UUID quotationId = created.id();

        WithdrawQuotationRequest withdrawReq = new WithdrawQuotationRequest("Supplier stock shortage prevent fulfilling order specifications");

        mockMvc.perform(post("/api/v1/quotations/" + quotationId + "/withdraw")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendor1SessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(withdrawReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WITHDRAWN"))
                .andExpect(jsonPath("$.withdrawalReason").value("Supplier stock shortage prevent fulfilling order specifications"))
                .andExpect(jsonPath("$.withdrawnAt").isNotEmpty());
    }
}
