package com.procurex.evaluation.controller;

import com.procurex.evaluation.dto.EvaluationDtos.*;
import com.procurex.evaluation.service.EvaluationService;
import com.procurex.identity.domain.User;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rfqs/{rfqId}")
public class EvaluationController {

    private final EvaluationService evaluationService;

    public EvaluationController(EvaluationService evaluationService) {
        this.evaluationService = evaluationService;
    }

    // FR-EVL-001, FR-EVL-002, FR-EVL-003, FR-EVL-010: Quotation Evaluation Matrix
    @GetMapping("/evaluation-matrix")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER', 'REQUESTER')")
    public ResponseEntity<QuotationComparisonMatrix> getComparisonMatrix(
            @PathVariable UUID rfqId,
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(evaluationService.getComparisonMatrix(rfqId, user));
    }

    // FR-EVL-004, FR-EVL-005, FR-EVL-006: Evaluator Scoring
    @PostMapping("/evaluations")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER')")
    public ResponseEntity<EvaluationScoreResponse> scoreQuotation(
            @PathVariable UUID rfqId,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody EvaluationScoreInput input
    ) {
        return ResponseEntity.ok(evaluationService.scoreQuotation(rfqId, user, input));
    }

    // FR-EVL-007, FR-EVL-008, FR-EVL-009: Authorize Award / No-Award Decision
    @PostMapping("/award")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<AwardResponse> authorizeAward(
            @PathVariable UUID rfqId,
            @AuthenticationPrincipal User user,
            @Valid @RequestBody AwardRequest req
    ) {
        return ResponseEntity.ok(evaluationService.authorizeAward(rfqId, user, req));
    }

    // Get Award Details
    @GetMapping("/award")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR', 'APPROVER', 'REQUESTER')")
    public ResponseEntity<AwardResponse> getAwardForRfq(
            @PathVariable UUID rfqId,
            @AuthenticationPrincipal User user
    ) {
        return evaluationService.getAwardForRfq(rfqId, user)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }
}
