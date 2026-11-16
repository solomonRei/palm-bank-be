package com.palm.domain.order;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Lifecycle of a client order (EligibilityService). State machine:
 * <pre>
 * DRAFT -check-> ELIGIBLE | INELIGIBLE  (re-check allowed between them)
 * ELIGIBLE -submit-> QUEUED -> PROCESSING -> COMPLETED -(late ACH return)-> RETURNED
 *                      |            |-> REJECTED (business refusal while executing)
 *                      |-> REJECTED / FAILED (technical error, DLQ)
 * DRAFT / ELIGIBLE / INELIGIBLE -cancel-> CANCELED
 * </pre>
 * Once QUEUED the order belongs to the execution side and can no longer be canceled by the client.
 */
public enum OrderStatus {
    DRAFT,
    ELIGIBLE,
    INELIGIBLE,
    QUEUED,
    PROCESSING,
    COMPLETED,
    REJECTED,
    RETURNED,
    CANCELED,
    FAILED;

    private static final Map<OrderStatus, Set<OrderStatus>> NEXT = Map.of(
            DRAFT, EnumSet.of(ELIGIBLE, INELIGIBLE, CANCELED),
            ELIGIBLE, EnumSet.of(ELIGIBLE, INELIGIBLE, QUEUED, CANCELED),
            INELIGIBLE, EnumSet.of(ELIGIBLE, INELIGIBLE, CANCELED),
            QUEUED, EnumSet.of(PROCESSING, COMPLETED, REJECTED, FAILED),
            PROCESSING, EnumSet.of(PROCESSING, COMPLETED, REJECTED, FAILED),
            COMPLETED, EnumSet.of(RETURNED),
            REJECTED, EnumSet.noneOf(OrderStatus.class),
            RETURNED, EnumSet.noneOf(OrderStatus.class),
            CANCELED, EnumSet.noneOf(OrderStatus.class),
            FAILED, EnumSet.noneOf(OrderStatus.class));

    public boolean canTransitionTo(OrderStatus target) {
        return NEXT.get(this).contains(target);
    }

    public void assertCanTransitionTo(OrderStatus target) {
        if (!canTransitionTo(target)) {
            throw new IllegalOrderTransitionException(this, target);
        }
    }

    /** The client may still change its mind: nothing has been sent for execution. */
    public boolean isCancelable() {
        return this == DRAFT || this == ELIGIBLE || this == INELIGIBLE;
    }

    /** Eligibility can be (re-)checked only before submission. */
    public boolean isCheckable() {
        return isCancelable();
    }

    /** Submitted and not finished: the execution side owns the order. */
    public boolean isInFlight() {
        return this == QUEUED || this == PROCESSING;
    }

    /** No further change expected (COMPLETED may still turn RETURNED for ACH). */
    public boolean isTerminal() {
        return this == REJECTED || this == RETURNED || this == CANCELED || this == FAILED;
    }
}
