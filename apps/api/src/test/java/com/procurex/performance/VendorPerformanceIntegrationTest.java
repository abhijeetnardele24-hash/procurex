package com.procurex.performance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.identity.domain.UserSession;
import com.procurex.identity.repository.UserRepository;
import com.procurex.identity.repository.UserSessionRepository;
import com.procurex.identity.service.PasswordService;
import com.procurex.organization.domain.Department;
import com.procurex.organization.domain.Organization;
import com.procurex.organization.repository.DepartmentRepository;
import com.procurex.organization.repository.OrganizationRepository;
import com.procurex.performance.domain.RatingTier;
import com.procurex.performance.domain.VendorPerformanceReview;
import com.procurex.performance.dto.PerformanceDtos.*;
import com.procurex.performance.repository.VendorPerformanceReviewRepository;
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
public class VendorPerformanceIntegrationTest {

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
    private VendorRepository vendorRepository;

    @Autowired
    private VendorUserRepository vendorUserRepository;

    @Autowired
    private VendorPerformanceReviewRepository reviewRepository;

    @Autowired
    private PasswordService passwordService;

    private Organization org;
    private User adminUser;
    private User vendorUser;
    private Vendor vendor;
    private String adminSessionId;
    private String vendorSessionId;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        org = organizationRepository.save(new Organization("TENANT_" + suffix, "Org " + suffix, "USD"));

        Department dept = departmentRepository.save(new Department(org.getId(), "PROC_" + suffix, "Procurement"));

        adminUser = createUser("admin." + suffix + "@procurex.test", Set.of(Role.ADMINISTRATOR), org.getId(), dept.getId());
        adminSessionId = createSession(adminUser);

        vendor = createVendor("Apex Solutions " + suffix, "TAX-APX-" + suffix);
        vendorUser = createUser("vendor." + suffix + "@apex.com", Set.of(Role.VENDOR_USER), org.getId(), dept.getId());
        vendorUserRepository.save(new VendorUser(vendorUser.getId(), vendor.getId()));
        vendorSessionId = createSession(vendorUser);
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
    @DisplayName("FR-PERF-001: Authorized users shall create a vendor performance review for a completed or defined review period")
    void testCreateVendorPerformanceReview() throws Exception {
        CreateReviewRequest req = new CreateReviewRequest(
                vendor.getId(),
                "2026-Q1",
                new BigDecimal("90.00"),
                new BigDecimal("95.00"),
                new BigDecimal("85.00"),
                new BigDecimal("90.00"),
                new BigDecimal("100.00"),
                "Confidential: supplier demonstrated exceptional responsiveness",
                "Keep up the high quality standards and on-time shipment discipline"
        );

        mockMvc.perform(post("/api/v1/vendor-performance-reviews")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendorId").value(vendor.getId().toString()))
                .andExpect(jsonPath("$.reviewPeriod").value("2026-Q1"))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    @DisplayName("FR-PERF-002: The review shall support configurable criteria such as quality, delivery, responsiveness, compliance, and commercial performance")
    void testConfigurableReviewCriteria() throws Exception {
        CreateReviewRequest req = new CreateReviewRequest(
                vendor.getId(),
                "2026-Q2",
                new BigDecimal("88.00"),
                new BigDecimal("92.00"),
                new BigDecimal("84.00"),
                new BigDecimal("86.00"),
                new BigDecimal("96.00"),
                "Internal evaluation notes",
                "Vendor operational feedback"
        );

        mockMvc.perform(post("/api/v1/vendors/" + vendor.getId() + "/reviews")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.timelinessScore").value(88.00))
                .andExpect(jsonPath("$.qualityScore").value(92.00))
                .andExpect(jsonPath("$.commercialScore").value(84.00))
                .andExpect(jsonPath("$.supportScore").value(86.00))
                .andExpect(jsonPath("$.complianceScore").value(96.00));
    }

    @Test
    @DisplayName("FR-PERF-003: The system shall calculate a weighted score and retain component scores and comments")
    void testWeightedScoreCalculation() throws Exception {
        // Timeliness 90 (x0.25=22.5), Quality 95 (x0.25=23.75), Commercial 85 (x0.20=17), Support 90 (x0.15=13.5), Compliance 100 (x0.15=15)
        // Composite = 22.5 + 23.75 + 17 + 13.5 + 15 = 91.75 -> Rating Tier: EXEMPLARY
        CalculateReviewScoreRequest calcReq = new CalculateReviewScoreRequest(
                new BigDecimal("90.00"),
                new BigDecimal("95.00"),
                new BigDecimal("85.00"),
                new BigDecimal("90.00"),
                new BigDecimal("100.00")
        );

        mockMvc.perform(post("/api/v1/vendor-performance-reviews/calculate")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(calcReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overallScore").value(91.75))
                .andExpect(jsonPath("$.ratingTier").value("EXEMPLARY"));
    }

    @Test
    @DisplayName("FR-PERF-004: Published performance reviews shall be read-only except through a controlled correction process")
    void testPublishedReviewImmutability() throws Exception {
        CreateReviewRequest req = new CreateReviewRequest(
                vendor.getId(),
                "2026-H1",
                new BigDecimal("80.00"),
                new BigDecimal("80.00"),
                new BigDecimal("80.00"),
                new BigDecimal("80.00"),
                new BigDecimal("80.00"),
                "Internal notes",
                "Vendor feedback"
        );

        String createStr = mockMvc.perform(post("/api/v1/vendor-performance-reviews")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        VendorPerformanceReviewResponse created = objectMapper.readValue(createStr, VendorPerformanceReviewResponse.class);

        // Publish review
        mockMvc.perform(post("/api/v1/vendor-performance-reviews/" + created.id() + "/publish")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty());

        // Attempting to publish again -> 400 Bad Request (immutable)
        mockMvc.perform(post("/api/v1/vendor-performance-reviews/" + created.id() + "/publish")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("FR-PERF-005: The system shall present vendor score trends to authorized internal users")
    void testVendorPerformanceTrends() throws Exception {
        // Create 2 reviews
        VendorPerformanceReview r1 = new VendorPerformanceReview(org.getId(), vendor, "2025-Q3", adminUser);
        r1.setTimelinessScore(new BigDecimal("80.00"));
        r1.setQualityScore(new BigDecimal("80.00"));
        r1.setCommercialScore(new BigDecimal("80.00"));
        r1.setSupportScore(new BigDecimal("80.00"));
        r1.setComplianceScore(new BigDecimal("80.00"));
        r1.recalculateOverallScore();
        r1.setStatus("PUBLISHED");
        reviewRepository.save(r1);

        VendorPerformanceReview r2 = new VendorPerformanceReview(org.getId(), vendor, "2025-Q4", adminUser);
        r2.setTimelinessScore(new BigDecimal("90.00"));
        r2.setQualityScore(new BigDecimal("90.00"));
        r2.setCommercialScore(new BigDecimal("90.00"));
        r2.setSupportScore(new BigDecimal("90.00"));
        r2.setComplianceScore(new BigDecimal("90.00"));
        r2.recalculateOverallScore();
        r2.setStatus("PUBLISHED");
        reviewRepository.save(r2);

        // Average = (80 + 90) / 2 = 85.00
        mockMvc.perform(get("/api/v1/vendors/" + vendor.getId() + "/performance-trends")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReviewsCount").value(2))
                .andExpect(jsonPath("$.averageOverallScore").value(85.00));

        // Negative test: Another vendor cannot view these trends
        String otherSuffix = UUID.randomUUID().toString().substring(0, 8);
        Vendor otherVendor = createVendor("Competitor " + otherSuffix, "TAX-COMP-" + otherSuffix);
        User competitorVendorUser = createUser("competitor." + otherSuffix + "@test.com", Set.of(Role.VENDOR_USER), org.getId(), null);
        vendorUserRepository.save(new VendorUser(competitorVendorUser.getId(), otherVendor.getId()));
        String competitorSessionId = createSession(competitorVendorUser);

        mockMvc.perform(get("/api/v1/vendors/" + vendor.getId() + "/performance-trends")
                        .cookie(new Cookie("px_session", competitorSessionId)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("FR-PERF-006: Vendor users may view only the review information explicitly released to them")
    void testVendorReleasedReviewVisibility() throws Exception {
        VendorPerformanceReview r = new VendorPerformanceReview(org.getId(), vendor, "2026-Q1", adminUser);
        r.setTimelinessScore(new BigDecimal("92.00"));
        r.setQualityScore(new BigDecimal("94.00"));
        r.setCommercialScore(new BigDecimal("88.00"));
        r.setSupportScore(new BigDecimal("90.00"));
        r.setComplianceScore(new BigDecimal("95.00"));
        r.recalculateOverallScore();
        r.setInternalNotes("SECRET_INTERNAL_RISK_NOTE: Watch out for upcoming contract renegotiation");
        r.setVendorFeedback("Excellent supplier performance across all quarters");
        r.setStatus("PUBLISHED");
        reviewRepository.save(r);

        // Vendor accesses their own scorecards via /api/v1/vendors/me/performance
        String responseStr = mockMvc.perform(get("/api/v1/vendors/me/performance")
                        .cookie(new Cookie("px_session", vendorSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].vendorFeedback").value("Excellent supplier performance across all quarters"))
                .andReturn().getResponse().getContentAsString();

        // Ensure internal notes are strictly not leaked
        assertThat(responseStr).doesNotContain("SECRET_INTERNAL_RISK_NOTE");
    }
}
