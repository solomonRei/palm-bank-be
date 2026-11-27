package com.palm.portfolio.ledger;

import com.palm.messaging.Topology;
import com.palm.messaging.contract.Contracts.TransactionStatusChanged;
import com.palm.messaging.outbox.OutboxWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Locale;

/** Every status change goes to the outbox in the same transaction: {@code transaction.<status>}. */
@Component
@RequiredArgsConstructor
public class TransactionEvents {

    private final OutboxWriter outbox;

    public void statusChanged(PortfolioTransactionEntity t, TransactionStatus previous) {
        TransactionStatusChanged payload = new TransactionStatusChanged(t.getId(), t.getOrderId(), t.getOrderRef(),
                t.getOrderType().name(), t.getStatus().name(), previous == null ? null : previous.name(),
                t.getFromAccountId(), t.getToAccountId(), t.getAssetCode(), t.getQuantity(), t.getReasonCode(),
                t.getReason(), t.getExpectedSettlementAt(), t.getUpdatedAt());
        outbox.enqueue(Topology.EVENTS, Topology.RK_TRANSACTION + t.getStatus().name().toLowerCase(Locale.ROOT),
                TransactionStatusChanged.TYPE, t.getOrderRef(), payload);
    }
}
