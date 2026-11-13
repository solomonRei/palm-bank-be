package com.palm.domain.event;

/** PATTERN: Observer - the observer (subscriber) interface. */
public interface TransferEventListener {

    void onEvent(TransferEvent event);

    /**
     * A critical listener (e.g. mandatory audit) propagates its failure, so the surrounding
     * transaction rolls back and the operation is not committed without its audit record.
     * Non-critical listeners (statistics) are isolated: their failure is logged and counted.
     */
    default boolean isCritical() {
        return false;
    }

    String name();
}
