package com.palm.eligibility.web;

import com.palm.domain.event.TransferStatistics;
import com.palm.eligibility.listener.StatisticsListener;
import com.palm.eligibility.persistence.AuditEventRepository;
import com.palm.eligibility.web.dto.Dtos.AuditView;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.view.RedirectView;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class AuditController {

    private final AuditEventRepository audit;
    private final StatisticsListener statistics;

    @GetMapping("/api/audit-events")
    public List<AuditView> auditEvents() {
        return audit.findAllByOrderByIdDesc().stream()
                .map(a -> new AuditView(a.getId(), a.getTransferId(), a.getAction(), a.getDescription(), a.getOccurredAt()))
                .toList();
    }

    @GetMapping("/api/metrics/transfer-statistics")
    public TransferStatistics statistics() {
        return statistics.snapshot();
    }

    @GetMapping("/")
    public RedirectView root() {
        return new RedirectView("/swagger-ui.html");
    }
}
