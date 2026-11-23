package com.palm.messaging.inbox;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/**
 * PATTERN: Idempotent Consumer (inbox).
 * <p>
 * RabbitMQ delivers at least once. A consumer calls {@link #firstTime} inside its transaction;
 * a redelivered message returns false and is skipped, so effects are applied exactly once.
 */
public class InboxGuard {

    private final InboxRepository repository;
    private final Clock clock;

    public InboxGuard(InboxRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean firstTime(String messageId, String consumer) {
        InboxMessage.Key key = new InboxMessage.Key(messageId, consumer);
        if (repository.existsById(key)) {
            return false;
        }
        repository.saveAndFlush(new InboxMessage(messageId, consumer, clock.instant()));
        return true;
    }
}
