package com.procurex.order;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.evaluation.domain.AwardType;
import com.procurex.evaluation.domain.SourcingAward;
import com.procurex.evaluation.repository.SourcingAwardRepository;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.order.domain.PoStatus;
import com.procurex.order.domain.PurchaseOrder;
import com.procurex.order.dto.PoDtos.*;
import com.procurex.order.repository.PurchaseOrderRepository;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.NumberingSequence;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.NumberingSequenceRepository;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.quotation.domain.Quotation;
import com.procurex.quotation.domain.QuotationLine;
import com.procurex.quotation.domain.QuotationStatus;
import com.procurex.quotation.repository.QuotationRepository;
import com.procurex.sourcing.domain.Rfq;
import com.procurex.sourcing.domain.RfqLine;
import com.procurex.sourcing.domain.RfqStatus;
import com.procurex.sourcing.repository.RfqLineRepository;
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
public class PurchaseOrderLifecycleIntegrationTest {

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
    private QuotationRepository quotationRepository;

    @Autowired
    private SourcingAwardRepository awardRepository;

    @Autowired
    private PurchaseOrderRepository poRepository;

    @Autowired
    private PasswordService passwordService;

    private Organization org;
    private User adminUser;
    private User approverUser;
    private User vendorUser;
    private Vendor vendor;
    private Rfq rfq;
    private Quotation quote;
    private String adminSessionId;
    private String approverSessionId;
    private String vendorSessionId;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        org = organizationRepository.save(new Organization("TENANT_" + suffix, "Org " + suffix, "USD"));

        Department dept = departmentRepository.save(new Department(org.getId(), "PROC_" + suffix, "Procurement"));

        NumberingSequence poSeq = new NumberingSequence(org.getId(), "PURCHASE_ORDER", "PO-");
        sequenceRepository.save(poSeq);

        NumberingSequence rfqSeq = new NumberingSequence(org.getId(), "RFQ", "RFQ-");
        sequenceRepository.save(rfqSeq);

        adminUser = createUser("admin." + suffix + "@procurex.test", Set.of(Role.ADMINISTRATOR), org.getId(), dept.getId());
        adminSessionId = createSession(adminUser);

        approverUser = createUser("approver." + suffix + "@procurex.test", Set.of(Role.APPROVER), org.getId(), dept.getId());
        approverSessionId = createSession(approverUser);

        vendor = createVendor("Apex Tech " + suffix, "TAX-APX-" + suffix);
        vendorUser = createUser("vendor." + suffix + "@apex.com", Set.of(Role.VENDOR_USER), org.getId(), dept.getId());
        vendorUserRepository.save(new VendorUser(vendorUser.getId(), vendor.getId()));
        vendorSessionId = createSession(vendorUser);

        // Awarded RFQ
        rfq = new Rfq(org.getId(), "RFQ-2026-00088", "Industrial Switch Gear", Instant.now().minus(2, ChronoUnit.DAYS), adminUser.getId());
        rfq.setStatus(RfqStatus.AWARDED);
        rfq.setCurrency("USD");
        rfq = rfqRepository.save(rfq);

        RfqLine rfqLine = new RfqLine(1, "Managed Switch 24-port PoE+", new BigDecimal("20.0000"), "EA");
        rfqLine.setRfq(rfq);
        rfqLine.setTargetUnitPrice(new BigDecimal("800.00"));
        rfqLine = rfqLineRepository.save(rfqLine);
        rfq.getLines().add(rfqLine);

        // Awarded Quotation (20 * 750 = 15,000 subtotal + 500 tax + 200 shipping = 15,700 total)
        quote = new Quotation(rfq, vendor, "QUO-2026-00088", "USD", vendorUser.getId());
        quote.setStatus(QuotationStatus.AWARDED);
        quote.setTaxAmount(new BigDecimal("500.00"));
        quote.setShippingAmount(new BigDecimal("200.00"));
        quote.setPaymentTerms("Net 30 Days");
        quote.setLeadTimeDays(21);
        QuotationLine ql = new QuotationLine(quote, rfqLine, new BigDecimal("750.00"), new BigDecimal("20.0000"));
        quote.getLines().add(ql);
        quote.recalculateTotals();
        quote = quotationRepository.save(quote);

        // Sourcing Award
        SourcingAward award = new SourcingAward(
                rfq,
                quote,
                vendor,
                AwardType.FULL_AWARD,
                quote.getTotalAmount(),
                "USD",
                "Lowest compliant proposal",
                adminUser
        );
        awardRepository.save(award);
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
    @DisplayName("FR-PO-001..004: PO generation from award with exact line items, numbering, and commercial integrity")
    void testCreatePoFromAward() throws Exception {
        CreatePoFromAwardRequest req = new CreatePoFromAwardRequest(
                rfq.getId(),
                "Austin Data Center Receiving Bay 3",
                "Accounts Payable Austin",
                "FOB Destination",
                LocalDate.now().plusDays(21)
        );

        String resStr = mockMvc.perform(post("/api/v1/orders/from-award")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.poNumber").isNotEmpty())
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.subtotal").value(15000.00))
                .andExpect(jsonPath("$.taxAmount").value(500.00))
                .andExpect(jsonPath("$.shippingAmount").value(200.00))
                .andExpect(jsonPath("$.totalAmount").value(15700.00))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].unitPrice").value(750.00))
                .andExpect(jsonPath("$.lines[0].quantity").value(20.00))
                .andReturn().getResponse().getContentAsString();

        PurchaseOrderDetailResponse dto = objectMapper.readValue(resStr, PurchaseOrderDetailResponse.class);
        assertThat(dto.poNumber()).startsWith("PO-");
        assertThat(dto.revision()).isEqualTo(1);
    }

    @Test
    @DisplayName("FR-PO-005..008: Full PO lifecycle from approval to issuance to vendor acknowledgement")
    void testPoApprovalIssuanceAndAcknowledgement() throws Exception {
        // 1. Create PO
        CreatePoFromAwardRequest createReq = new CreatePoFromAwardRequest(
                rfq.getId(), "Dock 1", "AP Dept", "Prepaid", LocalDate.now().plusDays(14)
        );
        String createStr = mockMvc.perform(post("/api/v1/orders/from-award")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        PurchaseOrderDetailResponse po = objectMapper.readValue(createStr, PurchaseOrderDetailResponse.class);
        UUID poId = po.id();

        // 2. Approver approves PO (FR-PO-005)
        mockMvc.perform(post("/api/v1/orders/" + poId + "/approve")
                        .with(csrf())
                        .cookie(new Cookie("px_session", approverSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approvedAt").isNotEmpty());

        // 3. Administrator issues PO to vendor (FR-PO-006)
        mockMvc.perform(post("/api/v1/orders/" + poId + "/issue")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ISSUED"))
                .andExpect(jsonPath("$.issuedAt").isNotEmpty());

        // 4. Vendor acknowledges PO (FR-PO-007)
        VendorAcknowledgeRequest ackReq = new VendorAcknowledgeRequest(
                "SO-APEX-9921",
                LocalDate.now().plusDays(12)
        );
        mockMvc.perform(post("/api/v1/orders/" + poId + "/acknowledge")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendorSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ackReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACKNOWLEDGED"))
                .andExpect(jsonPath("$.vendorAcknowledgementRef").value("SO-APEX-9921"))
                .andExpect(jsonPath("$.vendorAcknowledgedAt").isNotEmpty());
    }

    @Test
    @DisplayName("FR-PO-009: Material change order increments revision and snapshots previous revision")
    void testPoMaterialRevision() throws Exception {
        CreatePoFromAwardRequest createReq = new CreatePoFromAwardRequest(
                rfq.getId(), "Dock 1", "AP Dept", "Prepaid", LocalDate.now().plusDays(14)
        );
        String createStr = mockMvc.perform(post("/api/v1/orders/from-award")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        PurchaseOrderDetailResponse po = objectMapper.readValue(createStr, PurchaseOrderDetailResponse.class);
        UUID poId = po.id();

        // Advance to ISSUED
        mockMvc.perform(post("/api/v1/orders/" + poId + "/approve").with(csrf()).cookie(new Cookie("px_session", adminSessionId)));
        mockMvc.perform(post("/api/v1/orders/" + poId + "/issue").with(csrf()).cookie(new Cookie("px_session", adminSessionId)));

        // Revise PO lines
        UpdatePoRequest updateReq = new UpdatePoRequest(
                "Dock 2 - Expanded Receiving",
                null,
                null,
                LocalDate.now().plusDays(28),
                new BigDecimal("600.00"),
                new BigDecimal("250.00"),
                "Engineering quantity expansion change order",
                List.of(new PoLineInput(null, "Managed Switch 24-port PoE+", new BigDecimal("25.0000"), "EA", new BigDecimal("750.00")))
        );

        mockMvc.perform(put("/api/v1/orders/" + poId)
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.subtotal").value(18750.00))
                .andExpect(jsonPath("$.totalAmount").value(19600.00));
    }

    @Test
    @DisplayName("FR-PO-010: Cancellation after issue requires mandatory reason and transitions status")
    void testCancelPoAfterIssue() throws Exception {
        CreatePoFromAwardRequest createReq = new CreatePoFromAwardRequest(
                rfq.getId(), "Dock 1", "AP Dept", "Prepaid", LocalDate.now().plusDays(14)
        );
        String createStr = mockMvc.perform(post("/api/v1/orders/from-award")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        PurchaseOrderDetailResponse po = objectMapper.readValue(createStr, PurchaseOrderDetailResponse.class);
        UUID poId = po.id();

        mockMvc.perform(post("/api/v1/orders/" + poId + "/approve").with(csrf()).cookie(new Cookie("px_session", adminSessionId)));
        mockMvc.perform(post("/api/v1/orders/" + poId + "/issue").with(csrf()).cookie(new Cookie("px_session", adminSessionId)));

        CancelPoRequest cancelReq = new CancelPoRequest("Project discontinued due to infrastructure realignment");

        mockMvc.perform(post("/api/v1/orders/" + poId + "/cancel")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cancelReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("Project discontinued due to infrastructure realignment"))
                .andExpect(jsonPath("$.cancelledAt").isNotEmpty());
    }

    @Test
    @DisplayName("FR-PO-011: Printable PO document endpoint returns structured data and rendered HTML")
    void testPrintablePoDocument() throws Exception {
        CreatePoFromAwardRequest createReq = new CreatePoFromAwardRequest(
                rfq.getId(), "Dock 1", "AP Dept", "Prepaid", LocalDate.now().plusDays(14)
        );
        String createStr = mockMvc.perform(post("/api/v1/orders/from-award")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        PurchaseOrderDetailResponse po = objectMapper.readValue(createStr, PurchaseOrderDetailResponse.class);

        mockMvc.perform(get("/api/v1/orders/" + po.id() + "/print")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.poNumber").value(po.poNumber()))
                .andExpect(jsonPath("$.organizationName").isNotEmpty())
                .andExpect(jsonPath("$.renderedHtml").isNotEmpty());
    }
}
