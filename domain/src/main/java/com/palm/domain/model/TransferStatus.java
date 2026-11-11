package com.palm.domain.model;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Lifecycle of a transfer request. Allowed transitions are fixed here and covered by tests:
 * <pre>
 * DRAFT      -> ELIGIBLE | INELIGIBLE
 * INELIGIBLE -> ELIGIBLE | INELIGIBLE      (re-check after test data changed)
 * ELIGIBLE   -> ELIGIBLE | INELIGIBLE | COMPLETED
 * COMPLETED  -> (terminal, never executed again)
 * </pre>
 */
public enum TransferStatus {
    DRAFT,
    ELIGIBLE,
    INELIGIBLE,
    COMPLETED;

    private static final Map<TransferStatus, Set<TransferStatus>> ALLOWED = Map.of(
            DRAFT, EnumSet.of(ELIGIBLE, INELIGIBLE),
            INELIGIBLE, EnumSet.of(ELIGIBLE, INELIGIBLE),
            ELIGIBLE, EnumSet.of(ELIGIBLE, INELIGIBLE, COMPLETED),
            COMPLETED, EnumSet.noneOf(TransferStatus.class));

    public boolean canTransitionTo(TransferStatus target) {
        return ALLOWED.get(this).contains(target);
    }

    public void assertCanTransitionTo(TransferStatus target) {
        if (!canTransitionTo(target)) {
            throw new IllegalStatusTransitionException(this, target);
        }
    }

    public boolean isTerminal() {
        return ALLOWED.get(this).isEmpty();
    }
}
