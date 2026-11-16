package com.palm.domain.order;

import com.palm.domain.ach.AchDirection;
import com.palm.domain.model.AssetType;

/** Kind of money movement an order performs (Alpaca: JNLC, JNLS, ACH INCOMING / OUTGOING). */
public enum OrderType {
    JOURNAL_CASH,
    JOURNAL_SECURITIES,
    ACH_DEPOSIT,
    ACH_WITHDRAWAL;

    public boolean isAch() {
        return this == ACH_DEPOSIT || this == ACH_WITHDRAWAL;
    }

    public static OrderType journalOf(AssetType assetType) {
        return assetType == AssetType.SECURITY ? JOURNAL_SECURITIES : JOURNAL_CASH;
    }

    public static OrderType achOf(AchDirection direction) {
        return direction == AchDirection.INCOMING ? ACH_DEPOSIT : ACH_WITHDRAWAL;
    }

    public AchDirection achDirection() {
        if (!isAch()) {
            throw new IllegalStateException(this + " is not an ACH order");
        }
        return this == ACH_DEPOSIT ? AchDirection.INCOMING : AchDirection.OUTGOING;
    }
}
