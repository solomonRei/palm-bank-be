package com.palm.portfolio.ledger;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.Topology;
import com.palm.messaging.contract.Contracts.OrderSubmitted;
import com.palm.messaging.inbox.InboxGuard;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * PATTERN: Idempotent Consumer. Executes orders from {@code portfolio.orders}; the inbox row, the position
 * changes, the transaction and its outbox events are committed together or not at all.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderConsumer {

    static final String CONSUMER = "es-portfolio.orders";

    private final InboxGuard inbox;
    private final LedgerService ledger;
    private final ObjectMapper mapper;

    @RabbitListener(queues = Topology.PORTFOLIO_ORDERS)
    @Transactional
    public void on(EventEnvelope envelope) {
        if (!OrderSubmitted.TYPE.equals(envelope.type())) {
            log.warn("Ignoring {} {} on {}", envelope.type(), envelope.messageId(), Topology.PORTFOLIO_ORDERS);
            return;
        }
        if (!inbox.firstTime(envelope.messageId(), CONSUMER)) {
            log.info("Duplicate message {} ({}), skipped", envelope.messageId(), envelope.correlationId());
            return;
        }
        OrderSubmitted order;
        try {
            order = mapper.treeToValue(envelope.payload(), OrderSubmitted.class);
        } catch (JsonProcessingException e) {
            throw new AmqpRejectAndDontRequeueException("Malformed OrderSubmitted " + envelope.messageId(), e);
        }
        if (order.orderRef() == null || order.orderRef().isBlank()) {
            throw new AmqpRejectAndDontRequeueException("OrderSubmitted without orderRef: " + envelope.messageId());
        }
        ledger.execute(order);
    }
}
