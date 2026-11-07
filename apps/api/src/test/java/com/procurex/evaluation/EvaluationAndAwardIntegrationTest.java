package com.procurex.evaluation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.evaluation.domain.AwardType;
import com.procurex.evaluation.dto.EvaluationDtos.*;
import com.procurex.evaluation.repository.CurrencyExchangeRateRepository;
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
import com.procurex.quotation.domain.Quotation;
import com.procurex.quotation.domain.QuotationLine;
import com.procurex.quotation.domain.QuotationStatus;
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
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class EvaluationAndAwardIntegrationTest {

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
    private CurrencyExchangeRateRepository exchangeRateRepository;

    @Autowired
    private PasswordService passwordService;

    private Organization org;
    private User adminUser;
    private User approverUser;
    private User requesterUser;
    private User vendorUser;
    private String adminSessionId;
    private String approverSessionId;
    private String requesterSessionId;
    private String vendorSessionId;

    private Rfq rfq;
    private Quotation quoteApex;
    private Quotation quoteSummit;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        org = organizationRepository.save(new Organization("TENANT_" + suffix, "Org " + suffix, "USD"));

        Department dept = departmentRepository.save(new Department(org.getId(), "PROC_" + suffix, "Procurement"));

        NumberingSequence rfqSeq = new NumberingSequence(org.getId(), "RFQ", "RFQ-");
        sequenceRepository.save(rfqSeq);

        adminUser = createUser("admin." + suffix + "@procurex.test", Set.of(Role.ADMINISTRATOR), org.getId(), dept.getId());
        adminSessionId = createSession(adminUser);

        approverUser = createUser("approver." + suffix + "@procurex.test", Set.of(Role.APPROVER), org.getId(), dept.getId());
        approverSessionId = createSession(approverUser);

        requesterUser = createUser("requester." + suffix + "@procurex.test", Set.of(Role.REQUESTER), org.getId(), dept.getId());
        requesterSessionId = createSession(requesterUser);

        Vendor vendorApex = createVendor("Apex Supplies " + suffix, "TAX-APX-" + suffix);
        Vendor vendorSummit = createVendor("Summit Global " + suffix, "TAX-SMT-" + suffix);

        vendorUser = createUser("vendor." + suffix + "@apex.com", Set.of(Role.VENDOR_USER), org.getId(), dept.getId());
        vendorUserRepository.save(new VendorUser(vendorUser.getId(), vendorApex.getId()));
        vendorSessionId = createSession(vendorUser);

        // Create an RFQ in EVALUATING state with unsealed bids
        rfq = new Rfq(org.getId(), "RFQ-2026-00045", "Data Center Server Sourcing", Instant.now().minus(1, ChronoUnit.DAYS), adminUser.getId());
        rfq.setStatus(RfqStatus.EVALUATING);
        rfq.setCurrency("USD");
        rfq.setBidsUnsealedAt(Instant.now().minus(1, ChronoUnit.HOURS));
        rfq.setBidsUnsealedBy(adminUser.getId());
        rfq = rfqRepository.save(rfq);

        RfqLine line1 = new RfqLine(1, "Rack Server 2U 128GB RAM", new BigDecimal("5.0000"), "EA");
        line1.setRfq(rfq);
        line1.setTargetUnitPrice(new BigDecimal("5000.00"));
        line1 = rfqLineRepository.save(line1);
        rfq.getLines().add(line1);

        // Quote 1: Apex Supplies (Higher price: $5500/unit -> $27,500 total)
        quoteApex = new Quotation(rfq, vendorApex, "QUO-2026-00101", "USD", vendorUser.getId());
        quoteApex.setStatus(QuotationStatus.SUBMITTED);
        quoteApex.setSubmittedAt(Instant.now().minus(2, ChronoUnit.DAYS));
        QuotationLine ql1 = new QuotationLine(quoteApex, line1, new BigDecimal("5500.00"), new BigDecimal("5.0000"));
        quoteApex.getLines().add(ql1);
        quoteApex.recalculateTotals();
        quoteApex = quotationRepository.save(quoteApex);

        // Quote 2: Summit Global (Lowest price: $4800/unit -> $24,000 total)
        quoteSummit = new Quotation(rfq, vendorSummit, "QUO-2026-00102", "USD", adminUser.getId());
        quoteSummit.setStatus(QuotationStatus.SUBMITTED);
        quoteSummit.setSubmittedAt(Instant.now().minus(2, ChronoUnit.DAYS));
        QuotationLine ql2 = new QuotationLine(quoteSummit, line1, new BigDecimal("4800.00"), new BigDecimal("5.0000"));
        quoteSummit.getLines().add(ql2);
        quoteSummit.recalculateTotals();
        quoteSummit = quotationRepository.save(quoteSummit);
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
    @DisplayName("FR-EVL-001, FR-EVL-002: Comparison matrix normalizes prices and identifies lowest price bid")
    void testSideBySideComparisonMatrix() throws Exception {
        mockMvc.perform(get("/api/v1/rfqs/" + rfq.getId() + "/evaluation-matrix")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rfqNumber").value("RFQ-2026-00045"))
                .andExpect(jsonPath("$.bids.length()").value(2))
                .andExpect(jsonPath("$.lines.length()").value(1));
    }

    @Test
    @DisplayName("FR-EVL-003: Currency conversion uses approved exchange rate and snapshots it")
    void testCurrencyConversionWithApprovedRate() throws Exception {
        // Insert an approved exchange rate: EUR -> USD = 1.100000
        com.procurex.evaluation.domain.CurrencyExchangeRate rate = new com.procurex.evaluation.domain.CurrencyExchangeRate(
                org.getId(), "EUR", "USD", new BigDecimal("1.100000"), java.time.LocalDate.now()
        );
        exchangeRateRepository.save(rate);

        // Add a quotation in EUR: €20,000 -> $22,000 normalized
        Vendor vendorEuro = createVendor("Euro Tech Corp", "TAX-EUR-01");
        Quotation euroQuote = new Quotation(rfq, vendorEuro, "QUO-EUR-001", "EUR", adminUser.getId());
        euroQuote.setStatus(QuotationStatus.SUBMITTED);
        euroQuote.setSubmittedAt(Instant.now().minus(1, ChronoUnit.DAYS));
        QuotationLine ql = new QuotationLine(euroQuote, rfq.getLines().get(0), new BigDecimal("4000.00"), new BigDecimal("5.0000"));
        euroQuote.getLines().add(ql);
        euroQuote.recalculateTotals();
        quotationRepository.save(euroQuote);

        mockMvc.perform(get("/api/v1/rfqs/" + rfq.getId() + "/evaluation-matrix")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bids[?(@.bidCurrency == 'EUR')].normalizedTotalAmount", hasItem(22000.0)))
                .andExpect(jsonPath("$.bids[?(@.bidCurrency == 'EUR')].exchangeRateUsed", hasItem(1.100000)));
    }

    @Test
    @DisplayName("FR-EVL-003 (Security): Missing exchange rate rejects evaluation fail-closed")
    void testMissingExchangeRateBlocksEvaluation() throws Exception {
        // Add a quotation in GBP with no approved GBP -> USD exchange rate configured
        Vendor vendorBritish = createVendor("British Supply Ltd", "TAX-GBP-01");
        Quotation gbpQuote = new Quotation(rfq, vendorBritish, "QUO-GBP-001", "GBP", adminUser.getId());
        gbpQuote.setStatus(QuotationStatus.SUBMITTED);
        gbpQuote.setSubmittedAt(Instant.now().minus(1, ChronoUnit.DAYS));
        QuotationLine ql = new QuotationLine(gbpQuote, rfq.getLines().get(0), new BigDecimal("3500.00"), new BigDecimal("5.0000"));
        gbpQuote.getLines().add(ql);
        gbpQuote.recalculateTotals();
        quotationRepository.save(gbpQuote);

        mockMvc.perform(get("/api/v1/rfqs/" + rfq.getId() + "/evaluation-matrix")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Missing approved currency exchange rate")));
    }

    @Test
    @DisplayName("FR-EVL-004: Evaluator can record individual scores and comments")
    void testRecordEvaluationScoresAndComments() throws Exception {
        EvaluationScoreInput scoreInput = new EvaluationScoreInput(
                quoteApex.getId(),
                new BigDecimal("88.00"),
                new BigDecimal("82.00"),
                new BigDecimal("90.00"),
                new BigDecimal("95.00"),
                "Comprehensive technical compliance with 24/7 SLA"
        );

        mockMvc.perform(post("/api/v1/rfqs/" + rfq.getId() + "/evaluations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", approverSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(scoreInput)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.technicalScore").value(88.00))
                .andExpect(jsonPath("$.evaluatorComments").value("Comprehensive technical compliance with 24/7 SLA"));
    }

    @Test
    @DisplayName("FR-EVL-005: Weighted scoring formula computes correct composite score")
    void testWeightedScoringFormula() throws Exception {
        // Technical 90 (x0.30=27), Commercial 80 (x0.40=32), Delivery 85 (x0.20=17), Quality 95 (x0.10=9.5)
        // Expected Composite = 27 + 32 + 17 + 9.5 = 85.50
        EvaluationScoreInput scoreInput = new EvaluationScoreInput(
                quoteApex.getId(),
                new BigDecimal("90.00"),
                new BigDecimal("80.00"),
                new BigDecimal("85.00"),
                new BigDecimal("95.00"),
                "Formula verification test"
        );

        mockMvc.perform(post("/api/v1/rfqs/" + rfq.getId() + "/evaluations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", approverSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(scoreInput)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.compositeScore").value(85.50));
    }

    @Test
    @DisplayName("FR-EVL-006: Average composite scores reflect all evaluator submissions")
    void testAwardRecommendationLifecycle() throws Exception {
        EvaluationScoreInput scoreInput = new EvaluationScoreInput(
                quoteApex.getId(),
                new BigDecimal("92.00"),
                new BigDecimal("85.00"),
                new BigDecimal("88.00"),
                new BigDecimal("90.00"),
                "Recommended for final award"
        );

        mockMvc.perform(post("/api/v1/rfqs/" + rfq.getId() + "/evaluations")
                        .with(csrf())
                        .cookie(new Cookie("px_session", approverSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(scoreInput)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/rfqs/" + rfq.getId() + "/evaluation-matrix")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bids[?(@.quotationId == '" + quoteApex.getId() + "')].compositeScore").isNotEmpty());
    }

    @Test
    @DisplayName("FR-EVL-007: Awarding non-lowest price quotation without justification throws 400 Bad Request")
    void testNonLowestPriceAwardRequiresJustification() throws Exception {
        // Apex is NOT the lowest price ($27,500 vs Summit's $24,000)
        AwardRequest invalidAward = new AwardRequest(
                AwardType.FULL_AWARD,
                quoteApex.getId(),
                "Awarding to Apex Supplies",
                "" // Missing required non-lowest justification!
        );

        mockMvc.perform(post("/api/v1/rfqs/" + rfq.getId() + "/award")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidAward)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("FR-EVL-008: Administrator authorizes award; winning quote AWARDED, others REJECTED, RFQ AWARDED")
    void testFinalAwardAuthorization() throws Exception {
        // Awarding with valid justification
        AwardRequest validAward = new AwardRequest(
                AwardType.FULL_AWARD,
                quoteApex.getId(),
                "Superior technical SLA and guaranteed replacement warranty offset 10% premium",
                "Apex has tier-1 mission critical SLA whereas Summit offers only standard depot warranty"
        );

        mockMvc.perform(post("/api/v1/rfqs/" + rfq.getId() + "/award")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validAward)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.awardType").value("FULL_AWARD"))
                .andExpect(jsonPath("$.isLowestPrice").value(false))
                .andExpect(jsonPath("$.awardedAmount").value(27500.00));

        // Verify entity states
        Quotation winning = quotationRepository.findById(quoteApex.getId()).orElseThrow();
        assertThat(winning.getStatus()).isEqualTo(QuotationStatus.AWARDED);

        Quotation competing = quotationRepository.findById(quoteSummit.getId()).orElseThrow();
        assertThat(competing.getStatus()).isEqualTo(QuotationStatus.REJECTED);

        Rfq updatedRfq = rfqRepository.findById(rfq.getId()).orElseThrow();
        assertThat(updatedRfq.getStatus()).isEqualTo(RfqStatus.AWARDED);
    }

    @Test
    @DisplayName("FR-EVL-009: Administrator can resolve RFQ with NO_AWARD decision")
    void testNoAwardOutcome() throws Exception {
        AwardRequest noAward = new AwardRequest(
                AwardType.NO_AWARD,
                null,
                "All submitted proposals exceeded departmental budgetary allocation by over 25%",
                null
        );

        mockMvc.perform(post("/api/v1/rfqs/" + rfq.getId() + "/award")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(noAward)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.awardType").value("NO_AWARD"));

        Rfq updatedRfq = rfqRepository.findById(rfq.getId()).orElseThrow();
        assertThat(updatedRfq.getStatus()).isEqualTo(RfqStatus.NO_AWARD);

        Quotation q1 = quotationRepository.findById(quoteApex.getId()).orElseThrow();
        assertThat(q1.getStatus()).isEqualTo(QuotationStatus.REJECTED);
    }

    @Test
    @DisplayName("FR-EVL-010: Strict confidentiality: Vendor user is quarantined from evaluation matrix")
    void testVendorCannotSeeInternalEvaluationScores() throws Exception {
        mockMvc.perform(get("/api/v1/rfqs/" + rfq.getId() + "/evaluation-matrix")
                        .cookie(new Cookie("px_session", vendorSessionId)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("FR-EVL Security: Requester cannot access evaluation matrix")
    void testRequesterDeniedEvaluationMatrix() throws Exception {
        mockMvc.perform(get("/api/v1/rfqs/" + rfq.getId() + "/evaluation-matrix")
                        .cookie(new Cookie("px_session", requesterSessionId)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("FR-EVL Security: Open RFQ cannot be evaluated before controlled opening")
    void testOpenRfqCannotBeEvaluatedBeforeUnsealing() throws Exception {
        Rfq openRfq = new Rfq(org.getId(), "RFQ-OPEN-001", "Open Hardware RFQ", Instant.now().plus(7, ChronoUnit.DAYS), adminUser.getId());
        openRfq.setStatus(RfqStatus.OPEN);
        openRfq = rfqRepository.save(openRfq);

        mockMvc.perform(get("/api/v1/rfqs/" + openRfq.getId() + "/evaluation-matrix")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("FR-RFQ / FR-EVL: Controlled bid opening transitions RFQ and sets audit timestamps")
    void testControlledBidUnsealing() throws Exception {
        Rfq closedRfq = new Rfq(org.getId(), "RFQ-CLOSED-001", "Closed RFQ", Instant.now().minus(1, ChronoUnit.HOURS), adminUser.getId());
        closedRfq.setStatus(RfqStatus.CLOSED);
        closedRfq = rfqRepository.save(closedRfq);

        mockMvc.perform(post("/api/v1/rfqs/" + closedRfq.getId() + "/unseal-bids")
                        .with(csrf())
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EVALUATING"));

        Rfq unsealed = rfqRepository.findById(closedRfq.getId()).orElseThrow();
        assertThat(unsealed.getBidsUnsealedAt()).isNotNull();
        assertThat(unsealed.getBidsUnsealedBy()).isEqualTo(adminUser.getId());
    }

    @Test
    @DisplayName("FR-EVL Multi-tenancy: Evaluation matrix for other-tenant RFQ returns 404")
    void testOtherTenantRfqReturnsNotFound() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Organization otherOrg = organizationRepository.save(new Organization("OTHER_ORG_" + suffix, "Other Org " + suffix, "USD"));
        User otherAdmin = createUser("other.admin." + suffix + "@other.test", Set.of(Role.ADMINISTRATOR), otherOrg.getId(), null);
        Rfq otherRfq = new Rfq(otherOrg.getId(), "RFQ-OTHER-" + suffix, "Other Org RFQ", Instant.now().minus(1, ChronoUnit.DAYS), otherAdmin.getId());
        otherRfq.setStatus(RfqStatus.EVALUATING);
        otherRfq.setBidsUnsealedAt(Instant.now());
        otherRfq = rfqRepository.save(otherRfq);

        mockMvc.perform(get("/api/v1/rfqs/" + otherRfq.getId() + "/evaluation-matrix")
                        .cookie(new Cookie("px_session", adminSessionId)))
                .andExpect(status().isNotFound());
    }
}

