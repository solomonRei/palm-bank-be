package com.palm.portfolio.ledger;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs the journal settlement every second; {@code palm.journal.settlement.enabled=false} switches it off (tests). */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "palm.journal.settlement.enabled", havingValue = "true", matchIfMissing = true)
public class JournalSettlementScheduler {

    private final JournalSettlementService settlement;

    @Scheduled(fixedDelayString = "${palm.journal.settlement-interval-ms:1000}")
    public void tick() {
        settlement.settleDueNow();
    }
}
