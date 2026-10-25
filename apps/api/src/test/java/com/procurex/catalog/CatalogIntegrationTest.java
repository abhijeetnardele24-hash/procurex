package com.procurex.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.audit.domain.AuditEvent;
import com.procurex.audit.repository.AuditEventRepository;
import com.procurex.catalog.domain.Category;
import com.procurex.catalog.domain.UnitOfMeasure;
import com.procurex.catalog.repository.CatalogItemRepository;
import com.procurex.catalog.repository.CategoryRepository;
import com.procurex.catalog.repository.UnitOfMeasureRepository;
import com.procurex.catalog.repository.VendorCategoryRepository;
import com.procurex.catalog.service.CatalogService;
import com.procurex.common.context.TenantContext;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.vendor.domain.Vendor;
import com.procurex.vendor.repository.VendorRepository;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class CatalogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSessionRepository sessionRepository;

    @Autowired
    private PasswordService passwordService;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UnitOfMeasureRepository unitOfMeasureRepository;

    @Autowired
    private CatalogItemRepository catalogItemRepository;

    @Autowired
    private VendorCategoryRepository vendorCategoryRepository;

    @Autowired
    private VendorRepository vendorRepository;

    @Autowired
    private AuditEventRepository auditEventRepository;

    @Autowired
    private CatalogService catalogService;

    private Organization organization;
    private User adminUser;
    private String sessionToken;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        organization = organizationRepository.save(new Organization("CAT-" + suffix, "Catalog Test Org " + suffix, "USD"));

        adminUser = new User(organization.getId(), "catadmin." + suffix + "@acme.com", passwordService.hashPassword("AdminPass123!@#"), "Cat", "Admin");
        adminUser.setRoles(Set.of(Role.ADMINISTRATOR));
        adminUser.setStatus("ACTIVE");
        adminUser = userRepository.save(adminUser);

        sessionToken = UUID.randomUUID().toString();
        sessionRepository.save(new UserSession(sessionToken, adminUser.getId(), organization.getId(), "127.0.0.1", "Mozilla", Instant.now().plus(30, ChronoUnit.MINUTES)));
    }

    @Test
    void testCategoryHierarchyAndPathGeneration() throws Exception {
        // FR-CAT-001: Create parent category
        String parentJson = """
                {
                    "code": "IT",
                    "name": "Information Technology",
                    "description": "IT hardware, software and services"
                }
                """;

        String parentResp = mockMvc.perform(post("/api/v1/categories")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(parentJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("IT"))
                .andExpect(jsonPath("$.path").value("/IT"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString();

        JsonNode parentNode = objectMapper.readTree(parentResp);
        UUID parentId = UUID.fromString(parentNode.get("id").asText());

        // Create child category
        String childJson = String.format("""
                {
                    "parentId": "%s",
                    "code": "HARDWARE",
                    "name": "Computer Hardware",
                    "description": "Desktops, laptops, monitors"
                }
                """, parentId);

        mockMvc.perform(post("/api/v1/categories")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(childJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("HARDWARE"))
                .andExpect(jsonPath("$.path").value("/IT/HARDWARE"))
                .andExpect(jsonPath("$.parentId").value(parentId.toString()));
    }

    @Test
    void testCategorySoftDeactivationAndDeletionRestriction() throws Exception {
        // FR-CAT-002 & FR-ADM-003: Setup parent and child
        Category parent = categoryRepository.save(new Category(organization.getId(), null, "FAC_" + UUID.randomUUID().toString().substring(0, 4), "Facilities", "Office maintenance", "/FAC"));
        Category child = categoryRepository.save(new Category(organization.getId(), parent.getId(), "HVAC_" + UUID.randomUUID().toString().substring(0, 4), "HVAC", "Cooling & Heating", "/FAC/HVAC"));

        // Attempt to delete parent should be rejected because child references it (FR-ADM-003)
        mockMvc.perform(delete("/api/v1/categories/" + parent.getId())
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", organization.getId().toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Cannot delete category with subcategories; deactivate it instead"));

        // Soft-deactivation to INACTIVE succeeds
        String statusUpdateJson = """
                {
                    "status": "INACTIVE"
                }
                """;

        mockMvc.perform(put("/api/v1/categories/" + parent.getId() + "/status")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusUpdateJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        // Verify inactive category is excluded when activeOnly=true
        mockMvc.perform(get("/api/v1/categories?activeOnly=true")
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", organization.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + parent.getId().toString() + "')]").doesNotExist());
    }

    @Test
    void testUnitOfMeasureAndQuantityValidation() throws Exception {
        // FR-CAT-003: Create UOM EA (allow_fractions = false)
        String eaCode = ("EA_" + UUID.randomUUID().toString().substring(0, 4)).toUpperCase();
        String eaJson = String.format("""
                {
                    "code": "%s",
                    "name": "Each",
                    "description": "Discrete single item",
                    "allowFractions": false
                }
                """, eaCode);

        String eaResp = mockMvc.perform(post("/api/v1/units-of-measure")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eaJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.allowFractions").value(false))
                .andReturn().getResponse().getContentAsString();

        UUID eaId = UUID.fromString(objectMapper.readTree(eaResp).get("id").asText());

        // Create UOM KG (allow_fractions = true)
        String kgCode = ("KG_" + UUID.randomUUID().toString().substring(0, 4)).toUpperCase();
        String kgJson = String.format("""
                {
                    "code": "%s",
                    "name": "Kilogram",
                    "description": "Mass in kg",
                    "allowFractions": true
                }
                """, kgCode);

        String kgResp = mockMvc.perform(post("/api/v1/units-of-measure")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(kgJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.allowFractions").value(true))
                .andReturn().getResponse().getContentAsString();

        UUID kgId = UUID.fromString(objectMapper.readTree(kgResp).get("id").asText());

        // Validate quantity validation through service
        TenantContext.setCurrentTenant(organization.getId());
        try {
            // Whole number for EA succeeds
            catalogService.validateQuantity(eaId, new BigDecimal("5.00"));

            // Fractional for EA throws bad request exception
            assertThatThrownBy(() -> catalogService.validateQuantity(eaId, new BigDecimal("5.25")))
                    .isInstanceOf(com.procurex.common.error.ApiException.class)
                    .hasMessageContaining("requires whole-number quantities");

            // Fractional for KG succeeds
            catalogService.validateQuantity(kgId, new BigDecimal("5.25"));
        } finally {
            TenantContext.clear();
        }
    }

    @Test
    void testCatalogItemCreationAndLookup() throws Exception {
        // FR-CAT-004: Create category and UOM first
        Category cat = categoryRepository.save(new Category(organization.getId(), null, "LAPTOPS_" + UUID.randomUUID().toString().substring(0, 4), "Laptops", "Laptop devices", "/LAPTOPS"));
        UnitOfMeasure uom = unitOfMeasureRepository.save(new UnitOfMeasure(organization.getId(), "UNIT_" + UUID.randomUUID().toString().substring(0, 4), "Unit", "Piece", false));

        String sku = ("SKU-PRO-" + UUID.randomUUID().toString().substring(0, 6)).toUpperCase();
        String itemJson = String.format("""
                {
                    "categoryId": "%s",
                    "uomId": "%s",
                    "sku": "%s",
                    "name": "ProcureX Developer Workstation 16",
                    "description": "High performance 64GB RAM workstation",
                    "estimatedPrice": 2499.00,
                    "currency": "USD",
                    "specifications": {
                        "ram": "64GB",
                        "storage": "2TB NVMe SSD",
                        "cpu": "16-core"
                    }
                }
                """, cat.getId(), uom.getId(), sku);

        mockMvc.perform(post("/api/v1/catalog-items")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(itemJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value(sku))
                .andExpect(jsonPath("$.name").value("ProcureX Developer Workstation 16"))
                .andExpect(jsonPath("$.estimatedPrice").value(2499.00))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.specifications.ram").value("64GB"));

        // Lookup by category
        mockMvc.perform(get("/api/v1/catalog-items?categoryId=" + cat.getId())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", organization.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sku").value(sku));

        // FR-ADM-003: Attempting to delete category referenced by this catalog item must be rejected
        mockMvc.perform(delete("/api/v1/categories/" + cat.getId())
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", organization.getId().toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Cannot delete category referenced by catalog items; deactivate it instead"));
    }

    @Test
    void testVendorCategoryAssignmentAndReview() throws Exception {
        // FR-CAT-005: Setup vendor and category
        String vSuffix = UUID.randomUUID().toString().substring(0, 6);
        Vendor vendor = vendorRepository.save(new Vendor(organization.getId(), "VEN-" + vSuffix, "Acme Supplies Ltd", "Acme Supplies Limited", "TAX-" + vSuffix, "Alice", "supplies@acme.com"));
        Category cat = categoryRepository.save(new Category(organization.getId(), null, "SUPPLIES_" + UUID.randomUUID().toString().substring(0, 4), "Office Supplies", "Stationery", "/SUP"));

        // 1. Assign category to vendor (PENDING_REVIEW)
        String assignJson = String.format("""
                {
                    "categoryId": "%s"
                }
                """, cat.getId());

        mockMvc.perform(post("/api/v1/vendors/" + vendor.getId() + "/categories")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.categoryCode").value(cat.getCode()));

        // 2. Staff review and approve category assignment
        String reviewJson = """
                {
                    "status": "APPROVED",
                    "comment": "Verified supplier meets qualifications for office supplies"
                }
                """;

        mockMvc.perform(put("/api/v1/vendors/" + vendor.getId() + "/categories/" + cat.getId() + "/review")
                        .with(csrf())
                        .cookie(new Cookie("px_session", sessionToken))
                        .header("X-Organization-Id", organization.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.reviewComment").value("Verified supplier meets qualifications for office supplies"));

        // Verify audit event
        List<AuditEvent> events = auditEventRepository.findByEventTypeOrderByServerTimestampDesc("VENDOR_CATEGORY_REVIEWED");
        assertThat(events).anyMatch(e -> "SUCCESS".equals(e.getOutcome()) && e.getChangePayload() != null && e.getChangePayload().contains("APPROVED"));
    }
}
