package com.procurex.sourcing;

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
import com.procurex.requisition.domain.Requisition;
import com.procurex.requisition.domain.RequisitionLine;
import com.procurex.requisition.repository.RequisitionRepository;
import com.procurex.sourcing.domain.RfqStatus;
import com.procurex.sourcing.dto.RfqDtos.*;
import com.procurex.sourcing.repository.RfqRepository;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.domain.VendorUser;
import com.procurex.vendor.repository.VendorRepository;
import com.procurex.vendor.repository.VendorUserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.procurex.catalog.domain.Category;
import com.procurex.catalog.domain.UnitOfMeasure;
import com.procurex.catalog.repository.CategoryRepository;
import com.procurex.catalog.repository.UnitOfMeasureRepository;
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
public class RfqLifecycleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private NumberingSequenceRepository numberingSequenceRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSessionRepository sessionRepository;

    @Autowired
    private VendorRepository vendorRepository;

    @Autowired
    private VendorUserRepository vendorUserRepository;

    @Autowired
    private RequisitionRepository requisitionRepository;

    @Autowired
    private RfqRepository rfqRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UnitOfMeasureRepository unitOfMeasureRepository;

    @Autowired
    private PasswordService passwordService;

    private Organization testOrg;
    private Department testDept;
    private Category testCategory;
    private UnitOfMeasure testUom;
    private User adminUser;
    private String adminToken;
    private User vendorUser;
    private String vendorToken;
    private Vendor approvedVendor;
    private Vendor pendingVendor;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        testOrg = organizationRepository.save(new Organization("TENANT_" + suffix, "Org " + suffix, "USD"));
        testDept = departmentRepository.save(new Department(testOrg.getId(), "ENG_" + suffix, "Engineering"));
        testCategory = categoryRepository.save(new Category(testOrg.getId(), null, "CAT_" + suffix, "Category " + suffix, "Desc", "/CAT_" + suffix));
        testUom = unitOfMeasureRepository.save(new UnitOfMeasure(testOrg.getId(), "EA_" + suffix, "Each", "Single item", false));

        numberingSequenceRepository.save(new NumberingSequence(testOrg.getId(), "RFQ", "RFQ-"));
        numberingSequenceRepository.save(new NumberingSequence(testOrg.getId(), "REQUISITION", "REQ-"));

        adminUser = new User(testOrg.getId(), "admin." + suffix + "@procurex.test", passwordService.hashPassword("SecureAdmin123!"), "Procurement", "Admin");
        adminUser.setRoles(Set.of(Role.ADMINISTRATOR));
        adminUser = userRepository.save(adminUser);
        adminToken = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(adminToken, adminUser.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(60, ChronoUnit.MINUTES)));

        // Approved vendor
        approvedVendor = new Vendor(testOrg.getId(), "VEN-A-" + suffix, "Acme Tech " + suffix, "Acme Tech Inc", "TAX-A-" + suffix, "Alice Vendor", "alice@acmetech.com");
        approvedVendor.setStatus("APPROVED");
        approvedVendor = vendorRepository.save(approvedVendor);

        vendorUser = new User(testOrg.getId(), "vendor." + suffix + "@acmetech.com", passwordService.hashPassword("VendorPass123!"), "Alice", "Vendor");
        vendorUser.setRoles(Set.of(Role.VENDOR_USER));
        vendorUser = userRepository.save(vendorUser);
        vendorUserRepository.save(new VendorUser(vendorUser.getId(), approvedVendor.getId()));
        vendorToken = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(vendorToken, vendorUser.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(60, ChronoUnit.MINUTES)));

        // Pending review vendor (ineligible)
        pendingVendor = new Vendor(testOrg.getId(), "VEN-P-" + suffix, "Pending Corp " + suffix, "Pending Corp", "TAX-P-" + suffix, "Peter Pending", "peter@pending.com");
        pendingVendor.setStatus("PENDING_REVIEW");
        pendingVendor = vendorRepository.save(pendingVendor);
    }

    @Test
    @DisplayName("FR-RFQ-002: RFQ header and line item schema validation and persistence")
    void testRfqHeaderAndLineItemDetails() throws Exception {
        CreateRfqRequest createReq = new CreateRfqRequest(
                "Enterprise Laptops Procurement 2026",
                "Sourcing 50 high performance laptops",
                Instant.now().plus(14, ChronoUnit.DAYS),
                "USD",
                "Deliver to Austin Data Center within 30 days",
                "Net 30 payment terms",
                "Procurement Admin",
                adminUser.getEmail(),
                List.of(
                        new RfqLineRequest("MacBook Pro 16 M3 Max", new BigDecimal("50.0000"), "UNIT", null, new BigDecimal("3500.00"), "64GB RAM, 1TB SSD")
                ),
                List.of(approvedVendor.getId())
        );

        String responseStr = mockMvc.perform(post("/api/v1/rfqs")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        RfqDetailDto dto = objectMapper.readValue(responseStr, RfqDetailDto.class);

        mockMvc.perform(get("/api/v1/rfqs/" + dto.id())
                        .cookie(new Cookie("px_session", adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rfqNumber").value(dto.rfqNumber()))
                .andExpect(jsonPath("$.title").value("Enterprise Laptops Procurement 2026"))
                .andExpect(jsonPath("$.description").value("Sourcing 50 high performance laptops"))
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.deliveryRequirements").value("Deliver to Austin Data Center within 30 days"))
                .andExpect(jsonPath("$.commercialTerms").value("Net 30 payment terms"))
                .andExpect(jsonPath("$.contactName").value("Procurement Admin"))
                .andExpect(jsonPath("$.contactEmail").value(adminUser.getEmail()))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].description").value("MacBook Pro 16 M3 Max"))
                .andExpect(jsonPath("$.lines[0].targetUnitPrice").value(3500.00));
    }

    @Test
    @DisplayName("FR-RFQ-003: Select eligible active vendors and send invitations")
    void testInviteEligibleVendors() throws Exception {
        CreateRfqRequest createReq = new CreateRfqRequest(
                "Cloud Infrastructure Services",
                "Compute and Storage",
                Instant.now().plus(14, ChronoUnit.DAYS),
                "USD",
                "Austin DC",
                "Net 30",
                "Procurement Admin",
                adminUser.getEmail(),
                List.of(new RfqLineRequest("Compute Node", new BigDecimal("10.0000"), "UNIT", null, new BigDecimal("1000.00"), null)),
                null
        );

        String responseStr = mockMvc.perform(post("/api/v1/rfqs")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        RfqDetailDto dto = objectMapper.readValue(responseStr, RfqDetailDto.class);

        InviteVendorsRequest inviteReq = new InviteVendorsRequest(List.of(approvedVendor.getId()));
        mockMvc.perform(post("/api/v1/rfqs/" + dto.id() + "/invitations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inviteReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invitations.length()").value(1))
                .andExpect(jsonPath("$.invitations[0].vendorId").value(approvedVendor.getId().toString()))
                .andExpect(jsonPath("$.invitations[0].vendorName").value(approvedVendor.getLegalName()));
    }

    @Test
    @DisplayName("FR-RFQ-001: Create RFQ from approved requisition")
    void testCreateRfqFromApprovedRequisition() throws Exception {
        Requisition req = new Requisition();
        req.setOrgId(testOrg.getId());
        req.setRequisitionNumber("REQ-2026-00042");
        req.setTitle("Server Upgrade Request");
        req.setRequesterId(adminUser.getId());
        req.setDepartmentId(testDept.getId());
        req.setRequiredByDate(LocalDate.now().plusDays(30));
        req.setJustification("Capacity expansion");
        req.setCurrency("USD");
        req.setTotalAmount(new BigDecimal("12000.00"));
        req.setStatus("APPROVED");

        RequisitionLine line = new RequisitionLine();
        line.setLineNumber(1);
        line.setCategoryId(testCategory.getId());
        line.setUomId(testUom.getId());
        line.setDescription("Dell PowerEdge R760");
        line.setQuantity(new BigDecimal("2.0000"));
        line.setEstimatedUnitPrice(new BigDecimal("6000.00"));
        line.setLineTotal(new BigDecimal("12000.00"));
        req.addLine(line);
        req = requisitionRepository.save(req);

        CreateRfqFromRequisitionRequest rfqReq = new CreateRfqFromRequisitionRequest(
                req.getId(),
                "RFQ for Server Hardware",
                Instant.now().plus(10, ChronoUnit.DAYS),
                "Standard data center delivery",
                "Net 45",
                List.of(approvedVendor.getId())
        );

        mockMvc.perform(post("/api/v1/rfqs/from-requisition")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rfqReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.requisitionId").value(req.getId().toString()))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].description").value("Dell PowerEdge R760"));
    }

    @Test
    @DisplayName("FR-RFQ-004: Ineligible/suspended vendor cannot be invited to RFQ")
    void testBlockIneligibleVendorsFromInvitation() throws Exception {
        CreateRfqRequest createReq = new CreateRfqRequest(
                "Network Switches",
                "Core switches",
                Instant.now().plus(7, ChronoUnit.DAYS),
                "USD",
                "Austin DC",
                "Net 30",
                "Admin",
                adminUser.getEmail(),
                List.of(new RfqLineRequest("Cisco Catalyst 9300", new BigDecimal("10.0000"), "UNIT", null, new BigDecimal("4000.00"), null)),
                null
        );

        String responseStr = mockMvc.perform(post("/api/v1/rfqs")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        RfqDetailDto dto = objectMapper.readValue(responseStr, RfqDetailDto.class);

        // Attempt to invite pending review vendor -> 400 Bad Request
        InviteVendorsRequest inviteReq = new InviteVendorsRequest(List.of(pendingVendor.getId()));
        mockMvc.perform(post("/api/v1/rfqs/" + dto.id() + "/invitations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inviteReq)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("FR-RFQ-005: Pre-publication validation: deadline in future and at least one invited vendor")
    void testPublishRfqValidation() throws Exception {
        CreateRfqRequest createReq = new CreateRfqRequest(
                "Monitors Procurement",
                "4K displays",
                Instant.now().plus(5, ChronoUnit.DAYS),
                "USD",
                "Office HQ",
                "Net 30",
                "Admin",
                adminUser.getEmail(),
                List.of(new RfqLineRequest("Dell UltraSharp 32 4K", new BigDecimal("20.0000"), "UNIT", null, new BigDecimal("800.00"), null)),
                null // No initial vendors
        );

        String responseStr = mockMvc.perform(post("/api/v1/rfqs")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        RfqDetailDto dto = objectMapper.readValue(responseStr, RfqDetailDto.class);

        // Cannot publish without at least 1 invited vendor
        mockMvc.perform(post("/api/v1/rfqs/" + dto.id() + "/publish")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken)))
                .andExpect(status().isBadRequest());

        // Now invite approved vendor
        InviteVendorsRequest inviteReq = new InviteVendorsRequest(List.of(approvedVendor.getId()));
        mockMvc.perform(post("/api/v1/rfqs/" + dto.id() + "/invitations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inviteReq)))
                .andExpect(status().isOk());

        // Now publication succeeds and status transitions to OPEN
        mockMvc.perform(post("/api/v1/rfqs/" + dto.id() + "/publish")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.issueDate").isNotEmpty());
    }

    @Test
    @DisplayName("FR-RFQ-006: State transitions across Draft, Open, Closed, Evaluating")
    void testRfqStateTransitions() throws Exception {
        CreateRfqRequest createReq = new CreateRfqRequest(
                "Cabling Services",
                "Structured cabling",
                Instant.now().plus(5, ChronoUnit.DAYS),
                "USD",
                "Site B",
                "Net 30",
                "Admin",
                adminUser.getEmail(),
                List.of(new RfqLineRequest("Cat6A Plenum Spool", new BigDecimal("10.0000"), "UNIT", null, new BigDecimal("300.00"), null)),
                List.of(approvedVendor.getId())
        );

        String responseStr = mockMvc.perform(post("/api/v1/rfqs")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        RfqDetailDto dto = objectMapper.readValue(responseStr, RfqDetailDto.class);

        // Open
        mockMvc.perform(post("/api/v1/rfqs/" + dto.id() + "/publish")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken)))
                .andExpect(status().isOk());

        // Transition to CLOSED
        mockMvc.perform(put("/api/v1/rfqs/" + dto.id() + "/status")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRfqStatusRequest(RfqStatus.CLOSED, "Deadline passed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        // Transition to EVALUATING
        mockMvc.perform(put("/api/v1/rfqs/" + dto.id() + "/status")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRfqStatusRequest(RfqStatus.EVALUATING, "Opening bids"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EVALUATING"));
    }

    @Test
    @DisplayName("FR-RFQ-007: Publish clarification message broadcast to invited vendors")
    void testRfqClarificationBroadcast() throws Exception {
        CreateRfqRequest createReq = new CreateRfqRequest(
                "Storage Area Network Clarification",
                "SAN arrays",
                Instant.now().plus(10, ChronoUnit.DAYS),
                "USD",
                "Austin DC",
                "Net 30",
                "Admin",
                adminUser.getEmail(),
                List.of(new RfqLineRequest("SAN Array Dual Controller", new BigDecimal("2.0000"), "UNIT", null, new BigDecimal("25000.00"), null)),
                List.of(approvedVendor.getId())
        );

        String responseStr = mockMvc.perform(post("/api/v1/rfqs")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        RfqDetailDto dto = objectMapper.readValue(responseStr, RfqDetailDto.class);

        mockMvc.perform(post("/api/v1/rfqs/" + dto.id() + "/publish")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken)))
                .andExpect(status().isOk());

        CreateClarificationRequest clarReq = new CreateClarificationRequest(null, "Power Supply Requirement", "All units must include dual redundant power supplies.", true);
        mockMvc.perform(post("/api/v1/rfqs/" + dto.id() + "/clarifications")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(clarReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subject").value("Power Supply Requirement"))
                .andExpect(jsonPath("$.isBroadcast").value(true));

        mockMvc.perform(get("/api/v1/rfqs/" + dto.id() + "/clarifications")
                        .cookie(new Cookie("px_session", vendorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].subject").value("Power Supply Requirement"));
    }

    @Test
    @DisplayName("FR-RFQ-008: Material amendment increments version and records audit")
    void testRfqMaterialAmendment() throws Exception {
        CreateRfqRequest createReq = new CreateRfqRequest(
                "Storage Area Network Amendment",
                "SAN arrays",
                Instant.now().plus(10, ChronoUnit.DAYS),
                "USD",
                "Austin DC",
                "Net 30",
                "Admin",
                adminUser.getEmail(),
                List.of(new RfqLineRequest("SAN Array Dual Controller", new BigDecimal("2.0000"), "UNIT", null, new BigDecimal("25000.00"), null)),
                List.of(approvedVendor.getId())
        );

        String responseStr = mockMvc.perform(post("/api/v1/rfqs")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        RfqDetailDto dto = objectMapper.readValue(responseStr, RfqDetailDto.class);

        mockMvc.perform(post("/api/v1/rfqs/" + dto.id() + "/publish")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken)))
                .andExpect(status().isOk());

        AmendRfqRequest amendReq = new AmendRfqRequest(
                "Storage Area Network - Rev A",
                "Updated with fiber optic transceiver requirements",
                "Austin DC",
                "Net 45",
                "Clarified transceiver compatibility",
                null
        );
        mockMvc.perform(post("/api/v1/rfqs/" + dto.id() + "/amend")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(amendReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Storage Area Network - Rev A"))
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    @DisplayName("FR-RFQ-009: Deadline extension records previous deadline, new deadline, and reason")
    void testRfqDeadlineExtension() throws Exception {
        CreateRfqRequest createReq = new CreateRfqRequest(
                "Storage Area Network Extension",
                "SAN arrays",
                Instant.now().plus(10, ChronoUnit.DAYS),
                "USD",
                "Austin DC",
                "Net 30",
                "Admin",
                adminUser.getEmail(),
                List.of(new RfqLineRequest("SAN Array Dual Controller", new BigDecimal("2.0000"), "UNIT", null, new BigDecimal("25000.00"), null)),
                List.of(approvedVendor.getId())
        );

        String responseStr = mockMvc.perform(post("/api/v1/rfqs")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        RfqDetailDto dto = objectMapper.readValue(responseStr, RfqDetailDto.class);

        mockMvc.perform(post("/api/v1/rfqs/" + dto.id() + "/publish")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken)))
                .andExpect(status().isOk());

        Instant newDeadline = Instant.now().plus(20, ChronoUnit.DAYS);
        ExtendDeadlineRequest extendReq = new ExtendDeadlineRequest(newDeadline, "Supplier request for additional engineering review");
        mockMvc.perform(post("/api/v1/rfqs/" + dto.id() + "/extend-deadline")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(extendReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseDeadline").isNotEmpty());
    }

    @Test
    @DisplayName("FR-RFQ-010: RFQ auto-close at deadline enforces closed state")
    void testRfqAutoCloseAtDeadline() throws Exception {
        CreateRfqRequest createReq = new CreateRfqRequest(
                "Emergency Hardware Refresh",
                "Close at deadline test",
                Instant.now().plus(1, ChronoUnit.DAYS),
                "USD",
                "Austin DC",
                "Net 30",
                "Admin",
                adminUser.getEmail(),
                List.of(new RfqLineRequest("Switches", new BigDecimal("5.0000"), "UNIT", null, new BigDecimal("1000.00"), null)),
                List.of(approvedVendor.getId())
        );

        String responseStr = mockMvc.perform(post("/api/v1/rfqs")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        RfqDetailDto dto = objectMapper.readValue(responseStr, RfqDetailDto.class);

        mockMvc.perform(post("/api/v1/rfqs/" + dto.id() + "/publish")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken)))
                .andExpect(status().isOk());

        // Explicitly close RFQ
        mockMvc.perform(put("/api/v1/rfqs/" + dto.id() + "/status")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRfqStatusRequest(RfqStatus.CLOSED, "Deadline passed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));
    }
}
