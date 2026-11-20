package com.palm.api.controller;

import com.palm.api.responses.AuditEventResponse;
import com.palm.domain.AuditService;
import com.palm.domain.MetricsService;
import com.palm.domain.event.TransferStatistics;
import com.palm.domain.port.AccountSourceMetrics;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@Tag(name = "4. Audit and metrics", description = "Audit log (Observer) and demo metrics (Decorator, Observer)")
public class AuditAndMetricsController {

    private final AuditService auditService;
    private final MetricsService metricsService;

    @Operation(summary = "Audit log, newest first (optionally for one transfer)")
    @GetMapping("/api/audit-events")
    public List<AuditEventResponse> auditEvents(@RequestParam(name = "transferId", required = false) Long transferId) {
        return auditService.getEvents(transferId).stream().map(AuditEventResponse::from).toList();
    }

    @Operation(summary = "Metrics of the account data source collected by AccountMetricsDecorator")
    @GetMapping("/api/metrics/account-source")
    public AccountSourceMetrics accountSourceMetrics() {
        return metricsService.accountSourceMetrics();
    }

    @Operation(summary = "Transfer statistics collected by StatisticsListener")
    @GetMapping("/api/metrics/transfer-statistics")
    public TransferStatistics transferStatistics() {
        return metricsService.transferStatistics();
    }
}
