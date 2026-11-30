package com.procurex.evaluation.service;

import com.procurex.audit.service.AuditService;
import com.procurex.common.error.ApiException;
import com.procurex.evaluation.domain.AwardType;
import com.procurex.evaluation.domain.CurrencyExchangeRate;
import com.procurex.evaluation.domain.QuotationEvaluation;
import com.procurex.evaluation.domain.SourcingAward;
import com.procurex.evaluation.dto.EvaluationDtos.*;
import com.procurex.evaluation.repository.CurrencyExchangeRateRepository;
import com.procurex.evaluation.repository.QuotationEvaluationRepository;
import com.procurex.evaluation.repository.SourcingAwardRepository;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.quotation.domain.Quotation;
import com.procurex.quotation.domain.QuotationLine;
import com.procurex.quotation.domain.QuotationStatus;
import com.procurex.quotation.repository.QuotationRepository;
import com.procurex.sourcing.domain.Rfq;
import com.procurex.sourcing.domain.RfqLine;
import com.procurex.sourcing.domain.RfqStatus;
import com.procurex.sourcing.repository.RfqRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

@Service
public class EvaluationService {

    private final RfqRepository rfqRepository;
    private final QuotationRepository quotationRepository;
    private final QuotationEvaluationRepository evaluationRepository;
    private final SourcingAwardRepository awardRepository;
    private final CurrencyExchangeRateRepository exchangeRateRepository;
    private final AuditService auditService;
    private final com.procurex.vendor.repository.VendorUserRepository vendorUserRepository;
    private final com.procurex.notification.service.NotificationService notificationService;

    @org.springframework.beans.factory.annotation.Autowired
    public EvaluationService(
            RfqRepository rfqRepository,
            QuotationRepository quotationRepository,
            QuotationEvaluationRepository evaluationRepository,
            SourcingAwardRepository awardRepository,
            CurrencyExchangeRateRepository exchangeRateRepository,
            AuditService auditService,
            com.procurex.vendor.repository.VendorUserRepository vendorUserRepository,
            com.procurex.notification.service.NotificationService notificationService
    ) {
        this.rfqRepository = rfqRepository;
        this.quotationRepository = quotationRepository;
        this.evaluationRepository = evaluationRepository;
        this.awardRepository = awardRepository;
        this.exchangeRateRepository = exchangeRateRepository;
        this.auditService = auditService;
        this.vendorUserRepository = vendorUserRepository;
        this.notificationService = notificationService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.procurex.notification.service.NotificationService notificationService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.procurex.vendor.repository.VendorUserRepository vendorUserRepository;

    public EvaluationService(
            RfqRepository rfqRepository,
            QuotationRepository quotationRepository,
            QuotationEvaluationRepository evaluationRepository,
            SourcingAwardRepository awardRepository,
            CurrencyExchangeRateRepository exchangeRateRepository,
            AuditService auditService
    ) {
        this(rfqRepository, quotationRepository, evaluationRepository, awardRepository,
                exchangeRateRepository, auditService, null, null);
    }

    public record CurrencyRateSnapshot(BigDecimal rate, String source, java.time.LocalDate effectiveDate) {}

    // FR-EVL-001, FR-EVL-002, FR-EVL-003, FR-EVL-010: Side-by-Side Normalized Comparison Matrix
    @Transactional(readOnly = true)
    public QuotationComparisonMatrix getComparisonMatrix(UUID rfqId, User user) {
        enforceEvaluatorOrAdmin(user);

        Rfq rfq = rfqRepository.findByIdAndOrgId(rfqId, user.getOrganizationId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RFQ not found: " + rfqId));

        if (rfq.getStatus() == RfqStatus.DRAFT || rfq.getStatus() == RfqStatus.SCHEDULED || rfq.getStatus() == RfqStatus.OPEN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Evaluation matrix is unavailable while RFQ is open. Bids must be closed and unsealed.");
        }
        if (rfq.getBidsUnsealedAt() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Bids have not been opened under controlled procedure");
        }

        List<Quotation> submittedQuotes = quotationRepository.findByRfqId(rfqId).stream()
                .filter(q -> q.getStatus() == QuotationStatus.SUBMITTED
                        || q.getStatus() == QuotationStatus.UNDER_EVALUATION
                        || q.getStatus() == QuotationStatus.AWARDED
                        || q.getStatus() == QuotationStatus.REJECTED)
                .toList();

        // 1. Calculate Exchange Rates and Normalized Totals (FR-EVL-003)
        Map<UUID, BigDecimal> rates = new HashMap<>();
        Map<UUID, BigDecimal> normalizedTotals = new HashMap<>();

        for (Quotation q : submittedQuotes) {
            CurrencyRateSnapshot rateSnap = resolveExchangeRate(rfq.getOrgId(), q.getCurrency(), rfq.getCurrency());
            rates.put(q.getId(), rateSnap.rate());
            BigDecimal normTotal = q.getTotalAmount().multiply(rateSnap.rate()).setScale(4, RoundingMode.HALF_UP);
            normalizedTotals.put(q.getId(), normTotal);
        }

        // Find lowest normalized price
        BigDecimal lowestNormalizedPrice = normalizedTotals.values().stream()
                .min(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);

        // 2. Compute Average Composite Scores per Quotation (FR-EVL-006)
        Map<UUID, BigDecimal> compositeScores = new HashMap<>();
        for (Quotation q : submittedQuotes) {
            List<QuotationEvaluation> evals = evaluationRepository.findByQuotationId(q.getId());
            if (evals.isEmpty()) {
                compositeScores.put(q.getId(), BigDecimal.ZERO);
            } else {
                BigDecimal sum = evals.stream()
                        .map(QuotationEvaluation::getCompositeScore)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal avg = sum.divide(BigDecimal.valueOf(evals.size()), 2, RoundingMode.HALF_UP);
                compositeScores.put(q.getId(), avg);
            }
        }

        // 3. Build Bids Summary Comparison List
        List<BidSummaryComparison> bids = new ArrayList<>();
        for (Quotation q : submittedQuotes) {
            BigDecimal normTotal = normalizedTotals.get(q.getId());
            boolean isLowest = lowestNormalizedPrice.compareTo(BigDecimal.ZERO) > 0
                    && normTotal.compareTo(lowestNormalizedPrice) == 0;
            BigDecimal score = compositeScores.getOrDefault(q.getId(), BigDecimal.ZERO);

            bids.add(new BidSummaryComparison(
                    q.getId(),
                    q.getVendor().getId(),
                    q.getVendor().getLegalName(),
                    q.getQuotationNumber(),
                    q.getCurrency(),
                    q.getTotalAmount(),
                    normTotal,
                    rates.get(q.getId()),
                    score,
                    q.getStatus(),
                    isLowest,
                    0 // rank assigned below
            ));
        }

        // Sort by composite score desc, then price asc
        bids.sort((a, b) -> {
            int scoreComp = b.compositeScore().compareTo(a.compositeScore());
            if (scoreComp != 0) return scoreComp;
            return a.normalizedTotalAmount().compareTo(b.normalizedTotalAmount());
        });

        // Assign ranks
        List<BidSummaryComparison> rankedBids = new ArrayList<>();
        for (int i = 0; i < bids.size(); i++) {
            BidSummaryComparison b = bids.get(i);
            rankedBids.add(new BidSummaryComparison(
                    b.quotationId(),
                    b.vendorId(),
                    b.vendorName(),
                    b.quotationNumber(),
                    b.bidCurrency(),
                    b.rawTotalAmount(),
                    b.normalizedTotalAmount(),
                    b.exchangeRateUsed(),
                    b.compositeScore(),
                    b.status(),
                    b.isLowestPrice(),
                    i + 1
            ));
        }

        // 4. Build Line-by-Line Normalization (FR-EVL-002)
        List<QuotationComparisonLine> compLines = new ArrayList<>();
        for (RfqLine rLine : rfq.getLines()) {
            Map<UUID, VendorLineQuote> vendorLineMap = new HashMap<>();

            for (Quotation q : submittedQuotes) {
                BigDecimal rate = rates.get(q.getId());
                Optional<QuotationLine> matchingLine = q.getLines().stream()
                        .filter(ql -> ql.getRfqLine().getId().equals(rLine.getId()))
                        .findFirst();

                if (matchingLine.isPresent()) {
                    QuotationLine ql = matchingLine.get();
                    BigDecimal normUnit = ql.getUnitPrice().multiply(rate).setScale(4, RoundingMode.HALF_UP);
                    BigDecimal normLineTotal = ql.getLineTotal().multiply(rate).setScale(4, RoundingMode.HALF_UP);

                    vendorLineMap.put(q.getId(), new VendorLineQuote(
                            q.getId(),
                            q.getVendor().getLegalName(),
                            ql.getUnitPrice(),
                            normUnit,
                            ql.getLineTotal(),
                            normLineTotal,
                            ql.getLeadTimeDays(),
                            ql.getPartNumber(),
                            ql.getManufacturer(),
                            ql.getNotes()
                    ));
                }
            }

            compLines.add(new QuotationComparisonLine(
                    rLine.getId(),
                    rLine.getLineNumber(),
                    rLine.getDescription(),
                    rLine.getQuantity(),
                    rLine.getUnitOfMeasure(),
                    rLine.getTargetUnitPrice(),
                    vendorLineMap
            ));
        }

        return new QuotationComparisonMatrix(
                rfq.getId(),
                rfq.getRfqNumber(),
                rfq.getTitle(),
                rfq.getCurrency(),
                rfq.getStatus(),
                rankedBids,
                compLines
        );
    }

    // FR-EVL-004, FR-EVL-005, FR-EVL-006: Evaluator Individual Scoring
    @Transactional
    public EvaluationScoreResponse scoreQuotation(UUID rfqId, User evaluator, EvaluationScoreInput input) {
        enforceEvaluatorOrAdmin(evaluator);

        Rfq rfq = rfqRepository.findByIdAndOrgId(rfqId, evaluator.getOrganizationId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RFQ not found: " + rfqId));

        if (rfq.getStatus() == RfqStatus.DRAFT || rfq.getStatus() == RfqStatus.SCHEDULED || rfq.getStatus() == RfqStatus.OPEN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Cannot score quotation while RFQ is open");
        }
        if (rfq.getBidsUnsealedAt() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Bids have not been opened under controlled procedure");
        }

        Quotation quotation = quotationRepository.findById(input.quotationId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quotation not found: " + input.quotationId()));

        if (!quotation.getRfq().getId().equals(rfq.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Quotation does not belong to this RFQ");
        }

        if (quotation.getStatus() == QuotationStatus.DRAFT || quotation.getStatus() == QuotationStatus.WITHDRAWN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot evaluate a DRAFT or WITHDRAWN quotation");
        }

        QuotationEvaluation evaluation = evaluationRepository
                .findByRfqIdAndQuotationIdAndEvaluatorId(rfqId, quotation.getId(), evaluator.getId())
                .orElseGet(() -> new QuotationEvaluation(rfq, quotation, evaluator));

        CurrencyRateSnapshot rateSnap = resolveExchangeRate(rfq.getOrgId(), quotation.getCurrency(), rfq.getCurrency());
        evaluation.setExchangeRate(rateSnap.rate());
        evaluation.setExchangeRateSource(rateSnap.source());
        evaluation.setExchangeRateDate(rateSnap.effectiveDate());

        evaluation.setTechnicalScore(input.technicalScore());
        evaluation.setCommercialScore(input.commercialScore());
        evaluation.setDeliveryScore(input.deliveryScore());
        evaluation.setQualityScore(input.qualityScore());
        evaluation.setEvaluatorComments(input.evaluatorComments());
        evaluation.calculateCompositeScore();

        QuotationEvaluation saved = evaluationRepository.save(evaluation);

        // Update RFQ status to EVALUATING if it is currently CLOSED or OPEN
        if (rfq.getStatus() == RfqStatus.CLOSED) {
            rfq.setStatus(RfqStatus.EVALUATING);
            rfqRepository.save(rfq);
        }
        if (quotation.getStatus() == QuotationStatus.SUBMITTED) {
            quotation.setStatus(QuotationStatus.UNDER_EVALUATION);
            quotationRepository.save(quotation);
        }

        auditService.recordEvent(
                rfq.getOrgId(),
                "QUOTATION_SCORED",
                evaluator.getId(),
                evaluator.getEmail(),
                evaluator.getRoles().contains(Role.ADMINISTRATOR) ? "ADMINISTRATOR" : "APPROVER",
                "QUOTATION_EVALUATION",
                saved.getId().toString(),
                "SCORE",
                "SUCCESS",
                "Quotation " + quotation.getQuotationNumber() + " scored with composite: " + saved.getCompositeScore(),
                "{\"compositeScore\":" + saved.getCompositeScore() + ",\"evaluator\":\"" + evaluator.getEmail() + "\"}"
        );

        return new EvaluationScoreResponse(
                saved.getId(),
                quotation.getId(),
                quotation.getQuotationNumber(),
                quotation.getVendor().getLegalName(),
                evaluator.getId(),
                evaluator.getFirstName() + " " + evaluator.getLastName(),
                saved.getTechnicalScore(),
                saved.getCommercialScore(),
                saved.getDeliveryScore(),
                saved.getQualityScore(),
                saved.getCompositeScore(),
                saved.getEvaluatorComments(),
                saved.getUpdatedAt()
        );
    }

    // FR-EVL-007, FR-EVL-008, FR-EVL-009: Final Award Authorization
    @Transactional
    public AwardResponse authorizeAward(UUID rfqId, User adminUser, AwardRequest req) {
        if (!adminUser.getRoles().contains(Role.ADMINISTRATOR)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only administrators may authorize sourcing awards");
        }

        Rfq rfq = rfqRepository.findByIdAndOrgId(rfqId, adminUser.getOrganizationId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RFQ not found: " + rfqId));

        if (rfq.getStatus() == RfqStatus.AWARDED || rfq.getStatus() == RfqStatus.NO_AWARD) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "RFQ has already reached a terminal award decision: " + rfq.getStatus());
        }

        if (awardRepository.existsByRfqId(rfqId)) {
            throw new ApiException(HttpStatus.CONFLICT, "An award decision has already been recorded for this RFQ");
        }

        // FR-EVL-009: Handle NO_AWARD Decision
        if (req.awardType() == AwardType.NO_AWARD) {
            rfq.setStatus(RfqStatus.NO_AWARD);
            rfqRepository.save(rfq);

            // Transition all active quotes to REJECTED
            List<Quotation> activeQuotes = quotationRepository.findByRfqId(rfqId);
            for (Quotation q : activeQuotes) {
                if (q.getStatus() == QuotationStatus.SUBMITTED || q.getStatus() == QuotationStatus.UNDER_EVALUATION) {
                    q.setStatus(QuotationStatus.REJECTED);
                    quotationRepository.save(q);
                }
            }

            SourcingAward award = new SourcingAward(
                    rfq,
                    null,
                    null,
                    AwardType.NO_AWARD,
                    BigDecimal.ZERO,
                    rfq.getCurrency(),
                    req.decisionRationale(),
                    adminUser
            );
            SourcingAward saved = awardRepository.save(award);

            auditService.recordEvent(
                    rfq.getOrgId(),
                    "SOURCING_NO_AWARD",
                    adminUser.getId(),
                    adminUser.getEmail(),
                    "ADMINISTRATOR",
                    "SOURCING_AWARD",
                    saved.getId().toString(),
                    "AWARD_DECISION",
                    "SUCCESS",
                    "RFQ " + rfq.getRfqNumber() + " resolved with NO_AWARD outcome",
                    "{\"rationale\":\"" + req.decisionRationale() + "\"}"
            );

            return toAwardResponse(saved);
        }

        // FULL_AWARD / PARTIAL_AWARD: Requires winning quotation
        if (req.quotationId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Winning quotation ID is required for award authorization");
        }

        Quotation winningQuote = quotationRepository.findById(req.quotationId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quotation not found: " + req.quotationId()));

        if (!winningQuote.getRfq().getId().equals(rfq.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Quotation does not belong to this RFQ");
        }

        // FR-EVL-007: Check Lowest Price & Mandate Non-Lowest Justification
        List<Quotation> competingQuotes = quotationRepository.findByRfqId(rfqId).stream()
                .filter(q -> q.getStatus() == QuotationStatus.SUBMITTED || q.getStatus() == QuotationStatus.UNDER_EVALUATION)
                .toList();

        BigDecimal lowestPrice = competingQuotes.stream()
                .map(q -> q.getTotalAmount().multiply(resolveExchangeRate(rfq.getOrgId(), q.getCurrency(), rfq.getCurrency()).rate()))
                .min(BigDecimal::compareTo)
                .orElse(winningQuote.getTotalAmount());

        BigDecimal winningNormalizedPrice = winningQuote.getTotalAmount().multiply(
                resolveExchangeRate(rfq.getOrgId(), winningQuote.getCurrency(), rfq.getCurrency()).rate());

        boolean isLowestPrice = winningNormalizedPrice.compareTo(lowestPrice) <= 0;

        if (!isLowestPrice && (req.nonLowestJustification() == null || req.nonLowestJustification().isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Mandatory commercial justification is required when recommending or awarding a non-lowest price quotation");
        }

        // FR-EVL-008: Transition winner to AWARDED, others to REJECTED, RFQ to AWARDED
        winningQuote.setStatus(QuotationStatus.AWARDED);
        quotationRepository.save(winningQuote);

        for (Quotation q : competingQuotes) {
            if (!q.getId().equals(winningQuote.getId())) {
                q.setStatus(QuotationStatus.REJECTED);
                quotationRepository.save(q);
            }
        }

        rfq.setStatus(RfqStatus.AWARDED);
        rfqRepository.save(rfq);

        SourcingAward award = new SourcingAward(
                rfq,
                winningQuote,
                winningQuote.getVendor(),
                req.awardType(),
                winningQuote.getTotalAmount(),
                winningQuote.getCurrency(),
                req.decisionRationale(),
                adminUser
        );
        award.setLowestPrice(isLowestPrice);
        award.setNonLowestJustification(req.nonLowestJustification());

        CurrencyRateSnapshot awardRateSnap = resolveExchangeRate(rfq.getOrgId(), winningQuote.getCurrency(), rfq.getCurrency());
        award.setExchangeRate(awardRateSnap.rate());
        award.setExchangeRateSource(awardRateSnap.source());
        award.setExchangeRateDate(awardRateSnap.effectiveDate());

        SourcingAward saved = awardRepository.save(award);

        if (notificationService != null && vendorUserRepository != null && winningQuote.getVendor() != null) {
            for (com.procurex.vendor.domain.VendorUser vu : vendorUserRepository.findByVendorId(winningQuote.getVendor().getId())) {
                notificationService.sendInAppNotificationIdempotent(
                        rfq.getOrgId(),
                        vu.getUserId(),
                        "Sourcing Award Issued: " + rfq.getRfqNumber(),
                        "Your quotation " + winningQuote.getQuotationNumber() + " has been awarded for RFQ " + rfq.getRfqNumber() + ".",
                        "RFQ_AWARDED",
                        "RFQ",
                        rfq.getId().toString()
                );
            }
        }

        auditService.recordEvent(
                rfq.getOrgId(),
                "SOURCING_AWARD_AUTHORIZED",
                adminUser.getId(),
                adminUser.getEmail(),
                "ADMINISTRATOR",
                "SOURCING_AWARD",
                saved.getId().toString(),
                "AWARD",
                "SUCCESS",
                "RFQ " + rfq.getRfqNumber() + " awarded to " + winningQuote.getVendor().getLegalName() + " (" + winningQuote.getQuotationNumber() + ")",
                "{\"quotationId\":\"" + winningQuote.getId() + "\",\"awardedAmount\":" + winningQuote.getTotalAmount() + ",\"isLowestPrice\":" + isLowestPrice + "}"
        );

        if (notificationService != null && vendorUserRepository != null) {
            vendorUserRepository.findByVendorId(winningQuote.getVendor().getId()).forEach(vu ->
                    notificationService.sendInAppNotification(
                            rfq.getOrgId(),
                            vu.getUserId(),
                            "RFQ Award Notification",
                            "Your quotation " + winningQuote.getQuotationNumber() + " for " + rfq.getRfqNumber() + " was awarded.",
                            "RFQ_AWARDED",
                            "RFQ",
                            rfq.getId().toString()
                    )
            );
        }

        return toAwardResponse(saved);
    }

    @Transactional(readOnly = true)
    public Optional<AwardResponse> getAwardForRfq(UUID rfqId, User user) {
        enforceEvaluatorOrAdmin(user);
        return awardRepository.findByRfqId(rfqId).map(this::toAwardResponse);
    }

    private CurrencyRateSnapshot resolveExchangeRate(UUID orgId, String fromCurrency, String toCurrency) {
        if (fromCurrency.equalsIgnoreCase(toCurrency)) {
            return new CurrencyRateSnapshot(BigDecimal.ONE, "PARITY", java.time.LocalDate.now());
        }

        return exchangeRateRepository
                .findFirstByOrganizationIdAndFromCurrencyAndToCurrencyOrderByEffectiveDateDesc(orgId, fromCurrency.toUpperCase(), toCurrency.toUpperCase())
                .map(r -> new CurrencyRateSnapshot(r.getRate(), "APPROVED_RATE_TABLE", r.getEffectiveDate()))
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "Missing approved currency exchange rate for pair: " + fromCurrency + " -> " + toCurrency + ". Evaluation cannot proceed without approved conversion rates."
                ));
    }

    private void enforceEvaluatorOrAdmin(User user) {
        if (user.getRoles().contains(Role.REQUESTER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Requesters are not permitted to access evaluation scoring or matrices");
        }
        if (user.getRoles().contains(Role.VENDOR_USER)) {
            // FR-EVL-010: Strict quarantine of evaluation matrix from vendors
            throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: Evaluation matrix and scoring data are strictly internal");
        }
        if (!user.getRoles().contains(Role.ADMINISTRATOR) && !user.getRoles().contains(Role.APPROVER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Unauthorized role for evaluation: " + user.getRoles());
        }
    }

    private AwardResponse toAwardResponse(SourcingAward a) {
        return new AwardResponse(
                a.getId(),
                a.getRfq().getId(),
                a.getRfq().getRfqNumber(),
                a.getQuotation() != null ? a.getQuotation().getId() : null,
                a.getQuotation() != null ? a.getQuotation().getQuotationNumber() : null,
                a.getVendor() != null ? a.getVendor().getId() : null,
                a.getVendor() != null ? a.getVendor().getLegalName() : null,
                a.getAwardType(),
                a.getAwardedAmount(),
                a.getCurrency(),
                a.isLowestPrice(),
                a.getNonLowestJustification(),
                a.getDecisionRationale(),
                a.getAuthorizedBy().getFirstName() + " " + a.getAuthorizedBy().getLastName(),
                a.getAuthorizedAt()
        );
    }
}
