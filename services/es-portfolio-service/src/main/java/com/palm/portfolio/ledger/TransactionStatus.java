package com.palm.portfolio.ledger;

import java.util.EnumSet;
import java.util.Set;

/**
 * PATTERN: State (as a transition table). Movement in the books, one per order:
 * <pre>
 * PENDING ──> SENT_TO_CLEARING ──> SETTLED ──(late ACH return)──> RETURNED
 *    │               └──────────> RETURNED
 *    └──> SETTLED | REJECTED | FAILED
 * </pre>
 */
public enum TransactionStatus {
    PENDING, SENT_TO_CLEARING, SETTLED, RETURNED, REJECTED, FAILED;

    public Set<TransactionStatus> next() {
        return switch (this) {
            case PENDING -> EnumSet.of(SENT_TO_CLEARING, SETTLED, REJECTED, FAILED);
            case SENT_TO_CLEARING -> EnumSet.of(SETTLED, RETURNED, FAILED);
            case SETTLED -> EnumSet.of(RETURNED);
            case RETURNED, REJECTED, FAILED -> EnumSet.noneOf(TransactionStatus.class);
        };
    }

    public boolean canMoveTo(TransactionStatus target) {
        return next().contains(target);
    }

    public boolean isOpen() {
        return this == PENDING || this == SENT_TO_CLEARING;
    }
}
