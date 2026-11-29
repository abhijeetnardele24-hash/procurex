package com.procurex.admin.controller;

import com.procurex.admin.dto.AdminDataDtos.AdminDataPageResponse;
import com.procurex.admin.dto.AdminDataDtos.DataCenterSummaryResponse;
import com.procurex.admin.service.AdminDataCenterService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasRole('ADMINISTRATOR')")
@RequestMapping("/api/v1/admin/data")
public class AdminDataController {

    private final AdminDataCenterService dataCenterService;

    public AdminDataController(AdminDataCenterService dataCenterService) {
        this.dataCenterService = dataCenterService;
    }

    @GetMapping("/summary")
    public ResponseEntity<DataCenterSummaryResponse> getSummary() {
        return ResponseEntity.ok(dataCenterService.getSummary());
    }

    @GetMapping("/records")
    public ResponseEntity<AdminDataPageResponse> getRecords(
            @RequestParam(defaultValue = "USERS") String entity,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(dataCenterService.getRecords(entity, q, page, size));
    }
}
