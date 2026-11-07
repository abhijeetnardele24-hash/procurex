package com.procurex.receipt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.order.domain.PoStatus;
import com.procurex.order.domain.PurchaseOrder;
import com.procurex.order.domain.PurchaseOrderLine;
import com.procurex.order.repository.PurchaseOrderLineRepository;
import com.procurex.order.repository.PurchaseOrderRepository;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.NumberingSequence;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.NumberingSequenceRepository;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.receipt.domain.DiscrepancyType;
import com.procurex.receipt.dto.ReceiptDtos.*;
import com.procurex.receipt.repository.ReceiptRepository;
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
public class ReceiptLifecycleIntegrationTest {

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
    private PurchaseOrderRepository poRepository;

    @Autowired
    private PurchaseOrderLineRepository poLineRepository;

    @Autowired
    private ReceiptRepository receiptRepository;

    @Autowired
    private PasswordService passwordService;

    private Organization org;
    private User adminUser;
    private User requesterUser;
    private User vendorUser;
    private Vendor vendor;
    private PurchaseOrder po;
    private PurchaseOrderLine poLine1;
    private PurchaseOrderLine poLine2;
    private String adminSessionId;
    private String requesterSessionId;
    private String vendorSessionId;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        org = organizationRepository.save(new Organization("TENANT_" + suffix, "Org " + suffix, "USD"));

        Department dept = departmentRepository.save(new Department(org.getId(), "WH_" + suffix, "Warehouse"));

        NumberingSequence recSeq = new NumberingSequence(org.getId(), "RECEIPT", "REC-");
        sequenceRepository.save(recSeq);

        adminUser = createUser("admin." + suffix + "@procurex.test", Set.of(Role.ADMINISTRATOR), org.getId(), dept.getId());
        adminSessionId = createSession(adminUser);

        requesterUser = createUser("requester." + suffix + "@procurex.test", Set.of(Role.REQUESTER), org.getId(), dept.getId());
        requesterSessionId = createSession(requesterUser);

        vendor = createVendor("Global Logistics " + suffix, "TAX-GLO-" + suffix);
        vendorUser = createUser("vendor." + suffix + "@globallogistics.com", Set.of(Role.VENDOR_USER), org.getId(), dept.getId());
        vendorUserRepository.save(new VendorUser(vendorUser.getId(), vendor.getId()));
        vendorSessionId = createSession(vendorUser);

        // Create an ISSUED Purchase Order with 2 lines
        po = new PurchaseOrder(org.getId(), "PO-2026-" + suffix, vendor, "USD", adminUser.getId());
        po.setStatus(PoStatus.ISSUED);
        po = poRepository.save(po);

        // Line 1: 10 units @ $100
        poLine1 = new PurchaseOrderLine(po, 1, "Fiber Optic Transceivers 10G", new BigDecimal("10.0000"), "EA", new BigDecimal("100.00"));
        poLine1 = poLineRepository.save(poLine1);
        po.getLines().add(poLine1);

        // Line 2: 5 units @ $200
        poLine2 = new PurchaseOrderLine(po, 2, "Patch Panels 24-Port", new BigDecimal("5.0000"), "EA", new BigDecimal("200.00"));
        poLine2 = poLineRepository.save(poLine2);
        po.getLines().add(poLine2);

        po.recalculateTotals();
        po = poRepository.save(po);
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
    @DisplayName("FR-REC-001: An authorized receiver shall record goods or service receipt against an issued purchase order")
    void testRecordGoodsReceipt() throws Exception {
        CreateReceiptRequest req = new CreateReceiptRequest(
                po.getId(),
                "DN-1001",
                "FedEx Freight",
                "TRK-1001",
                Instant.now(),
                "Dock receiving inspection passed",
                List.of(new ReceiptLineInput(poLine1.getId(), new BigDecimal("5.0000"), BigDecimal.ZERO, "5 units accepted")),
                null
        );

        // Receiver/Admin records receipt
        mockMvc.perform(post("/api/v1/receipts")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.receiptNumber").isNotEmpty())
                .andExpect(jsonPath("$.poNumber").value(po.getPoNumber()))
                .andExpect(jsonPath("$.lines[0].acceptedQuantity").value(5.0000));

        // Negative: Vendor cannot record receipts
        mockMvc.perform(post("/api/v1/receipts")
                        .with(csrf())
                        .cookie(new Cookie("px_session", vendorSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("FR-REC-002: A receipt shall identify received quantities, accepted quantities, rejected quantities, date, receiver, location, comments, and supporting evidence")
    void testReceiptDetailFields() throws Exception {
        CreateReceiptRequest req = new CreateReceiptRequest(
                po.getId(),
                "DN-2002",
                "DHL Global",
                "TRK-2002",
                Instant.now(),
                "Inspected at Central Warehouse Dock B",
                List.of(new ReceiptLineInput(poLine1.getId(), new BigDecimal("8.0000"), new BigDecimal("2.0000"), "8 accepted, 2 rejected")),
                null
        );

        String createRes = mockMvc.perform(post("/api/v1/receipts")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        ReceiptResponse created = objectMapper.readValue(createRes, ReceiptResponse.class);

        // Fetch receipt detail by ID
        mockMvc.perform(get("/api/v1/receipts/" + created.id())
                        .cookie(new Cookie("px_session", requesterSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(created.id().toString()))
                .andExpect(jsonPath("$.receiptNumber").value(created.receiptNumber()))
                .andExpect(jsonPath("$.deliveryNoteNumber").value("DN-2002"))
                .andExpect(jsonPath("$.carrierName").value("DHL Global"))
                .andExpect(jsonPath("$.trackingNumber").value("TRK-2002"))
                .andExpect(jsonPath("$.receivedByName").isNotEmpty())
                .andExpect(jsonPath("$.lines[0].acceptedQuantity").value(8.0000))
                .andExpect(jsonPath("$.lines[0].rejectedQuantity").value(2.0000));
    }

    @Test
    @DisplayName("FR-REC-003: The system shall prevent cumulative accepted quantity from exceeding ordered quantity unless an authorized tolerance is configured")
    void testPreventCumulativeOverReceipt() throws Exception {
        // Line 1 ordered quantity is 10. Attempting to receive 15 -> 400 Bad Request
        CreateReceiptRequest overReceiveReq = new CreateReceiptRequest(
                po.getId(),
                "DN-OVER",
                "DHL",
                "TRK-999",
                Instant.now(),
                "Attempting to over-receive",
                List.of(new ReceiptLineInput(poLine1.getId(), new BigDecimal("15.0000"), BigDecimal.ZERO, "Over quantity")),
                null
        );

        mockMvc.perform(post("/api/v1/receipts")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(overReceiveReq)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("FR-REC-004: Partial receipts shall update the purchase order to Partially Received")
    void testPartialReceiptUpdatesPoStatus() throws Exception {
        // Receive 6 of Line 1 (ordered: 10)
        CreateReceiptRequest req = new CreateReceiptRequest(
                po.getId(),
                "DN-99410",
                "FedEx Freight",
                "TRK-8849201",
                Instant.now(),
                "Dock A standard receiving inspection",
                List.of(new ReceiptLineInput(poLine1.getId(), new BigDecimal("6.0000"), BigDecimal.ZERO, "6 accepted in good condition")),
                null
        );

        mockMvc.perform(post("/api/v1/receipts")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        // Verify PO transitioned to PARTIALLY_RECEIVED
        PurchaseOrder updatedPo = poRepository.findById(po.getId()).orElseThrow();
        assertThat(updatedPo.getStatus()).isEqualTo(PoStatus.PARTIALLY_RECEIVED);

        PurchaseOrderLine updatedLine1 = poLineRepository.findById(poLine1.getId()).orElseThrow();
        assertThat(updatedLine1.getReceivedQuantity()).isEqualByComparingTo("6.0000");
    }

    @Test
    @DisplayName("FR-REC-005: Completion shall require all required lines to meet the configured receipt condition or an authorized short-close decision")
    void testPoCompletionAndShortClose() throws Exception {
        // 1. Full receipt completes PO
        PurchaseOrder fullPo = new PurchaseOrder(org.getId(), "PO-FULL-" + UUID.randomUUID().toString().substring(0, 6), vendor, "USD", adminUser.getId());
        fullPo.setStatus(PoStatus.ISSUED);
        fullPo = poRepository.save(fullPo);
        PurchaseOrderLine fullLine = poLineRepository.save(new PurchaseOrderLine(fullPo, 1, "Item A", new BigDecimal("5.0000"), "EA", new BigDecimal("50.00")));
        fullPo.getLines().add(fullLine);
        fullPo.recalculateTotals();
        fullPo = poRepository.save(fullPo);

        CreateReceiptRequest fullReq = new CreateReceiptRequest(
                fullPo.getId(),
                "DN-FULL",
                "UPS",
                "TRK-UPS-123",
                Instant.now(),
                "Complete delivery received",
                List.of(new ReceiptLineInput(fullLine.getId(), new BigDecimal("5.0000"), BigDecimal.ZERO, "All 5 received")),
                null
        );

        mockMvc.perform(post("/api/v1/receipts")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(fullReq)))
                .andExpect(status().isCreated());

        PurchaseOrder completedPo = poRepository.findById(fullPo.getId()).orElseThrow();
        assertThat(completedPo.getStatus()).isEqualTo(PoStatus.COMPLETED);

        // 2. Short-close on partially received PO
        CreateReceiptRequest partialReq = new CreateReceiptRequest(
                po.getId(),
                "DN-PART",
                "Carrier",
                "TRK-001",
                Instant.now(),
                "Partial delivery",
                List.of(new ReceiptLineInput(poLine1.getId(), new BigDecimal("5.0000"), BigDecimal.ZERO, "Partial")),
                null
        );
        mockMvc.perform(post("/api/v1/receipts")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(partialReq)))
                .andExpect(status().isCreated());

        ShortClosePoRequest shortCloseReq = new ShortClosePoRequest("Remaining balance cancelled by buyer/supplier agreement");

        mockMvc.perform(post("/api/v1/purchase-orders/" + po.getId() + "/short-close")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shortCloseReq)))
                .andExpect(status().isNoContent());

        PurchaseOrder closedPo = poRepository.findById(po.getId()).orElseThrow();
        assertThat(closedPo.getStatus()).isEqualTo(PoStatus.CLOSED);
    }

    @Test
    @DisplayName("FR-REC-006: A rejected or damaged delivery shall be recorded with reason and evidence")
    void testDamagedDeliveryDiscrepancy() throws Exception {
        CreateReceiptRequest discReq = new CreateReceiptRequest(
                po.getId(),
                "DN-DAMAGED",
                "FedEx",
                "TRK-DAMAGED-1",
                Instant.now(),
                "Inspection revealed shipping damage",
                List.of(new ReceiptLineInput(poLine1.getId(), new BigDecimal("8.0000"), new BigDecimal("2.0000"), "8 accepted, 2 broken in transit")),
                List.of(new ReceiptDiscrepancyInput(
                        poLine1.getId(),
                        DiscrepancyType.DAMAGED,
                        new BigDecimal("2.0000"),
                        "Glass housing shattered during transit; outer carton crushed"
                ))
        );

        String receiptRes = mockMvc.perform(post("/api/v1/receipts")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(discReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.discrepancies.length()").value(1))
                .andExpect(jsonPath("$.discrepancies[0].discrepancyType").value("DAMAGED"))
                .andExpect(jsonPath("$.discrepancies[0].discrepantQuantity").value(2.0000))
                .andExpect(jsonPath("$.discrepancies[0].vendorNotified").value(true))
                .andReturn().getResponse().getContentAsString();

        ReceiptResponse receipt = objectMapper.readValue(receiptRes, ReceiptResponse.class);

        // Also test standalone discrepancy endpoint
        ReceiptDiscrepancyInput standaloneReq = new ReceiptDiscrepancyInput(
                poLine2.getId(),
                DiscrepancyType.INCORRECT_SPECIFICATION,
                new BigDecimal("1.0000"),
                "Wrong model shipped for line 2"
        );

        mockMvc.perform(post("/api/v1/receipts/" + receipt.id() + "/discrepancy")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(standaloneReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.discrepancyType").value("INCORRECT_SPECIFICATION"))
                .andExpect(jsonPath("$.discrepantQuantity").value(1.0000))
                .andExpect(jsonPath("$.vendorNotified").value(true));

        // Test vendor isolation on receipts listing:
        // Vendor assigned to this PO can list receipts
        mockMvc.perform(get("/api/v1/receipts/po/" + po.getId())
                        .cookie(new Cookie("px_session", vendorSessionId)))
                .andExpect(status().isOk());

        // Competitor vendor cannot view receipts for this PO -> 404 Not Found
        String otherSuffix = UUID.randomUUID().toString().substring(0, 8);
        Vendor competitor = createVendor("Competitor " + otherSuffix, "TAX-COMP-" + otherSuffix);
        User competitorUser = createUser("vendor." + otherSuffix + "@comp.com", Set.of(Role.VENDOR_USER), org.getId(), null);
        vendorUserRepository.save(new VendorUser(competitorUser.getId(), competitor.getId()));
        String competitorSessionId = createSession(competitorUser);

        mockMvc.perform(get("/api/v1/receipts/po/" + po.getId())
                        .cookie(new Cookie("px_session", competitorSessionId)))
                .andExpect(status().isNotFound());
    }
}
