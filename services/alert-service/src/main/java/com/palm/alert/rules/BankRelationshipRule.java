package com.palm.alert.rules;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.alert.model.AlertDraft;
import com.palm.alert.model.AlertType;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.BankRelationshipChanged;
import org.springframework.stereotype.Component;

import java.util.List;

/** Bank (ACH) link APPROVED -> NEW_BANK_LINKED (security); REJECTED -> BANK_LINK_REJECTED. */
@Component
public class BankRelationshipRule extends TypedAlertRule<BankRelationshipChanged> {

    public BankRelationshipRule(ObjectMapper mapper) {
        super(mapper, BankRelationshipChanged.class, BankRelationshipChanged.TYPE);
    }

    @Override
    protected List<AlertDraft> apply(BankRelationshipChanged b, EventEnvelope event) {
        String bank = (b.bankName() == null ? "bank" : b.bankName()) + " ****" + (b.accountLast4() == null ? "" : b.accountLast4());
        String fact = "bank-" + b.relationshipId();
        return switch (b.status() == null ? "" : b.status()) {
            case "APPROVED" -> List.of(AlertDraft.forAccount(AlertType.NEW_BANK_LINKED, b.accountId(), null,
                    "Bank account " + bank + " is now linked for ACH transfers. If you did not add it, contact support.", fact));
            case "REJECTED" -> List.of(AlertDraft.forAccount(AlertType.BANK_LINK_REJECTED, b.accountId(), null,
                    "Bank account " + bank + " could not be linked (owner name mismatch or failed verification)", fact));
            default -> List.of();
        };
    }
}
