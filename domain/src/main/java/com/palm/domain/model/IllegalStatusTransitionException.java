package com.palm.domain.model;

public class IllegalStatusTransitionException extends RuntimeException {
    private final TransferStatus from;
    private final TransferStatus to;

    public IllegalStatusTransitionException(TransferStatus from, TransferStatus to) {
        super("Transition " + from + " -> " + to + " is not allowed");
        this.from = from;
        this.to = to;
    }

    public TransferStatus getFrom() {
        return from;
    }

    public TransferStatus getTo() {
        return to;
    }
}
