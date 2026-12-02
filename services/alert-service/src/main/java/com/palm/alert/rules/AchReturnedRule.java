package com.palm.alert.rules;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.alert.model.AlertDraft;
import com.palm.alert.model.AlertType;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.TransactionStatusChanged;
import org.springframework.stereotype.Component;

import java.util.List;

/** Ledger transaction RETURNED: the bank returned an ACH entry (NACHA code R01, R02, ...). */
@Component
public class AchReturnedRule extends TypedAlertRule<TransactionStatusChanged> {

    public AchReturnedRule(ObjectMapper mapper) {
        super(mapper, TransactionStatusChanged.class, TransactionStatusChanged.TYPE);
    }

    @Override
    protected List<AlertDraft> apply(TransactionStatusChanged t, EventEnvelope event) {
        if (!"RETURNED".equals(t.status())) return List.of();
        boolean deposit = "ACH_DEPOSIT".equals(t.orderType());
        Long account = deposit ? TransactionSettledRule.first(t.toAccountId(), t.fromAccountId())
                : TransactionSettledRule.first(t.fromAccountId(), t.toAccountId());
        String code = t.reasonCode() == null ? "" : t.reasonCode() + " ";
        String reason = t.reason() == null ? "" : t.reason();
        String message = "ACH " + (deposit ? "deposit" : "withdrawal") + " of " + amount(t.quantity(), t.assetCode())
                + " was returned by the bank: " + (code + reason).trim()
                + (deposit ? "" : "; the money is back in your account") + " (" + t.orderRef() + ")";
        return List.of(AlertDraft.forAccount(AlertType.ACH_RETURNED, account, t.orderRef(), message, t.orderRef()));
    }
}
