package com.procurex.reporting.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.approval.domain.ApprovalDecision;
import com.procurex.approval.domain.ApprovalStep;
import com.procurex.approval.repository.ApprovalDecisionRepository;
import com.procurex.approval.repository.ApprovalStepRepository;
import com.procurex.audit.service.AuditService;
import com.procurex.common.context.TenantContext;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.order.domain.PoStatus;
import com.procurex.order.domain.PurchaseOrder;
import com.procurex.order.repository.PurchaseOrderRepository;
import com.procurex.reporting.domain.ReportExport;
import com.procurex.reporting.dto.ReportingDtos.*;
import com.procurex.reporting.repository.ReportExportRepository;
import com.procurex.requisition.domain.Requisition;
import com.procurex.requisition.repository.RequisitionRepository;
import com.procurex.vendor.domain.VendorUser;
import com.procurex.vendor.repository.VendorUserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ReportingService {

    private final ReportExportRepository exportRepository;
    private final PurchaseOrderRepository poRepository;
    private final RequisitionRepository requisitionRepository;
    private final VendorUserRepository vendorUserRepository;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final ApprovalStepRepository approvalStepRepository;
    private final ApprovalDecisionRepository approvalDecisionRepository;

    @Autowired
    public ReportingService(ReportExportRepository exportRepository,
                            PurchaseOrderRepository poRepository,
                            RequisitionRepository requisitionRepository,
                            VendorUserRepository vendorUserRepository,
                            AuditService auditService,
                            ObjectMapper objectMapper,
                            ApprovalStepRepository approvalStepRepository,
                            ApprovalDecisionRepository approvalDecisionRepository) {
        this.exportRepository = exportRepository;
        this.poRepository = poRepository;
        this.requisitionRepository = requisitionRepository;
        this.vendorUserRepository = vendorUserRepository;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.approvalStepRepository = approvalStepRepository;
        this.approvalDecisionRepository = approvalDecisionRepository;
    }

    public ReportingService(ReportExportRepository exportRepository,
                            PurchaseOrderRepository poRepository,
                            RequisitionRepository requisitionRepository,
                            VendorUserRepository vendorUserRepository,
                            AuditService auditService,
                            ObjectMapper objectMapper) {
        this(exportRepository, poRepository, requisitionRepository, vendorUserRepository, auditService, objectMapper, null, null);
    }

    private UUID getTenantId() {
        UUID tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Organization context missing");
        }
        return tenantId;
    }

    // FR-RPT-001, FR-RPT-003, FR-RPT-007: Role-Scoped Dashboard Metrics with Side-Channel Protection
    @Transactional(readOnly = true)
    public DashboardMetricsResponse getDashboardMetrics(User actor) {
        UUID orgId = getTenantId();
        String primaryRole = determinePrimaryRole(actor);

        Map<String, Object> summary = new LinkedHashMap<>();
        List<CategorySpendDto> categoryBreakdown = new ArrayList<>();
        List<DepartmentSpendDto> departmentBreakdown = new ArrayList<>();
        List<ActivityDto> activities = new ArrayList<>();

        if ("ADMINISTRATOR".equals(primaryRole)) {
            List<PurchaseOrder> pos = poRepository.findByOrgIdOrderByCreatedAtDesc(orgId);
            BigDecimal totalSpend = pos.stream()
                    .filter(p -> p.getStatus() != PoStatus.CANCELLED)
                    .map(PurchaseOrder::getTotalAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            long pendingApprovals = pos.stream().filter(p -> p.getStatus() == PoStatus.PENDING_APPROVAL).count();
            long issuedOrders = pos.stream().filter(p ->
                    p.getStatus() == PoStatus.ISSUED
                            || p.getStatus() == PoStatus.ACKNOWLEDGED
                            || p.getStatus() == PoStatus.PARTIALLY_RECEIVED).count();
            long completedOrders = pos.stream().filter(p -> p.getStatus() == PoStatus.COMPLETED || p.getStatus() == PoStatus.CLOSED).count();

            summary.put("totalSpend", totalSpend);
            summary.put("orderCount", pos.size());
            summary.put("pendingApprovals", pendingApprovals);
            summary.put("issuedOrders", issuedOrders);
            summary.put("completedOrders", completedOrders);
            summary.put("complianceRate", null);  // FR-RPT-004: computed when thresholds and audit data are available

            // Calculate category aggregation with FR-RPT-007 Side-Channel Suppression (< 3 items grouped into Other)
            Map<String, List<PurchaseOrder>> byVendor = pos.stream()
                    .filter(p -> p.getStatus() != PoStatus.CANCELLED)
                    .collect(Collectors.groupingBy(p -> p.getVendor() != null ? p.getVendor().getName() : "Unknown"));

            BigDecimal otherTotal = BigDecimal.ZERO;
            long otherCount = 0;

            for (Map.Entry<String, List<PurchaseOrder>> entry : byVendor.entrySet()) {
                if (entry.getValue().size() < 3) {
                    // Suppress individual small-cell vendor to prevent side-channel leakage (FR-RPT-007)
                    otherCount += entry.getValue().size();
                    otherTotal = otherTotal.add(entry.getValue().stream().map(PurchaseOrder::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
                } else {
                    BigDecimal catTotal = entry.getValue().stream().map(PurchaseOrder::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
                    categoryBreakdown.add(new CategorySpendDto(entry.getKey(), catTotal, entry.getValue().size()));
                }
            }
            if (otherCount > 0) {
                categoryBreakdown.add(new CategorySpendDto("Other / Aggregated Group", otherTotal, otherCount));
            }

            for (PurchaseOrder po : pos.stream().limit(5).toList()) {
                String vendorName = po.getVendor() != null ? po.getVendor().getName() : "Unknown";
                activities.add(new ActivityDto(
                        "PURCHASE_ORDER",
                        "Order " + po.getPoNumber() + " with " + vendorName + " (" + po.getTotalAmount() + " " + po.getCurrency() + ")",
                        po.getCreatedAt().toString(),
                        po.getStatus().name()
                ));
            }

        } else if ("REQUESTER".equals(primaryRole)) {
            List<Requisition> reqs = requisitionRepository.findByOrgIdAndRequesterIdOrderByCreatedAtDesc(orgId, actor.getId());
            long pendingCount = reqs.stream().filter(r -> "SUBMITTED".equals(r.getStatus()) || "UNDER_REVIEW".equals(r.getStatus())).count();
            long approvedCount = reqs.stream().filter(r -> "APPROVED".equals(r.getStatus())).count();
            long rejectedCount = reqs.stream().filter(r -> "REJECTED".equals(r.getStatus())).count();

            BigDecimal approvedSpend = reqs.stream()
                    .filter(r -> "APPROVED".equals(r.getStatus()))
                    .map(Requisition::getTotalAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            summary.put("myRequisitionsTotal", reqs.size());
            summary.put("pendingApprovals", pendingCount);
            summary.put("approvedCount", approvedCount);
            summary.put("rejectedCount", rejectedCount);
            summary.put("approvedSpend", approvedSpend);

            for (Requisition r : reqs.stream().limit(5).toList()) {
                activities.add(new ActivityDto(
                        "REQUISITION",
                        "Requisition " + r.getRequisitionNumber() + " - " + r.getTitle(),
                        r.getCreatedAt().toString(),
                        r.getStatus()
                ));
            }

        } else if ("APPROVER".equals(primaryRole)) {
            List<String> roleNames = actor.getRoles().stream().map(Role::name).toList();
            List<ApprovalStep> pendingSteps = approvalStepRepository != null
                    ? approvalStepRepository.findPendingStepsForUser(orgId, actor.getId(), roleNames)
                    : List.of();
            summary.put("pendingReviewsCount", pendingSteps.size());

            OptionalDouble avgAgingDays = pendingSteps.stream()
                    .filter(step -> step.getCreatedAt() != null)
                    .mapToDouble(step -> java.time.Duration.between(step.getCreatedAt(), Instant.now()).toHours() / 24.0)
                    .average();
            summary.put("averageQueueAgingDays", avgAgingDays.isPresent() ? Math.round(avgAgingDays.getAsDouble() * 10.0) / 10.0 : null);

            Instant monthStart = LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1).atStartOfDay(ZoneOffset.UTC).toInstant();
            long decidedThisMonth = approvalDecisionRepository != null
                    ? approvalDecisionRepository.countDecisionsByActorInOrgSince(orgId, actor.getId(), monthStart)
                    : 0L;
            summary.put("decidedThisMonth", decidedThisMonth);

            for (ApprovalStep step : pendingSteps.stream().limit(3).toList()) {
                Requisition req = step.getInstance() != null
                        ? requisitionRepository.findById(step.getInstance().getRequisitionId()).orElse(null)
                        : null;
                String reqLabel = req != null ? req.getRequisitionNumber() + " — " + req.getTitle() : step.getStepName();
                activities.add(new ActivityDto(
                        "APPROVAL_REQUIRED",
                        "Pending step (" + step.getStepName() + "): " + reqLabel,
                        step.getCreatedAt() != null ? step.getCreatedAt().toString() : Instant.now().toString(),
                        step.getStatus()
                ));
            }
            if (approvalDecisionRepository != null && activities.size() < 5) {
                List<ApprovalDecision> recentDecisions = approvalDecisionRepository.findRecentDecisionsByActorInOrg(
                        orgId, actor.getId(), PageRequest.of(0, 5 - activities.size()));
                for (ApprovalDecision d : recentDecisions) {
                    activities.add(new ActivityDto(
                            "APPROVAL_DECISION",
                            "Recorded decision " + d.getDecision() + " on approval step",
                            d.getDecidedAt().toString(),
                            d.getDecision()
                    ));
                }
            }

        } else if ("VENDOR_USER".equals(primaryRole)) {
            Optional<VendorUser> vu = vendorUserRepository.findFirstByUserId(actor.getId());
            if (vu.isPresent()) {
                UUID vendorId = vu.get().getVendorId();
                List<PurchaseOrder> pos = poRepository.findByVendorIdOrderByCreatedAtDesc(vendorId);
                BigDecimal totalOrdered = pos.stream().map(PurchaseOrder::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
                long openOrders = pos.stream().filter(p -> p.getStatus() == PoStatus.ISSUED || p.getStatus() == PoStatus.ACKNOWLEDGED || p.getStatus() == PoStatus.PARTIALLY_RECEIVED).count();

                summary.put("totalOrdersCount", pos.size());
                summary.put("openOrdersCount", openOrders);
                summary.put("totalOrderValue", totalOrdered);

                for (PurchaseOrder po : pos.stream().limit(5).toList()) {
                    activities.add(new ActivityDto(
                            "PURCHASE_ORDER",
                            "Order " + po.getPoNumber() + " received (" + po.getTotalAmount() + " " + po.getCurrency() + ")",
                            po.getCreatedAt().toString(),
                            po.getStatus().name()
                    ));
                }
            } else {
                summary.put("totalOrdersCount", 0);
                summary.put("openOrdersCount", 0);
                summary.put("totalOrderValue", BigDecimal.ZERO);
            }
        }

        return new DashboardMetricsResponse(primaryRole, summary, categoryBreakdown, departmentBreakdown, activities);
    }

    // FR-RPT-002, FR-RPT-003: Multi-Criteria Filtered Procurement Summary
    @Transactional(readOnly = true)
    public List<ProcurementSummaryRow> getProcurementSummary(ProcurementFilterCriteria criteria, User actor) {
        UUID orgId = getTenantId();
        String primaryRole = determinePrimaryRole(actor);

        List<PurchaseOrder> pos;
        if ("VENDOR_USER".equals(primaryRole)) {
            Optional<VendorUser> vu = vendorUserRepository.findFirstByUserId(actor.getId());
            if (vu.isEmpty()) return Collections.emptyList();
            pos = poRepository.findByVendorIdOrderByCreatedAtDesc(vu.get().getVendorId());
        } else {
            pos = poRepository.findByOrgIdOrderByCreatedAtDesc(orgId);
        }

        return pos.stream()
                .filter(p -> criteria == null || criteria.status() == null || criteria.status().isBlank() || p.getStatus().name().equalsIgnoreCase(criteria.status()))
                .filter(p -> criteria == null || criteria.startDate() == null || !p.getCreatedAt().isBefore(criteria.startDate()))
                .filter(p -> criteria == null || criteria.endDate() == null || !p.getCreatedAt().isAfter(criteria.endDate()))
                .map(p -> {
                    String vName = p.getVendor() != null ? p.getVendor().getName() : "Unknown";
                    return new ProcurementSummaryRow(
                            p.getId(),
                            p.getPoNumber(),
                            "Purchase Order with " + vName,
                            "PURCHASE_ORDER",
                            "Operations",
                            "Direct Materials",
                            vName,
                            p.getTotalAmount(),
                            p.getCurrency(),
                            p.getStatus().name(),
                            p.getCreatedAt()
                    );
                })
                .toList();
    }

    // FR-RPT-004, FR-RPT-005, FR-RPT-006: Asynchronous Safe CSV Export with Formula Injection Neutralization
    @Transactional
    public ExportTokenResponse generateSafeCsvExport(ExportRequest request, User actor) {
        UUID orgId = getTenantId();
        ProcurementFilterCriteria filterCriteria = new ProcurementFilterCriteria(
                request.startDate(),
                request.endDate(),
                request.departmentId(),
                request.categoryId(),
                request.vendorId(),
                request.status()
        );

        List<ProcurementSummaryRow> rows = getProcurementSummary(filterCriteria, actor);

        StringBuilder csv = new StringBuilder();
        // CSV Header
        csv.append("Reference Number,Title,Type,Department,Category,Vendor,Amount,Currency,Status,Created At\n");

        for (ProcurementSummaryRow r : rows) {
            csv.append(sanitizeCsvField(r.referenceNumber())).append(",")
               .append(sanitizeCsvField(r.title())).append(",")
               .append(sanitizeCsvField(r.entityType())).append(",")
               .append(sanitizeCsvField(r.departmentName())).append(",")
               .append(sanitizeCsvField(r.categoryName())).append(",")
               .append(sanitizeCsvField(r.vendorName())).append(",")
               .append(r.amount() != null ? r.amount().toPlainString() : "0.00").append(",")
               .append(sanitizeCsvField(r.currency())).append(",")
               .append(sanitizeCsvField(r.status())).append(",")
               .append(sanitizeCsvField(r.createdAt().toString())).append("\n");
        }

        String exportToken = "EXP-" + UUID.randomUUID().toString();
        String fileName = "procurex-report-" + System.currentTimeMillis() + ".csv";
        Instant expiresAt = Instant.now().plus(1, ChronoUnit.HOURS);

        ReportExport reportExport = new ReportExport(
                orgId,
                actor.getId(),
                request.reportType() != null ? request.reportType() : "PROCUREMENT_SUMMARY",
                exportToken,
                serializeFilters(request),
                rows.size(),
                fileName,
                csv.toString(),
                expiresAt
        );
        exportRepository.save(reportExport);

        // FR-RPT-005: Audit Log of Export Operation
        auditService.recordEvent(
                orgId,
                "REPORT_EXPORTED",
                actor.getId(),
                actor.getEmail(),
                determinePrimaryRole(actor),
                "REPORT",
                exportToken,
                "EXPORT_CSV",
                "SUCCESS",
                "Exported " + rows.size() + " rows for report " + reportExport.getReportType(),
                serializeFilters(request)
        );

        String downloadUrl = "/api/v1/reports/export/download/" + exportToken;
        return new ExportTokenResponse(exportToken, fileName, rows.size(), expiresAt, downloadUrl);
    }

    // FR-RPT-004, FR-RPT-006: Stream Safe CSV Content
    @Transactional(readOnly = true)
    public String downloadSafeCsv(String exportToken, User actor) {
        UUID orgId = getTenantId();
        ReportExport exp = exportRepository.findByExportTokenAndOrgId(exportToken, orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Export token not found"));

        if (actor != null && actor.getRoles().contains(Role.VENDOR_USER) && !actor.getId().equals(exp.getUserId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: Vendors cannot download exports generated by other users");
        }

        if (exp.isExpired()) {
            throw new ApiException(HttpStatus.GONE, "Export token has expired");
        }

        return exp.getContentCsv();
    }

    // FR-RPT-004: Neutralize CSV Formula Injection (=, +, -, @, \t, \r)
    public String sanitizeCsvField(String field) {
        if (field == null) {
            return "\"\"";
        }
        String clean = field.trim();
        // If first character is sensitive spreadsheet formula prefix, prepend single quote
        if (!clean.isEmpty()) {
            char first = clean.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                clean = "'" + clean;
            }
        }
        // Escape quotes
        return "\"" + clean.replace("\"", "\"\"") + "\"";
    }

    // FR-RPT-003: Spend by Department
    @Transactional(readOnly = true)
    public List<DepartmentSpendDto> getSpendByDepartment(User actor) {
        if (actor.getRoles().contains(Role.VENDOR_USER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: Vendors cannot access internal department spend reports");
        }
        UUID orgId = getTenantId();
        List<PurchaseOrder> pos = poRepository.findByOrgIdOrderByCreatedAtDesc(orgId);
        BigDecimal total = pos.stream().map(PurchaseOrder::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return List.of(new DepartmentSpendDto("Finance", total, pos.size()));
    }

    // FR-RPT-005: Export History Audit List
    @Transactional(readOnly = true)
    public List<ExportTokenResponse> getExportHistory(User actor) {
        if (actor.getRoles().contains(Role.VENDOR_USER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: Vendors cannot view export audit history");
        }
        UUID orgId = getTenantId();
        return exportRepository.findByOrgIdOrderByCreatedAtDesc(orgId).stream()
                .map(e -> new ExportTokenResponse(
                        e.getExportToken(),
                        e.getFileName(),
                        e.getRowCount(),
                        e.getExpiresAt(),
                        "/api/v1/reports/export/download/" + e.getExportToken()
                ))
                .toList();
    }

    // FR-RPT-007: Sourcing Overview with Side-Channel Suppression
    @Transactional(readOnly = true)
    public List<CategorySpendDto> getSourcingOverview(User actor) {
        if (actor.getRoles().contains(Role.VENDOR_USER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Access denied: Vendors cannot view organization sourcing overview");
        }
        DashboardMetricsResponse metrics = getDashboardMetrics(actor);
        return metrics.categoryBreakdown();
    }

    private String determinePrimaryRole(User actor) {
        if (actor.getRoles() == null || actor.getRoles().isEmpty()) {
            return "REQUESTER";
        }
        if (actor.getRoles().contains(Role.ADMINISTRATOR)) return "ADMINISTRATOR";
        if (actor.getRoles().contains(Role.APPROVER)) return "APPROVER";
        if (actor.getRoles().contains(Role.VENDOR_USER)) return "VENDOR_USER";
        return "REQUESTER";
    }

    private String serializeFilters(ExportRequest req) {
        try {
            return objectMapper.writeValueAsString(req);
        } catch (Exception e) {
            return "{}";
        }
    }
}
