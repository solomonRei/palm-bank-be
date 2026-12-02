package com.palm.alert.model;

import java.util.Objects;

/**
 * What a rule wants to raise. The {@code dedupKey} makes raising idempotent: the same business
 * fact (e.g. {@code TRANSFER_RECEIVED:ORD-15:2}) never produces two alerts.
 *
 * @param accountId recipient account (null for party-level alerts)
 * @param partyId   recipient party (party-level alerts such as changed contact details)
 */
public record AlertDraft(AlertType type, Long accountId, Long partyId, String orderRef, String message,
                         String dedupKey) {

    public AlertDraft {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(message, "message");
        Objects.requireNonNull(dedupKey, "dedupKey");
        if (accountId == null && partyId == null) {
            throw new IllegalArgumentException("An alert needs a recipient account or party");
        }
    }

    public static AlertDraft forAccount(AlertType type, Long accountId, String orderRef, String message, String fact) {
        return new AlertDraft(type, accountId, null, orderRef, message, type + ":" + fact + ":" + accountId);
    }

    public static AlertDraft forParty(AlertType type, Long partyId, String message, String fact) {
        return new AlertDraft(type, null, partyId, null, message, type + ":" + fact + ":party-" + partyId);
    }
}
