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
import com.procurex.vendor.repository.VendorRepository;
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
    private Vendor vendor;
    private PurchaseOrder po;
    private PurchaseOrderLine poLine1;
    private PurchaseOrderLine poLine2;
    private String adminSessionId;
    private String requesterSessionId;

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

        // Create an ISSUED Purchase Order with 2 lines
        po = new PurchaseOrder(org.getId(), "PO-2026-00055", vendor, "USD", adminUser.getId());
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
    @DisplayName("FR-REC-001..004: Partial receipt updates line received quantity and transitions PO to PARTIALLY_RECEIVED")
    void testPartialReceipt() throws Exception {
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
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.receiptNumber").isNotEmpty())
                .andExpect(jsonPath("$.lines[0].acceptedQuantity").value(6.0000));

        // Verify PO transitioned to PARTIALLY_RECEIVED
        PurchaseOrder updatedPo = poRepository.findById(po.getId()).orElseThrow();
        assertThat(updatedPo.getStatus()).isEqualTo(PoStatus.PARTIALLY_RECEIVED);

        PurchaseOrderLine updatedLine1 = poLineRepository.findById(poLine1.getId()).orElseThrow();
        assertThat(updatedLine1.getReceivedQuantity()).isEqualByComparingTo("6.0000");
    }

    @Test
    @DisplayName("FR-REC-003: Cumulative accepted quantity cannot exceed ordered line quantity")
    void testCannotOverReceive() throws Exception {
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
    @DisplayName("FR-REC-005: Full receipt across all lines transitions PO to COMPLETED")
    void testFullReceiptCompletesPo() throws Exception {
        CreateReceiptRequest fullReq = new CreateReceiptRequest(
                po.getId(),
                "DN-FULL",
                "UPS",
                "TRK-UPS-123",
                Instant.now(),
                "Complete delivery received",
                List.of(
                        new ReceiptLineInput(poLine1.getId(), new BigDecimal("10.0000"), BigDecimal.ZERO, "All 10 transceivers verified"),
                        new ReceiptLineInput(poLine2.getId(), new BigDecimal("5.0000"), BigDecimal.ZERO, "All 5 patch panels verified")
                ),
                null
        );

        mockMvc.perform(post("/api/v1/receipts")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(fullReq)))
                .andExpect(status().isCreated());

        PurchaseOrder updatedPo = poRepository.findById(po.getId()).orElseThrow();
        assertThat(updatedPo.getStatus()).isEqualTo(PoStatus.COMPLETED);
    }

    @Test
    @DisplayName("FR-REC-005: Short-closing partially received PO transitions status to CLOSED")
    void testShortClosePo() throws Exception {
        // First partially receive 5 units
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
        mockMvc.perform(post("/api/v1/receipts").with(csrf()).cookie(new Cookie("px_session", adminSessionId)).contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(partialReq)));

        // Short close remaining balance
        ShortClosePoRequest shortCloseReq = new ShortClosePoRequest("Remaining units cancelled by agreement with supplier due to production line end");

        mockMvc.perform(post("/api/v1/orders/" + po.getId() + "/short-close")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shortCloseReq)))
                .andExpect(status().isNoContent());

        PurchaseOrder updatedPo = poRepository.findById(po.getId()).orElseThrow();
        assertThat(updatedPo.getStatus()).isEqualTo(PoStatus.CLOSED);
    }

    @Test
    @DisplayName("FR-REC-006: Discrepancy logging records damaged items and notifies vendor")
    void testDiscrepancyLogging() throws Exception {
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

        mockMvc.perform(post("/api/v1/receipts")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(discReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.discrepancies.length()").value(1))
                .andExpect(jsonPath("$.discrepancies[0].discrepancyType").value("DAMAGED"))
                .andExpect(jsonPath("$.discrepancies[0].discrepantQuantity").value(2.0000))
                .andExpect(jsonPath("$.discrepancies[0].vendorNotified").value(true));
    }
}
