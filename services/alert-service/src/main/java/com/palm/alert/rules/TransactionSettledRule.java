package com.palm.alert.rules;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.alert.model.AlertDraft;
import com.palm.alert.model.AlertType;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.TransactionStatusChanged;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Ledger transaction SETTLED: the money/securities actually moved.
 * Journal -> TRANSFER_SENT to the sender and TRANSFER_RECEIVED to the receiver;
 * ACH deposit -> TRANSFER_RECEIVED; ACH withdrawal -> TRANSFER_SENT.
 */
@Component
public class TransactionSettledRule extends TypedAlertRule<TransactionStatusChanged> {

    public TransactionSettledRule(ObjectMapper mapper) {
        super(mapper, TransactionStatusChanged.class, TransactionStatusChanged.TYPE);
    }

    @Override
    protected List<AlertDraft> apply(TransactionStatusChanged t, EventEnvelope event) {
        if (!"SETTLED".equals(t.status())) return List.of();
        String what = amount(t.quantity(), t.assetCode());
        String ref = t.orderRef();
        List<AlertDraft> drafts = new ArrayList<>();
        switch (t.orderType() == null ? "" : t.orderType()) {
            case "ACH_DEPOSIT" -> drafts.add(AlertDraft.forAccount(AlertType.TRANSFER_RECEIVED,
                    first(t.toAccountId(), t.fromAccountId()), ref,
                    "ACH deposit of " + what + " settled and was credited (" + ref + ")", ref));
            case "ACH_WITHDRAWAL" -> drafts.add(AlertDraft.forAccount(AlertType.TRANSFER_SENT,
                    first(t.fromAccountId(), t.toAccountId()), ref,
                    "ACH withdrawal of " + what + " settled to your bank (" + ref + ")", ref));
            default -> {
                if (t.fromAccountId() != null) {
                    drafts.add(AlertDraft.forAccount(AlertType.TRANSFER_SENT, t.fromAccountId(), ref,
                            "Sent " + what + " to account " + t.toAccountId() + " (" + ref + ")", ref));
                }
                if (t.toAccountId() != null) {
                    drafts.add(AlertDraft.forAccount(AlertType.TRANSFER_RECEIVED, t.toAccountId(), ref,
                            "Received " + what + " from account " + t.fromAccountId() + " (" + ref + ")", ref));
                }
            }
        }
        return drafts;
    }

    static Long first(Long a, Long b) {
        return a != null ? a : b;
    }
}
