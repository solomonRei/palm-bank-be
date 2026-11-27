package com.palm.portfolio.ledger;

import java.util.Arrays;
import java.util.Optional;

/** Order types executed by the ledger: journals (JNLC/JNLS) between accounts and ACH to/from a bank. */
public enum OrderType {
    JOURNAL_CASH, JOURNAL_SECURITIES, ACH_DEPOSIT, ACH_WITHDRAWAL;

    public boolean isJournal() {
        return this == JOURNAL_CASH || this == JOURNAL_SECURITIES;
    }

    public boolean isAch() {
        return !isJournal();
    }

    public static Optional<OrderType> parse(String value) {
        return Arrays.stream(values()).filter(t -> t.name().equalsIgnoreCase(value)).findFirst();
    }
}
