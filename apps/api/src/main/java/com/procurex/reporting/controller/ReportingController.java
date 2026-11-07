package com.procurex.reporting.controller;

import com.procurex.identity.domain.User;
import com.procurex.reporting.dto.ReportingDtos.*;
import com.procurex.reporting.service.ReportingService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportingController {

    private final ReportingService reportingService;

    public ReportingController(ReportingService reportingService) {
        this.reportingService = reportingService;
    }

    @GetMapping("/dashboard-metrics")
    public ResponseEntity<DashboardMetricsResponse> getDashboardMetrics(
            @AuthenticationPrincipal User currentUser
    ) {
        return ResponseEntity.ok(reportingService.getDashboardMetrics(currentUser));
    }

    @GetMapping("/procurement-summary")
    public ResponseEntity<List<ProcurementSummaryRow>> getProcurementSummary(
            @AuthenticationPrincipal User currentUser,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant endDate,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID vendorId,
            @RequestParam(required = false) String status
    ) {
        ProcurementFilterCriteria criteria = new ProcurementFilterCriteria(
                startDate,
                endDate,
                departmentId,
                categoryId,
                vendorId,
                status
        );
        return ResponseEntity.ok(reportingService.getProcurementSummary(criteria, currentUser));
    }

    @GetMapping("/spend-by-department")
    public ResponseEntity<List<DepartmentSpendDto>> getSpendByDepartment(
            @AuthenticationPrincipal User currentUser
    ) {
        return ResponseEntity.ok(reportingService.getSpendByDepartment(currentUser));
    }

    @GetMapping("/sourcing-overview")
    public ResponseEntity<List<CategorySpendDto>> getSourcingOverview(
            @AuthenticationPrincipal User currentUser
    ) {
        return ResponseEntity.ok(reportingService.getSourcingOverview(currentUser));
    }

    @GetMapping("/export-history")
    public ResponseEntity<List<ExportTokenResponse>> getExportHistory(
            @AuthenticationPrincipal User currentUser
    ) {
        return ResponseEntity.ok(reportingService.getExportHistory(currentUser));
    }

    @PostMapping({"/export/csv", "/export/async"})
    public ResponseEntity<ExportTokenResponse> generateExport(
            @AuthenticationPrincipal User currentUser,
            @RequestBody ExportRequest request
    ) {
        return ResponseEntity.ok(reportingService.generateSafeCsvExport(request, currentUser));
    }

    @GetMapping("/export/download/{token}")
    public ResponseEntity<String> downloadCsv(
            @AuthenticationPrincipal User currentUser,
            @PathVariable String token
    ) {
        String csvContent = reportingService.downloadSafeCsv(token, currentUser);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"procurex-report-" + token + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csvContent);
    }
}
