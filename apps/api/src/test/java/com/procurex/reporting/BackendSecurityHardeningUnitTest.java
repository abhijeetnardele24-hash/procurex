package com.procurex.reporting;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurex.approval.controller.ApprovalController;
import com.procurex.approval.dto.ApprovalDtos.ApprovalDecisionRequest;
import com.procurex.approval.dto.ApprovalDtos.ApprovalStepResponse;
import com.procurex.approval.dto.ApprovalDtos.ApprovalTimelineResponse;
import com.procurex.approval.service.ApprovalService;
import com.procurex.audit.controller.AuditController;
import com.procurex.audit.domain.AuditEvent;
import com.procurex.audit.service.AuditService;
import com.procurex.common.context.TenantContext;
import com.procurex.common.error.ApiException;
import com.procurex.identity.domain.Role;
import com.procurex.identity.domain.User;
import com.procurex.order.domain.PoStatus;
import com.procurex.order.domain.PurchaseOrder;
import com.procurex.order.repository.PurchaseOrderRepository;
import com.procurex.reporting.dto.ReportingDtos.DashboardMetricsResponse;
import com.procurex.reporting.domain.ReportExport;
import com.procurex.reporting.repository.ReportExportRepository;
import com.procurex.reporting.service.ReportingService;
import com.procurex.requisition.repository.RequisitionRepository;
import com.procurex.vendor.repository.VendorUserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class BackendSecurityHardeningUnitTest {

    private UUID orgId;

    @BeforeEach
    void setUp() {
        orgId = UUID.randomUUID();
        TenantContext.setCurrentTenant(orgId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void reportingDoesNotReturnHardcodedFakeComplianceOrQueueMetrics() {
        ReportExportRepository exportRepo = Mockito.mock(ReportExportRepository.class);
        PurchaseOrderRepository poRepo = Mockito.mock(PurchaseOrderRepository.class);
        RequisitionRepository reqRepo = Mockito.mock(RequisitionRepository.class);
        VendorUserRepository vuRepo = Mockito.mock(VendorUserRepository.class);
        AuditService auditService = Mockito.mock(AuditService.class);
        com.procurex.approval.repository.ApprovalStepRepository stepRepo =
                Mockito.mock(com.procurex.approval.repository.ApprovalStepRepository.class);
        com.procurex.approval.repository.ApprovalDecisionRepository decisionRepo =
                Mockito.mock(com.procurex.approval.repository.ApprovalDecisionRepository.class);

        ReportingService reportingService = new ReportingService(
                exportRepo, poRepo, reqRepo, vuRepo, auditService, new ObjectMapper(), stepRepo, decisionRepo);

        when(poRepo.findByOrgIdOrderByCreatedAtDesc(orgId)).thenReturn(Collections.emptyList());
        when(stepRepo.findPendingStepsForUser(Mockito.eq(orgId), Mockito.any(), Mockito.anyList()))
                .thenReturn(Collections.emptyList());
        when(decisionRepo.countDecisionsByActorInOrgSince(Mockito.eq(orgId), Mockito.any(), Mockito.any()))
                .thenReturn(0L);
        when(decisionRepo.findRecentDecisionsByActorInOrg(Mockito.eq(orgId), Mockito.any(), Mockito.any()))
                .thenReturn(Collections.emptyList());

        User admin = new User(orgId, "admin@procurex.io", "h", "Ada", "Admin");
        admin.setId(UUID.randomUUID());
        admin.setRoles(Set.of(Role.ADMINISTRATOR));

        DashboardMetricsResponse adminMetrics = reportingService.getDashboardMetrics(admin);
        assertThat(adminMetrics.summaryCounters().get("complianceRate")).isNull();

        User approver = new User(orgId, "app@procurex.io", "h", "Alan", "Approver");
        approver.setId(UUID.randomUUID());
        approver.setRoles(Set.of(Role.APPROVER));

        DashboardMetricsResponse emptyApproverMetrics = reportingService.getDashboardMetrics(approver);
        assertThat(emptyApproverMetrics.summaryCounters().get("averageQueueAgingDays")).isNull();
        assertThat(emptyApproverMetrics.summaryCounters().get("decidedThisMonth")).isEqualTo(0L);

        // With real pending approval step created 4 days ago, aging is dynamically calculated
        com.procurex.approval.domain.ApprovalInstance instance = Mockito.mock(com.procurex.approval.domain.ApprovalInstance.class);
        when(instance.getRequisitionId()).thenReturn(UUID.randomUUID());
        com.procurex.approval.domain.ApprovalStep step = Mockito.mock(com.procurex.approval.domain.ApprovalStep.class);
        when(step.getCreatedAt()).thenReturn(Instant.now().minus(4, ChronoUnit.DAYS).minus(1, ChronoUnit.HOURS));
        when(step.getStepName()).thenReturn("Finance Review");
        when(step.getInstance()).thenReturn(instance);
        when(stepRepo.findPendingStepsForUser(Mockito.eq(orgId), Mockito.eq(approver.getId()), Mockito.anyList()))
                .thenReturn(List.of(step));

        DashboardMetricsResponse populatedApproverMetrics = reportingService.getDashboardMetrics(approver);
        assertThat((Double) populatedApproverMetrics.summaryCounters().get("averageQueueAgingDays"))
                .isEqualTo(4.0);
    }

    @Test
    void auditCsvExportNeutralizesSpreadsheetFormulaInjection() throws Exception {
        AuditService auditService = Mockito.mock(AuditService.class);
        AuditController controller = new AuditController(auditService);

        AuditEvent formulaEvent = new AuditEvent(
                orgId, "=CMD|' /C calc'!A0", UUID.randomUUID(), "+admin@procurex.io",
                "ADMINISTRATOR", "-SYSTEM", "@target1", "=SUM(1,2)", "SUCCESS",
                "=HYPERLINK(\"http://evil.com\",\"Click\")", "corr-1"
        );
        when(auditService.searchEvents(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(formulaEvent)));

        MockHttpServletResponse response = new MockHttpServletResponse();
        controller.exportAuditEvents(null, null, null, null, null, response);

        String csv = response.getContentAsString();
        assertThat(csv).contains("'=CMD|");
        assertThat(csv).contains("'+admin@procurex.io");
        assertThat(csv).contains("'-SYSTEM");
        assertThat(csv).contains("'@target1");
        assertThat(csv).contains("'=SUM(1 2)");
        assertThat(csv).contains("'=HYPERLINK(");
        // Header remains unprefixed
        assertThat(csv).startsWith("EventID,Timestamp,");
    }

    @Test
    void approvalControllerBlocksVendorUserFromTimelineAndDecisions() {
        ApprovalService approvalService = Mockito.mock(ApprovalService.class);
        ApprovalController controller = new ApprovalController(approvalService);

        User vendorUser = new User(orgId, "vendor@apex.io", "h", "Vic", "Vendor");
        vendorUser.setId(UUID.randomUUID());
        vendorUser.setRoles(Set.of(Role.VENDOR_USER));

        UUID reqId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();

        assertThatThrownBy(() -> controller.getApprovalTimeline(reqId, vendorUser))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> controller.recordDecision(taskId, new ApprovalDecisionRequest("APPROVE", "ok", null), vendorUser))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        // Requester can view timeline and invoke decision (so self-approval audit check runs in ApprovalService)
        User requester = new User(orgId, "req@procurex.io", "h", "Rachel", "Requester");
        requester.setId(UUID.randomUUID());
        requester.setRoles(Set.of(Role.REQUESTER));

        ApprovalTimelineResponse mockTimeline = Mockito.mock(ApprovalTimelineResponse.class);
        ApprovalStepResponse mockStep = Mockito.mock(ApprovalStepResponse.class);
        when(approvalService.getApprovalTimeline(reqId)).thenReturn(mockTimeline);
        when(approvalService.recordDecision(eq(taskId), any(), eq(requester))).thenReturn(mockStep);

        assertThat(controller.getApprovalTimeline(reqId, requester).getBody()).isSameAs(mockTimeline);
        assertThat(controller.recordDecision(taskId, new ApprovalDecisionRequest("APPROVE", "self", null), requester).getBody()).isSameAs(mockStep);
    }

    @Test
    void reportingBlocksVendorFromDownloadingOtherUsersExportToken() {
        ReportExportRepository exportRepo = Mockito.mock(ReportExportRepository.class);
        PurchaseOrderRepository poRepo = Mockito.mock(PurchaseOrderRepository.class);
        RequisitionRepository reqRepo = Mockito.mock(RequisitionRepository.class);
        VendorUserRepository vuRepo = Mockito.mock(VendorUserRepository.class);
        AuditService auditService = Mockito.mock(AuditService.class);

        ReportingService reportingService = new ReportingService(
                exportRepo, poRepo, reqRepo, vuRepo, auditService, new ObjectMapper());

        UUID adminId = UUID.randomUUID();
        ReportExport adminExport = new ReportExport(
                orgId, adminId, "PROCUREMENT_SUMMARY", "tok-123", "{}", 2,
                "report.csv", "a,b\n1,2\n", Instant.now().plus(10, ChronoUnit.MINUTES));
        when(exportRepo.findByExportTokenAndOrgId("tok-123", orgId)).thenReturn(Optional.of(adminExport));

        User vendorUser = new User(orgId, "vendor@apex.io", "h", "Vic", "Vendor");
        vendorUser.setId(UUID.randomUUID());
        vendorUser.setRoles(Set.of(Role.VENDOR_USER));

        assertThatThrownBy(() -> reportingService.downloadSafeCsv("tok-123", vendorUser))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }
}
