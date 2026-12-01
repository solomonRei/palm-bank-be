package com.palm.eligibility.listener;

import com.palm.domain.event.TransferEvent;
import com.palm.domain.event.TransferEventListener;
import com.palm.domain.event.TransferStatistics;
import com.palm.domain.model.Decision;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Observer: in-memory demo statistics. Non-critical - its failure never breaks a transfer.
 * Counters are updated only AFTER the business transaction commits, so a rolled-back
 * operation is never counted.
 */
@Component
public class StatisticsListener implements TransferEventListener {

    private final AtomicLong created = new AtomicLong();
    private final AtomicLong checks = new AtomicLong();
    private final AtomicLong eligible = new AtomicLong();
    private final AtomicLong ineligible = new AtomicLong();
    private final AtomicLong approved = new AtomicLong();
    private final AtomicLong executed = new AtomicLong();
    private final AtomicLong rejected = new AtomicLong();
    private final Map<String, AtomicLong> checksByAssetType = new ConcurrentHashMap<>();

    @Override
    public void onEvent(TransferEvent event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    count(event);
                }
            });
        } else {
            count(event);
        }
    }

    private void count(TransferEvent event) {
        switch (event.type()) {
            case TRANSFER_CREATED, TRANSFER_CREATED_FROM_TEMPLATE -> created.incrementAndGet();
            case ELIGIBILITY_CHECKED -> {
                checks.incrementAndGet();
                (event.decision() == Decision.ELIGIBLE ? eligible : ineligible).incrementAndGet();
                String type = event.assetType() == null ? "UNKNOWN" : event.assetType().name();
                checksByAssetType.computeIfAbsent(type, k -> new AtomicLong()).incrementAndGet();
            }
            case TRANSFER_APPROVED -> approved.incrementAndGet();
            case TRANSFER_EXECUTED, ORDER_SUBMITTED -> executed.incrementAndGet();
            case EXECUTION_REJECTED -> rejected.incrementAndGet();
            default -> { /* template events are not counted */ }
        }
    }

    public TransferStatistics snapshot() {
        Map<String, Long> byType = new TreeMap<>();
        checksByAssetType.forEach((k, v) -> byType.put(k, v.get()));
        return new TransferStatistics(created.get(), checks.get(), eligible.get(), ineligible.get(),
                approved.get(), executed.get(), rejected.get(), byType);
    }

    @Override
    public String name() {
        return "StatisticsListener";
    }
}
