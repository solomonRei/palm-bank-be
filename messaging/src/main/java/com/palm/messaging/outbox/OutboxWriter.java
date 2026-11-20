package com.palm.messaging.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.messaging.EventEnvelope;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/**
 * PATTERN: Transactional Outbox.
 * <p>
 * Services never call RabbitMQ inside a business transaction. They store the message in
 * {@code outbox_message} in the same database transaction as the state change, so either both
 * are committed or neither is. {@link OutboxRelay} publishes committed messages afterwards.
 */
public class OutboxWriter {

    private final OutboxRepository repository;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final String source;

    public OutboxWriter(OutboxRepository repository, ObjectMapper mapper, Clock clock, String source) {
        this.repository = repository;
        this.mapper = mapper;
        this.clock = clock;
        this.source = source;
    }

    /** Must be called inside the business transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public EventEnvelope enqueue(String exchange, String routingKey, String type, String correlationId, Object payload) {
        EventEnvelope envelope = EventEnvelope.of(type, source, correlationId, clock.instant(), mapper.valueToTree(payload));
        try {
            repository.save(new OutboxMessage(envelope.messageId(), exchange, routingKey, type,
                    mapper.writeValueAsString(envelope), envelope.occurredAt()));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize " + type, e);
        }
        return envelope;
    }
}
