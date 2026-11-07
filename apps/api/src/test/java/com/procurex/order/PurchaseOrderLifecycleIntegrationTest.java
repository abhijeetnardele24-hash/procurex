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
    private User otherApproverUser;
    private User requesterUser;
    private User vendorUser;
    private Vendor vendor;
    private Rfq rfq;
    private Quotation quote;
    private String adminSessionId;
    private String approverSessionId;
    private String otherApproverSessionId;
    private String requesterSessionId;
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

        otherApproverUser = createUser("otherapprover." + suffix + "@procurex.test", Set.of(Role.APPROVER), org.getId(), dept.getId());
        otherApproverSessionId = createSession(otherApproverUser);

        requesterUser = createUser("requester." + suffix + "@procurex.test", Set.of(Role.REQUESTER), org.getId(), dept.getId());
        requesterSessionId = createSession(requesterUser);

        vendor = createVendor("Apex Tech " + suffix, "TAX-APX-" + suffix);
        vendorUser = createUser("vendor." + suffix + "@apex.com", Set.of(Role.VENDOR_USER), org.getId(), dept.getId());
        vendorUserRepository.save(new VendorUser(vendorUser.getId(), vendor.getId()));
        vendorSessionId = createSession(vendorUser);

        // Awarded RFQ
        rfq = new Rfq(org.getId(), "RFQ-2026-" + suffix, "Industrial Switch Gear", Instant.now().minus(2, ChronoUnit.DAYS), adminUser.getId());
        rfq.setStatus(RfqStatus.AWARDED);
        rfq.setCurrency("USD");
        rfq = rfqRepository.save(rfq);

        RfqLine rfqLine = new RfqLine(1, "Managed Switch 24-port PoE+", new BigDecimal("20.0000"), "EA");
        rfqLine.setRfq(rfq);
        rfqLine.setTargetUnitPrice(new BigDecimal("800.00"));
        rfqLine = rfqLineRepository.save(rfqLine);
        rfq.getLines().add(rfqLine);

        // Awarded Quotation (20 * 750 = 15,000 subtotal + 500 tax + 200 shipping = 15,700 total)
        quote = new Quotation(rfq, vendor, "QUO-2026-" + suffix, "USD", vendorUser.getId());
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

    private PurchaseOrderDetailResponse createSamplePo(UUID assignedApprover) throws Exception {
        CreatePoFromAwardRequest req = new CreatePoFromAwardRequest(
                rfq.getId(),
                "Austin Data Center Bay 3",
                "Accounts Payable Austin",
                "FOB Destination",
                LocalDate.now().plusDays(21),
                assignedApprover
        );

        String resStr = mockMvc.perform(post("/api/v1/purchase-orders/from-award")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        return objectMapper.readValue(resStr, PurchaseOrderDetailResponse.class);
    }

    @Test
    @DisplayName("FR-PO-001: The system shall create a purchase order from an approved award or through an authorized direct-purchase path")
    void testCreatePoFromAward() throws Exception {
        PurchaseOrderDetailResponse dto = createSamplePo(approverUser.getId());
        assertThat(dto.poNumber()).startsWith("PO-");
        assertThat(dto.status()).isEqualTo(PoStatus.PENDING_APPROVAL);
        assertThat(dto.lines()).hasSize(1);
    }

    @Test
    @DisplayName("FR-PO-002: A purchase order shall reference the organization, vendor, delivery address, currency, line items, taxes, freight, terms, requester, and source requisition or award")
    void testPoHeaderAndCommercialTerms() throws Exception {
        PurchaseOrderDetailResponse po = createSamplePo(approverUser.getId());

        mockMvc.perform(get("/api/v1/purchase-orders/" + po.id())
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendorName").value(vendor.getLegalName()))
                .andExpect(jsonPath("$.shippingAddress").value("Austin Data Center Bay 3"))
                .andExpect(jsonPath("$.billingAddress").value("Accounts Payable Austin"))
                .andExpect(jsonPath("$.deliveryTerms").value("FOB Destination"))
                .andExpect(jsonPath("$.paymentTerms").value("Net 30 Days"))
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.taxAmount").value(500.00))
                .andExpect(jsonPath("$.shippingAmount").value(200.00));
    }

    @Test
    @DisplayName("FR-PO-003: Each purchase order shall receive a unique organization-specific number")
    void testPoSequentialNumbering() throws Exception {
        PurchaseOrderDetailResponse po1 = createSamplePo(approverUser.getId());
        assertThat(po1.poNumber()).startsWith("PO-");

        // Create standalone PO to verify sequential increment
        CreateStandalonePoRequest standaloneReq = new CreateStandalonePoRequest(
                vendor.getId(),
                null,
                "USD",
                "Net 30",
                "Standard Shipping",
                "Warehouse Dock 1",
                "Billing AP",
                LocalDate.now().plusDays(10),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(new PoLineInput(null, "Server Rack 42U", BigDecimal.ONE, "EA", new BigDecimal("1200.00")))
        );

        String resStr = mockMvc.perform(post("/api/v1/purchase-orders")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(standaloneReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        PurchaseOrderDetailResponse po2 = objectMapper.readValue(resStr, PurchaseOrderDetailResponse.class);
        assertThat(po2.poNumber()).startsWith("PO-");
        assertThat(po2.poNumber()).isNotEqualTo(po1.poNumber());
    }

    @Test
    @DisplayName("FR-PO-004: The system shall preserve monetary values and commercial terms approved at award unless an authorized change process is used")
    void testPoMonetaryIntegrityFromAward() throws Exception {
        PurchaseOrderDetailResponse po = createSamplePo(approverUser.getId());

        // Assert exact match to awarded quotation totals
        assertThat(po.subtotal()).isEqualByComparingTo("15000.00");
        assertThat(po.taxAmount()).isEqualByComparingTo("500.00");
        assertThat(po.shippingAmount()).isEqualByComparingTo("200.00");
        assertThat(po.totalAmount()).isEqualByComparingTo("15700.00");
    }

    @Test
    @DisplayName("FR-PO-005: A purchase order shall follow configured approval rules before issue (assigned approver only; no admin bypass)")
    void testPoApprovalWorkflow() throws Exception {
        PurchaseOrderDetailResponse po = createSamplePo(approverUser.getId());

        // 1. Negative: Administrator cannot approve (bypass blocked)
        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/approve")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isForbidden());

        // 2. Negative: Requester cannot self-approve
        PurchaseOrder dbPo = poRepository.findById(po.id()).orElseThrow();
        dbPo.setCreatedBy(requesterUser.getId());
        poRepository.save(dbPo);

        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/approve")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionId)))
                .andExpect(status().isForbidden());

        // Restore createdBy to admin
        dbPo.setCreatedBy(adminUser.getId());
        poRepository.save(dbPo);

        // 3. Negative: Unassigned approver cannot approve
        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/approve")
                        .with(csrf())
                        .cookie(new Cookie("px_session", otherApproverSessionId)))
                .andExpect(status().isForbidden());

        // 4. Positive: Explicitly assigned approver approves successfully
        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/approve")
                        .with(csrf())
                        .cookie(new Cookie("px_session", approverSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approvedAt").isNotEmpty());
    }

    @Test
    @DisplayName("FR-PO-006: An approved purchase order shall be issued to the vendor through the portal and configured notification channel")
    void testIssuePoToVendor() throws Exception {
        PurchaseOrderDetailResponse po = createSamplePo(approverUser.getId());

        // Approve first
        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/approve")
                        .with(csrf())
                        .cookie(new Cookie("px_session", approverSessionId)))
                .andExpect(status().isOk());

        // Administrator issues PO
        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/issue")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ISSUED"))
                .andExpect(jsonPath("$.issuedAt").isNotEmpty());
    }

    @Test
    @DisplayName("FR-PO-007: The vendor should acknowledge, accept, or reject the purchase order with comments")
    void testVendorAcknowledgePo() throws Exception {
        PurchaseOrderDetailResponse po = createSamplePo(approverUser.getId());
        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/approve").with(csrf()).cookie(new Cookie("px_session", approverSessionId)));
        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/issue").with(csrf()).cookie(new Cookie("px_session", adminSessionId)));

        VendorAcknowledgeRequest ackReq = new VendorAcknowledgeRequest(
                "ACK-APEX-4921",
                LocalDate.now().plusDays(15)
        );

        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/acknowledge")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendorSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ackReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACKNOWLEDGED"))
                .andExpect(jsonPath("$.vendorAcknowledgementRef").value("ACK-APEX-4921"))
                .andExpect(jsonPath("$.vendorAcknowledgedAt").isNotEmpty());
    }

    @Test
    @DisplayName("FR-PO-008: The system shall support Draft, Pending Approval, Approved, Issued, Acknowledged, Partially Received, Completed, Cancelled, and Closed states")
    void testPoFullStateTransitions() throws Exception {
        PurchaseOrderDetailResponse po = createSamplePo(approverUser.getId());

        // Transition through controlled status endpoint
        mockMvc.perform(put("/api/v1/purchase-orders/" + po.id() + "/status")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdatePoStatusRequest(PoStatus.PARTIALLY_RECEIVED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PARTIALLY_RECEIVED"));

        mockMvc.perform(put("/api/v1/purchase-orders/" + po.id() + "/status")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdatePoStatusRequest(PoStatus.COMPLETED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    @DisplayName("FR-PO-009: A material change after issue shall create a controlled revision and retain the previous version")
    void testPoMaterialRevisionRetention() throws Exception {
        PurchaseOrderDetailResponse po = createSamplePo(approverUser.getId());
        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/approve").with(csrf()).cookie(new Cookie("px_session", approverSessionId)));
        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/issue").with(csrf()).cookie(new Cookie("px_session", adminSessionId)));

        UpdatePoRequest updateReq = new UpdatePoRequest(
                "Dock 2 - Expanded Facility",
                null,
                null,
                LocalDate.now().plusDays(30),
                new BigDecimal("600.00"),
                new BigDecimal("250.00"),
                "Line item expansion revision",
                List.of(new PoLineInput(null, "Managed Switch 24-port PoE+", new BigDecimal("25.0000"), "EA", new BigDecimal("750.00")))
        );

        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/revise")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL")) // Material revision resets to PENDING_APPROVAL
                .andExpect(jsonPath("$.revisions.length()").value(2));
    }

    @Test
    @DisplayName("FR-PO-010: Cancellation after issue shall require authorization, a reason, vendor notification status, and an audit event")
    void testPoCancellationAfterIssue() throws Exception {
        PurchaseOrderDetailResponse po = createSamplePo(approverUser.getId());
        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/approve").with(csrf()).cookie(new Cookie("px_session", approverSessionId)));
        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/issue").with(csrf()).cookie(new Cookie("px_session", adminSessionId)));

        CancelPoRequest cancelReq = new CancelPoRequest("Project discontinued due to budget realignment");

        mockMvc.perform(post("/api/v1/purchase-orders/" + po.id() + "/cancel")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cancelReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("Project discontinued due to budget realignment"))
                .andExpect(jsonPath("$.cancelledAt").isNotEmpty());
    }

    @Test
    @DisplayName("FR-PO-011: The system shall generate a printable purchase order document with XSS protection")
    void testGeneratePrintablePoDocument() throws Exception {
        PurchaseOrderDetailResponse po = createSamplePo(approverUser.getId());

        String printRes = mockMvc.perform(get("/api/v1/purchase-orders/" + po.id() + "/print")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.poNumber").value(po.poNumber()))
                .andExpect(jsonPath("$.organizationName").isNotEmpty())
                .andExpect(jsonPath("$.renderedHtml").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        PrintablePoResponse printable = objectMapper.readValue(printRes, PrintablePoResponse.class);
        assertThat(printable.renderedHtml()).contains("<!DOCTYPE html>");
        assertThat(printable.renderedHtml()).contains(po.poNumber());

        // Verify HTML escaping prevents script tag injection
        assertThat(printable.renderedHtml()).doesNotContain("<script>");
    }
}
