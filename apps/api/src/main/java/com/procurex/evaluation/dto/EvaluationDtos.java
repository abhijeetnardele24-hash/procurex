package com.procurex.evaluation.dto;

import com.procurex.evaluation.domain.AwardType;
import com.procurex.quotation.domain.QuotationStatus;
import com.procurex.sourcing.domain.RfqStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class EvaluationDtos {

    public record EvaluationScoreInput(
            @NotNull(message = "Quotation ID is required")
            UUID quotationId,

            @NotNull(message = "Technical score is required")
            @DecimalMin(value = "0.0", inclusive = true)
            @DecimalMax(value = "100.0", inclusive = true)
            BigDecimal technicalScore,

            @NotNull(message = "Commercial score is required")
            @DecimalMin(value = "0.0", inclusive = true)
            @DecimalMax(value = "100.0", inclusive = true)
            BigDecimal commercialScore,

            @NotNull(message = "Delivery score is required")
            @DecimalMin(value = "0.0", inclusive = true)
            @DecimalMax(value = "100.0", inclusive = true)
            BigDecimal deliveryScore,

            @NotNull(message = "Quality score is required")
            @DecimalMin(value = "0.0", inclusive = true)
            @DecimalMax(value = "100.0", inclusive = true)
            BigDecimal qualityScore,

            String evaluatorComments
    ) {}

    public record EvaluationScoreResponse(
            UUID id,
            UUID quotationId,
            String quotationNumber,
            String vendorName,
            UUID evaluatorId,
            String evaluatorName,
            BigDecimal technicalScore,
            BigDecimal commercialScore,
            BigDecimal deliveryScore,
            BigDecimal qualityScore,
            BigDecimal compositeScore,
            String evaluatorComments,
            Instant updatedAt
    ) {}

    public record VendorLineQuote(
            UUID quotationId,
            String vendorName,
            BigDecimal unitPrice,
            BigDecimal normalizedUnitPrice,
            BigDecimal lineTotal,
            BigDecimal normalizedLineTotal,
            Integer leadTimeDays,
            String partNumber,
            String manufacturer,
            String notes
    ) {}

    public record QuotationComparisonLine(
            UUID rfqLineId,
            int lineNumber,
            String description,
            BigDecimal quantity,
            String unitOfMeasure,
            BigDecimal targetUnitPrice,
            Map<UUID, VendorLineQuote> vendorQuotes
    ) {}

    public record BidSummaryComparison(
            UUID quotationId,
            UUID vendorId,
            String vendorName,
            String quotationNumber,
            String bidCurrency,
            BigDecimal rawTotalAmount,
            BigDecimal normalizedTotalAmount,
            BigDecimal exchangeRateUsed,
            BigDecimal compositeScore,
            QuotationStatus status,
            boolean isLowestPrice,
            int rank
    ) {}

    public record QuotationComparisonMatrix(
            UUID rfqId,
            String rfqNumber,
            String title,
            String baseCurrency,
            RfqStatus status,
            List<BidSummaryComparison> bids,
            List<QuotationComparisonLine> lines
    ) {}

    public record AwardRequest(
            @NotNull(message = "Award type is required")
            AwardType awardType,

            UUID quotationId,

            @NotBlank(message = "Decision rationale is required")
            String decisionRationale,

            String nonLowestJustification
    ) {}

    public record AwardResponse(
            UUID id,
            UUID rfqId,
            String rfqNumber,
            UUID quotationId,
            String quotationNumber,
            UUID vendorId,
            String vendorName,
            AwardType awardType,
            BigDecimal awardedAmount,
            String currency,
            boolean isLowestPrice,
            String nonLowestJustification,
            String decisionRationale,
            String authorizedByName,
            Instant authorizedAt
    ) {}
}
