package com.procurex.audit.controller;

import com.procurex.audit.domain.AuditEvent;
import com.procurex.audit.service.AuditService;
import com.procurex.common.context.TenantContext;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.PrintWriter;
import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping({"/api/v1/audit-events", "/api/v1/audit/events", "/api/v1/audit"})
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<Page<AuditEvent>> searchAuditEvents(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromTime,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toTime,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        UUID orgId = TenantContext.getCurrentTenant();
        PageRequest pageRequest = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "serverTimestamp"));
        Page<AuditEvent> results = auditService.searchEvents(orgId, eventType, targetType, targetId, fromTime, toTime, pageRequest);
        return ResponseEntity.ok(results);
    }

    @GetMapping("/export")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public void exportAuditEvents(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromTime,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toTime,
            HttpServletResponse response
    ) throws IOException {
        UUID orgId = TenantContext.getCurrentTenant();
        PageRequest pageRequest = PageRequest.of(0, 1000, Sort.by(Sort.Direction.DESC, "serverTimestamp"));
        Page<AuditEvent> events = auditService.searchEvents(orgId, eventType, targetType, targetId, fromTime, toTime, pageRequest);

        response.setContentType("text/csv; charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"audit_events_export.csv\"");

        PrintWriter writer = response.getWriter();
        writer.println("EventID,Timestamp,EventType,ActorEmail,ActingRole,TargetType,TargetID,Action,Outcome,Summary");

        for (AuditEvent e : events) {
            writer.printf("%s,%s,%s,%s,%s,%s,%s,%s,%s,\"%s\"%n",
                    e.getId(),
                    e.getServerTimestamp(),
                    escapeCsv(e.getEventType()),
                    escapeCsv(e.getActorEmail()),
                    escapeCsv(e.getActingRole()),
                    escapeCsv(e.getTargetType()),
                    escapeCsv(e.getTargetId()),
                    escapeCsv(e.getAction()),
                    escapeCsv(e.getOutcome()),
                    sanitizeCsvFormula(e.getSummary()).replace("\"", "\"\"")
            );
        }
        writer.flush();
    }

    private String escapeCsv(String val) {
        return sanitizeCsvFormula(val).replace(",", " ").replace("\"", "\"\"");
    }

    private String sanitizeCsvFormula(String val) {
        if (val == null || val.isEmpty()) {
            return "";
        }
        char c = val.charAt(0);
        if (c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r') {
            return "'" + val;
        }
        return val;
    }
}
