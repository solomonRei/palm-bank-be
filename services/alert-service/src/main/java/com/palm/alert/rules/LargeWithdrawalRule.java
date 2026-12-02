package com.palm.alert.rules;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.alert.model.AlertDraft;
import com.palm.alert.model.AlertType;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.OrderStatusChanged;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/** ACH withdrawal queued for at least {@code palm.alerts.large-withdrawal} -> warn the account (fraud signal). */
@Component
public class LargeWithdrawalRule extends TypedAlertRule<OrderStatusChanged> {

    private final BigDecimal threshold;

    public LargeWithdrawalRule(ObjectMapper mapper, @Value("${palm.alerts.large-withdrawal:10000}") BigDecimal threshold) {
        super(mapper, OrderStatusChanged.class, OrderStatusChanged.TYPE);
        this.threshold = threshold;
    }

    @Override
    protected List<AlertDraft> apply(OrderStatusChanged o, EventEnvelope event) {
        if (!"QUEUED".equals(o.status()) || !"ACH_WITHDRAWAL".equals(o.orderType())
                || o.quantity() == null || o.quantity().compareTo(threshold) < 0) {
            return List.of();
        }
        Long account = TransactionSettledRule.first(o.fromAccountId(), o.toAccountId());
        return List.of(AlertDraft.forAccount(AlertType.LARGE_WITHDRAWAL, account, o.orderRef(),
                "A withdrawal of " + amount(o.quantity(), o.assetCode()) + " to your bank was requested by "
                        + o.createdBy() + " (" + o.orderRef() + "). If this was not you, contact support.", o.orderRef()));
    }
}
