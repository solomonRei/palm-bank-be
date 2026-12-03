package com.palm.alert.service;

import com.palm.alert.model.AlertDraft;
import com.palm.alert.model.AlertStatus;
import com.palm.alert.model.AlertType;
import com.palm.alert.persistence.AlertEntity;
import com.palm.alert.persistence.AlertRepository;
import com.palm.alert.persistence.TrackedOrderEntity;
import com.palm.alert.persistence.TrackedOrderRepository;
import com.palm.messaging.contract.Contracts.OrderStatusChanged;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * SLA watch for TRANSFER_DELAYED: an order that stays queued/processing longer than its SLA
 * (journal vs ACH) raises an alert to both sides; the alert resolves itself when the order ends.
 */
@Slf4j
@Service
public class OrderSlaTracker {

    static final Set<String> TERMINAL = Set.of("COMPLETED", "REJECTED", "RETURNED", "CANCELED", "FAILED", "INELIGIBLE");

    private final TrackedOrderRepository orders;
    private final AlertRepository alerts;
    private final AlertRaiser raiser;
    private final Duration journalSla;
    private final Duration achSla;

    public OrderSlaTracker(TrackedOrderRepository orders, AlertRepository alerts, AlertRaiser raiser,
                           @Value("${palm.alerts.sla.journal-seconds:30}") long journalSeconds,
                           @Value("${palm.alerts.sla.ach-seconds:90}") long achSeconds) {
        this.orders = orders;
        this.alerts = alerts;
        this.raiser = raiser;
        this.journalSla = Duration.ofSeconds(journalSeconds);
        this.achSla = Duration.ofSeconds(achSeconds);
    }

    /** Called for every OrderStatusChanged, inside the consumer transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void track(OrderStatusChanged e, Instant receivedAt) {
        if (e.orderRef() == null) return;
        TrackedOrderEntity o = orders.findById(e.orderRef()).orElseGet(() -> {
            TrackedOrderEntity n = new TrackedOrderEntity();
            n.setOrderRef(e.orderRef());
            return n;
        });
        if (o.isTerminal()) return; // late or out-of-order event after the end
        Instant at = e.occurredAt() != null ? e.occurredAt() : receivedAt;
        o.setOrderId(e.orderId());
        o.setOrderType(e.orderType());
        o.setStatus(e.status());
        o.setFromAccountId(e.fromAccountId());
        o.setToAccountId(e.toAccountId());
        o.setAssetCode(e.assetCode());
        o.setQuantity(e.quantity());
        o.setLastStatusAt(at);
        if (o.getQueuedAt() == null && ("QUEUED".equals(e.status()) || "PROCESSING".equals(e.status()))) {
            o.setQueuedAt(at);
        }
        if (TERMINAL.contains(e.status())) {
            o.setTerminal(true);
            resolveDelayed(e.orderRef(), receivedAt);
        }
        orders.save(o);
    }

    /** One SLA pass at {@code now}; returns the number of alerts raised. Public for tests. */
    @Transactional
    public int checkSla(Instant now) {
        int raised = 0;
        for (TrackedOrderEntity o : orders.findOpenNotAlerted()) {
            Duration sla = o.getOrderType() != null && o.getOrderType().startsWith("ACH_") ? achSla : journalSla;
            Duration waited = Duration.between(o.getQueuedAt(), now);
            if (waited.compareTo(sla) <= 0) continue;
            String message = "Transfer " + o.getOrderRef() + " of "
                    + (o.getQuantity() == null ? "?" : o.getQuantity().stripTrailingZeros().toPlainString()) + " "
                    + (o.getAssetCode() == null ? "" : o.getAssetCode()) + " is still " + o.getStatus()
                    + " after " + waited.toSeconds() + "s (SLA " + sla.toSeconds() + "s)";
            List<Long> accounts = new ArrayList<>();
            if (o.getFromAccountId() != null) accounts.add(o.getFromAccountId());
            if (o.getToAccountId() != null && !accounts.contains(o.getToAccountId())) accounts.add(o.getToAccountId());
            for (Long account : accounts) {
                if (raiser.raise(AlertDraft.forAccount(AlertType.TRANSFER_DELAYED, account, o.getOrderRef(), message,
                        o.getOrderRef()), "sla-check").isPresent()) {
                    raised++;
                }
            }
            o.setDelayAlerted(true);
        }
        return raised;
    }

    private void resolveDelayed(String orderRef, Instant now) {
        for (AlertEntity a : alerts.findByOrderRefAndTypeAndStatusNot(orderRef, AlertType.TRANSFER_DELAYED, AlertStatus.RESOLVED)) {
            a.setStatus(AlertStatus.RESOLVED);
            a.setResolvedAt(now);
            log.info("TRANSFER_DELAYED alert {} for {} resolved", a.getId(), orderRef);
        }
    }
}
