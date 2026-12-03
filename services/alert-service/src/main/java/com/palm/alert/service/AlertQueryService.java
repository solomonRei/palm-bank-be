package com.palm.alert.service;

import com.palm.alert.model.AlertStatus;
import com.palm.alert.model.AlertType;
import com.palm.alert.model.Severity;
import com.palm.alert.persistence.AlertDeliveryRepository;
import com.palm.alert.persistence.AlertEntity;
import com.palm.alert.persistence.AlertRepository;
import com.palm.alert.web.AlertView;
import com.palm.alert.web.error.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Read side and acknowledgement of alerts. */
@Service
@RequiredArgsConstructor
public class AlertQueryService {

    private final AlertRepository alerts;
    private final AlertDeliveryRepository deliveries;
    private final Clock clock;

    public record Summary(long total, long open, Map<String, Long> byType, Map<String, Long> byStatus,
                          Map<String, Long> bySeverity) {
    }

    @Transactional(readOnly = true)
    public List<AlertView> list(Long accountId, AlertType type, AlertStatus status, Severity severity) {
        Specification<AlertEntity> spec = Specification.where(eq("accountId", accountId))
                .and(eq("type", type)).and(eq("status", status)).and(eq("severity", severity));
        return alerts.findAll(spec, Sort.by(Sort.Direction.DESC, "id")).stream()
                .map(a -> AlertView.of(a, null)).toList();
    }

    @Transactional(readOnly = true)
    public AlertView get(Long id) {
        AlertEntity a = find(id);
        return AlertView.of(a, deliveries.findByAlertIdOrderByIdAsc(id));
    }

    @Transactional
    public AlertView acknowledge(Long id, String by) {
        AlertEntity a = find(id);
        if (a.getStatus() != AlertStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "ALERT_NOT_OPEN",
                    "Alert " + id + " is " + a.getStatus() + " and cannot be acknowledged");
        }
        a.setStatus(AlertStatus.ACKNOWLEDGED);
        a.setAcknowledgedBy(by);
        a.setAcknowledgedAt(clock.instant());
        return AlertView.of(a, deliveries.findByAlertIdOrderByIdAsc(id));
    }

    @Transactional(readOnly = true)
    public Summary summary() {
        List<AlertEntity> all = alerts.findAll();
        Map<String, Long> byType = new TreeMap<>();
        Map<String, Long> byStatus = new TreeMap<>();
        Map<String, Long> bySeverity = new TreeMap<>();
        for (AlertEntity a : all) {
            byType.merge(a.getType().name(), 1L, Long::sum);
            byStatus.merge(a.getStatus().name(), 1L, Long::sum);
            bySeverity.merge(a.getSeverity().name(), 1L, Long::sum);
        }
        return new Summary(all.size(), byStatus.getOrDefault(AlertStatus.OPEN.name(), 0L), byType, byStatus, bySeverity);
    }

    private AlertEntity find(Long id) {
        return alerts.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "ALERT_NOT_FOUND", "Alert " + id + " not found"));
    }

    private static Specification<AlertEntity> eq(String field, Object value) {
        return value == null ? null : (root, q, cb) -> cb.equal(root.get(field), value);
    }
}
