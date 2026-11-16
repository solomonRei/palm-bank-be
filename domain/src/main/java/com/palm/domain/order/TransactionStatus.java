package com.palm.domain.order;

/**
 * Status of the ledger movement that executes an order (EsPortfolio), one transaction per order.
 * {@link #orderStatusFor} is the single mapping from execution facts to the client-facing order status.
 */
public enum TransactionStatus {
    /** Accepted; for an ACH withdrawal the money is already reserved. */
    PENDING,
    /** ACH: handed to bank clearing (NACHA), waiting for settlement. */
    SENT_TO_CLEARING,
    /** Positions changed (journals at once, ACH after clearing). */
    SETTLED,
    /** ACH returned by the bank (R01...R29); a returned withdrawal is credited back. */
    RETURNED,
    /** The ledger refused: insufficient funds, asset not transferable... */
    REJECTED,
    /** Technical error. */
    FAILED;

    /**
     * Order status after this transaction status, given the current order status:
     * a return before completion is a rejection, after completion a reversal (RETURNED).
     */
    public OrderStatus orderStatusFor(OrderStatus current) {
        return switch (this) {
            case PENDING, SENT_TO_CLEARING -> OrderStatus.PROCESSING;
            case SETTLED -> OrderStatus.COMPLETED;
            case REJECTED -> OrderStatus.REJECTED;
            case RETURNED -> current == OrderStatus.COMPLETED ? OrderStatus.RETURNED : OrderStatus.REJECTED;
            case FAILED -> OrderStatus.FAILED;
        };
    }

    /** The order did not (or no longer) move money: compensations such as releasing a one-time LOA apply. */
    public boolean undoesOrder() {
        return this == REJECTED || this == RETURNED || this == FAILED;
    }
}
