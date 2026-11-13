package com.palm.domain.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * PATTERN: Observer (behavioral) - the subject.
 * <p>
 * Keeps an explicit list of subscribers. Business services publish events here and do not know
 * who reacts to them (audit, statistics, ...). Events are delivered synchronously in the caller's
 * transaction so the mandatory audit record is stored atomically with the business change.
 */
public class TransferEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(TransferEventPublisher.class);

    private final List<TransferEventListener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicLong published = new AtomicLong();
    private final AtomicLong listenerFailures = new AtomicLong();

    public void subscribe(TransferEventListener listener) {
        listeners.add(listener);
    }

    public void unsubscribe(TransferEventListener listener) {
        listeners.remove(listener);
    }

    public List<String> subscriberNames() {
        return listeners.stream().map(TransferEventListener::name).toList();
    }

    public void publish(TransferEvent event) {
        published.incrementAndGet();
        for (TransferEventListener listener : listeners) {
            try {
                listener.onEvent(event);
            } catch (RuntimeException e) {
                listenerFailures.incrementAndGet();
                if (listener.isCritical()) {
                    log.error("Critical listener {} failed for {}", listener.name(), event.type(), e);
                    throw e;
                }
                log.warn("Non-critical listener {} failed for {}: {}", listener.name(), event.type(), e.toString());
            }
        }
    }

    public long publishedCount() {
        return published.get();
    }

    public long listenerFailureCount() {
        return listenerFailures.get();
    }
}
