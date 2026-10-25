package com.procurex.requisition;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.procurex.requisition.domain.RequisitionVersion;
import com.procurex.requisition.repository.RequisitionRepository;
import com.procurex.requisition.repository.RequisitionVersionRepository;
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
public class RequisitionLifecycleIntegrationTest {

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
    private RequisitionVersionRepository versionRepository;

    @Autowired
    private AuditEventRepository auditEventRepository;

    private Organization testOrg;
    private Department testDept;
    private Location testLoc;
    private Category testCategory;
    private UnitOfMeasure uomEach;
    private UnitOfMeasure uomKg;
    private User requester;
    private User manager;
    private String requesterSessionToken;
    private String managerSessionToken;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        testOrg = organizationRepository.save(new Organization("REQ-ORG-" + suffix, "Requisition Corp " + suffix, "USD"));

        NumberingSequence seq = new NumberingSequence(testOrg.getId(), "REQUISITION", "REQ-");
        seq.setPaddingZeros(5);
        numberingSequenceRepository.save(seq);

        testDept = departmentRepository.save(new Department(testOrg.getId(), "ENG", "Engineering"));
        testLoc = locationRepository.save(new Location(testOrg.getId(), "HQ", "Main Headquarters"));

        testCategory = categoryRepository.save(new Category(testOrg.getId(), null, "HARDWARE_" + suffix.toUpperCase(), "Hardware", "IT Hardware", "/HARDWARE"));
        uomEach = unitOfMeasureRepository.save(new UnitOfMeasure(testOrg.getId(), "EA_" + suffix.toUpperCase(), "Each", "Single", false));
        uomKg = unitOfMeasureRepository.save(new UnitOfMeasure(testOrg.getId(), "KG_" + suffix.toUpperCase(), "Kilogram", "Weight", true));

        // Create requester
        requester = new User(testOrg.getId(), "req." + suffix + "@acme.com", passwordService.hashPassword("ReqPass123!@#"), "Rachel", "Requester");
        requester.setRoles(Set.of(Role.REQUESTER));
        requester.setStatus("ACTIVE");
        requester = userRepository.save(requester);

        requesterSessionToken = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(requesterSessionToken, requester.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(30, ChronoUnit.MINUTES)));

        // Create procurement manager
        manager = new User(testOrg.getId(), "mgr." + suffix + "@acme.com", passwordService.hashPassword("MgrPass123!@#"), "Manny", "Manager");
        manager.setRoles(Set.of(Role.PROCUREMENT_MANAGER));
        manager.setStatus("ACTIVE");
        manager = userRepository.save(manager);

        managerSessionToken = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(managerSessionToken, manager.getId(), testOrg.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(30, ChronoUnit.MINUTES)));
    }

    @Test
    @DisplayName("FR-REQ-001, FR-REQ-002, FR-REQ-003, FR-REQ-004, FR-REQ-011: Create draft requisition with fixed-precision totals")
    void testCreateDraftRequisitionWithCalculations() throws Exception {
        String reqJson = String.format("""
                {
                    "title": "Engineering Laptops Q4",
                    "departmentId": "%s",
                    "locationId": "%s",
                    "requiredByDate": "%s",
                    "justification": "Annual hardware refresh for new engineers",
                    "currency": "USD",
                    "lines": [
                        {
                            "lineNumber": 1,
                            "categoryId": "%s",
                            "description": "Developer Laptop 16-inch 32GB RAM",
                            "quantity": 3.00,
                            "uomId": "%s",
                            "estimatedUnitPrice": 1999.50,
                            "specifications": {"ram": "32GB", "screen": "16-inch"}
                        },
                        {
                            "lineNumber": 2,
                            "categoryId": "%s",
                            "description": "Raw Material Batch",
                            "quantity": 10.50,
                            "uomId": "%s",
                            "estimatedUnitPrice": 50.25,
                            "specifications": {"grade": "Industrial"}
                        }
                    ]
                }
                """,
                testDept.getId(), testLoc.getId(), LocalDate.now().plusDays(14),
                testCategory.getId(), uomEach.getId(),
                testCategory.getId(), uomKg.getId());

        String resp = mockMvc.perform(post("/api/v1/requisitions")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reqJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.requisitionNumber").value("REQ-2026-00001"))
                .andExpect(jsonPath("$.lines[0].lineTotal").value(5998.50))
                .andExpect(jsonPath("$.lines[1].lineTotal").value(527.63))
                .andExpect(jsonPath("$.totalAmount").value(6526.13))
                .andReturn().getResponse().getContentAsString();

        JsonNode node = objectMapper.readTree(resp);
        UUID reqId = UUID.fromString(node.get("id").asText());

        // Verify lookup by ID
        mockMvc.perform(get("/api/v1/requisitions/" + reqId)
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Engineering Laptops Q4"))
                .andExpect(jsonPath("$.departmentName").value("Engineering"));
    }

    @Test
    @DisplayName("FR-REQ-004: Standalone calculate-totals endpoint")
    void testCalculateTotalsEndpoint() throws Exception {
        String calcJson = String.format("""
                {
                    "lines": [
                        {
                            "lineNumber": 1,
                            "categoryId": "%s",
                            "description": "Item A",
                            "quantity": 7.00,
                            "uomId": "%s",
                            "estimatedUnitPrice": 12.35
                        },
                        {
                            "lineNumber": 2,
                            "categoryId": "%s",
                            "description": "Item B",
                            "quantity": 3.25,
                            "uomId": "%s",
                            "estimatedUnitPrice": 100.00
                        }
                    ]
                }
                """, testCategory.getId(), uomEach.getId(), testCategory.getId(), uomKg.getId());

        mockMvc.perform(post("/api/v1/requisitions/calculate-totals")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(calcJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lineTotals[0].lineTotal").value(86.45))
                .andExpect(jsonPath("$.lineTotals[1].lineTotal").value(325.00))
                .andExpect(jsonPath("$.grandTotal").value(411.45));
    }

    @Test
    @DisplayName("FR-REQ-006: Edit draft requisition updates lines and totals")
    void testEditDraftRequisition() throws Exception {
        // Create draft first
        String reqJson = String.format("""
                {
                    "title": "Initial Draft",
                    "departmentId": "%s",
                    "locationId": "%s",
                    "requiredByDate": "%s",
                    "justification": "Initial justification",
                    "currency": "USD",
                    "lines": [
                        {
                            "lineNumber": 1,
                            "categoryId": "%s",
                            "description": "Mouse",
                            "quantity": 2.00,
                            "uomId": "%s",
                            "estimatedUnitPrice": 25.00
                        }
                    ]
                }
                """, testDept.getId(), testLoc.getId(), LocalDate.now().plusDays(10), testCategory.getId(), uomEach.getId());

        String createResp = mockMvc.perform(post("/api/v1/requisitions")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reqJson))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID reqId = UUID.fromString(objectMapper.readTree(createResp).get("id").asText());

        // Update draft with revised quantity
        String updateJson = String.format("""
                {
                    "title": "Updated Draft",
                    "departmentId": "%s",
                    "locationId": "%s",
                    "requiredByDate": "%s",
                    "justification": "Updated justification with more details",
                    "currency": "USD",
                    "lines": [
                        {
                            "lineNumber": 1,
                            "categoryId": "%s",
                            "description": "Ergonomic Mouse",
                            "quantity": 5.00,
                            "uomId": "%s",
                            "estimatedUnitPrice": 30.00
                        }
                    ]
                }
                """, testDept.getId(), testLoc.getId(), LocalDate.now().plusDays(12), testCategory.getId(), uomEach.getId());

        mockMvc.perform(put("/api/v1/requisitions/" + reqId)
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated Draft"))
                .andExpect(jsonPath("$.totalAmount").value(150.00))
                .andExpect(jsonPath("$.lines[0].description").value("Ergonomic Mouse"));
    }

    @Test
    @DisplayName("FR-REQ-007, FR-REQ-008: Validate, submit, create version snapshot, and prevent silent editing")
    void testSubmitRequisitionAndSnapshot() throws Exception {
        String reqJson = String.format("""
                {
                    "title": "Server Upgrades",
                    "departmentId": "%s",
                    "locationId": "%s",
                    "requiredByDate": "%s",
                    "justification": "Production database server capacity increase",
                    "currency": "USD",
                    "lines": [
                        {
                            "lineNumber": 1,
                            "categoryId": "%s",
                            "description": "Server RAM Module 64GB",
                            "quantity": 4.00,
                            "uomId": "%s",
                            "estimatedUnitPrice": 450.00
                        }
                    ]
                }
                """, testDept.getId(), testLoc.getId(), LocalDate.now().plusDays(20), testCategory.getId(), uomEach.getId());

        String createResp = mockMvc.perform(post("/api/v1/requisitions")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reqJson))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID reqId = UUID.fromString(objectMapper.readTree(createResp).get("id").asText());

        // 1. Explicit validation endpoint (FR-REQ-007)
        mockMvc.perform(post("/api/v1/requisitions/" + reqId + "/validate")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));

        // 2. Submit for approval (FR-REQ-008)
        mockMvc.perform(post("/api/v1/requisitions/" + reqId + "/submit")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.submissionDate").isNotEmpty());

        // 3. Verify version 1 snapshot is persisted (FR-REQ-008)
        List<RequisitionVersion> versions = versionRepository.findByOrgIdAndRequisitionIdOrderByVersionNumberDesc(testOrg.getId(), reqId);
        assertThat(versions).hasSize(1);
        assertThat(versions.get(0).getVersionNumber()).isEqualTo(1);
        assertThat(versions.get(0).getSnapshotData()).contains("Server RAM Module 64GB");

        // 4. Verify editing is blocked once submitted (prevent silent tampering)
        mockMvc.perform(put("/api/v1/requisitions/" + reqId)
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reqJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Only DRAFT or RETURNED requisitions can be edited. Current status: SUBMITTED"));
    }

    @Test
    @DisplayName("FR-REQ-009, FR-REQ-010: Return for correction with mandatory comment and cancellation rules")
    void testReturnForCorrectionAndCancellation() throws Exception {
        String reqJson = String.format("""
                {
                    "title": "Office Chairs",
                    "departmentId": "%s",
                    "locationId": "%s",
                    "requiredByDate": "%s",
                    "justification": "Replacement chairs",
                    "currency": "USD",
                    "lines": [
                        {
                            "lineNumber": 1,
                            "categoryId": "%s",
                            "description": "Ergonomic Task Chair",
                            "quantity": 2.00,
                            "uomId": "%s",
                            "estimatedUnitPrice": 250.00
                        }
                    ]
                }
                """, testDept.getId(), testLoc.getId(), LocalDate.now().plusDays(15), testCategory.getId(), uomEach.getId());

        String createResp = mockMvc.perform(post("/api/v1/requisitions")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reqJson))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID reqId = UUID.fromString(objectMapper.readTree(createResp).get("id").asText());

        // Submit
        mockMvc.perform(post("/api/v1/requisitions/" + reqId + "/submit")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk());

        // Return for correction (mandatory comment check)
        mockMvc.perform(post("/api/v1/requisitions/" + reqId + "/return")
                        .with(csrf())
                        .cookie(new Cookie("px_session", managerSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"\"}"))
                .andExpect(status().isBadRequest());

        // Valid return for correction (FR-REQ-009)
        mockMvc.perform(post("/api/v1/requisitions/" + reqId + "/return")
                        .with(csrf())
                        .cookie(new Cookie("px_session", managerSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"Please specify lumbar support model in the description\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED_FOR_CORRECTION"))
                .andExpect(jsonPath("$.returnComment").value("Please specify lumbar support model in the description"))
                .andExpect(jsonPath("$.version").value(2));

        // Requester cancels returned requisition (FR-REQ-010)
        mockMvc.perform(post("/api/v1/requisitions/" + reqId + "/cancel")
                        .with(csrf())
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"No longer needed for Q4 budget\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("No longer needed for Q4 budget"));
    }

    @Test
    @DisplayName("FR-REQ-012: Bounded search and filter requisitions")
    void testSearchAndFilterRequisitions() throws Exception {
        // Create 2 requisitions
        String req1 = String.format("""
                {
                    "title": "Hardware Alpha",
                    "departmentId": "%s",
                    "requiredByDate": "%s",
                    "justification": "Alpha project equipment",
                    "currency": "USD",
                    "lines": [
                        {
                            "lineNumber": 1,
                            "categoryId": "%s",
                            "description": "Item 1",
                            "quantity": 1.00,
                            "uomId": "%s",
                            "estimatedUnitPrice": 1000.00
                        }
                    ]
                }
                """, testDept.getId(), LocalDate.now().plusDays(10), testCategory.getId(), uomEach.getId());

        String req2 = String.format("""
                {
                    "title": "Hardware Beta",
                    "departmentId": "%s",
                    "requiredByDate": "%s",
                    "justification": "Beta project equipment",
                    "currency": "USD",
                    "lines": [
                        {
                            "lineNumber": 1,
                            "categoryId": "%s",
                            "description": "Item 2",
                            "quantity": 1.00,
                            "uomId": "%s",
                            "estimatedUnitPrice": 200.00
                        }
                    ]
                }
                """, testDept.getId(), LocalDate.now().plusDays(15), testCategory.getId(), uomEach.getId());

        mockMvc.perform(post("/api/v1/requisitions")
                .with(csrf())
                .cookie(new Cookie("px_session", requesterSessionToken))
                .header("X-Organization-Id", testOrg.getId().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(req1)).andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/requisitions")
                .with(csrf())
                .cookie(new Cookie("px_session", requesterSessionToken))
                .header("X-Organization-Id", testOrg.getId().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(req2)).andExpect(status().isCreated());

        // Search with amount filter (minAmount=500 should only return Hardware Alpha)
        mockMvc.perform(get("/api/v1/requisitions?minAmount=500.00")
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Hardware Alpha"))
                .andExpect(jsonPath("$.content[0].totalAmount").value(1000.00));

        // Search by status
        mockMvc.perform(get("/api/v1/requisitions?status=DRAFT")
                        .cookie(new Cookie("px_session", requesterSessionToken))
                        .header("X-Organization-Id", testOrg.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));
    }
}
