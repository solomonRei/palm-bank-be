package com.palm.domain.ach;

/**
 * Lifecycle of a linked bank account (Alpaca ACH relationship + CANCELED).
 * QUEUED is reserved for external verification (Plaid); PENDING waits for micro-deposit confirmation.
 */
public enum BankRelationshipStatus {
    QUEUED,
    PENDING,
    APPROVED,
    REJECTED,
    CANCELED;

    public boolean isActive() {
        return this == PENDING || this == APPROVED || this == QUEUED;
    }
}
