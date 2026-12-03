package com.palm.alert.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;

/** Runs the SLA check periodically; disable with {@code palm.alerts.sla.enabled=false}. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "palm.alerts.sla.enabled", havingValue = "true", matchIfMissing = true)
public class SlaScheduler {

    private final OrderSlaTracker tracker;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${palm.alerts.sla.check-interval-ms:5000}")
    public void tick() {
        tracker.checkSla(clock.instant());
    }
}
