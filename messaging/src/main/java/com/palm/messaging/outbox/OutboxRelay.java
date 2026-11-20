package com.palm.messaging.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;

/**
 * Publishes committed outbox messages to RabbitMQ (at-least-once: a crash between publish and
 * "mark published" re-sends the message; consumers deduplicate by {@code messageId}).
 * Publisher confirms make a message count as published only after the broker accepted it.
 */
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository repository;
    private final RabbitTemplate rabbit;
    private final TransactionTemplate tx;
    private final Clock clock;

    public OutboxRelay(OutboxRepository repository, RabbitTemplate rabbit, TransactionTemplate tx, Clock clock) {
        this.repository = repository;
        this.rabbit = rabbit;
        this.tx = tx;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${palm.messaging.relay.interval-ms:300}")
    public void publishPending() {
        tx.executeWithoutResult(status -> {
            List<OutboxMessage> batch = repository.findTop100ByPublishedAtIsNullOrderByIdAsc();
            for (OutboxMessage m : batch) {
                try {
                    MessageProperties props = new MessageProperties();
                    props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
                    props.setContentEncoding("UTF-8");
                    props.setMessageId(m.getMessageId());
                    props.setType(m.getType());
                    props.setTimestamp(java.util.Date.from(m.getCreatedAt()));
                    rabbit.invoke(ops -> {
                        ops.send(m.getExchange(), m.getRoutingKey(), new Message(m.getBody().getBytes(StandardCharsets.UTF_8), props));
                        ops.waitForConfirmsOrDie(5_000);
                        return null;
                    });
                    m.markPublished(clock.instant());
                } catch (RuntimeException e) {
                    m.markFailed(e.getMessage());
                    log.debug("Outbox relay: broker not reachable, {} will be retried: {}", m.getMessageId(), e.toString());
                    break; // keep order: stop at the first failure
                }
            }
        });
    }

    public long pending() {
        return repository.countByPublishedAtIsNull();
    }
}
