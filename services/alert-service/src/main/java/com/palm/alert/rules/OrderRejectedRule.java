package com.palm.alert.rules;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.alert.model.AlertDraft;
import com.palm.alert.model.AlertType;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.OrderStatusChanged;
import org.springframework.stereotype.Component;

import java.util.List;

/** Order REJECTED (business refusal during processing) or FAILED (technical) -> tell the sender. */
@Component
public class OrderRejectedRule extends TypedAlertRule<OrderStatusChanged> {

    public OrderRejectedRule(ObjectMapper mapper) {
        super(mapper, OrderStatusChanged.class, OrderStatusChanged.TYPE);
    }

    @Override
    protected List<AlertDraft> apply(OrderStatusChanged o, EventEnvelope event) {
        if (!"REJECTED".equals(o.status()) && !"FAILED".equals(o.status())) return List.of();
        Long sender = "ACH_DEPOSIT".equals(o.orderType())
                ? TransactionSettledRule.first(o.toAccountId(), o.fromAccountId())
                : TransactionSettledRule.first(o.fromAccountId(), o.toAccountId());
        String why = o.reasonCode() == null ? "" : ": " + o.reasonCode() + (o.reason() == null ? "" : " - " + o.reason());
        String message = "Transfer " + o.orderRef() + " of " + amount(o.quantity(), o.assetCode()) + " was "
                + o.status().toLowerCase() + why;
        return List.of(AlertDraft.forAccount(AlertType.TRANSFER_REJECTED, sender, o.orderRef(), message, o.orderRef()));
    }
}
