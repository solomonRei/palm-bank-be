package com.palm.portfolio.ledger;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs the ACH clearing every second; {@code palm.ach.clearing.enabled=false} switches it off (tests). */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "palm.ach.clearing.enabled", havingValue = "true", matchIfMissing = true)
public class AchClearingScheduler {

    private final AchClearingService clearing;

    @Scheduled(fixedDelayString = "${palm.ach.clearing-interval-ms:1000}")
    public void tick() {
        clearing.clearDueNow();
    }
}
