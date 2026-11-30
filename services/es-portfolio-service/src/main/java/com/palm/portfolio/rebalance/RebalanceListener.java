package com.palm.portfolio.rebalance;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.Topology;
import com.palm.messaging.contract.Contracts.TransactionStatusChanged;
import com.palm.messaging.inbox.InboxGuard;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * PATTERN: Observer (event-driven). After a securities journal settles, both accounts are checked against
 * their model; the result is stored and published as {@code RebalanceEvaluated}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RebalanceListener {

    static final String CONSUMER = "es-portfolio.rebalance";

    private final InboxGuard inbox;
    private final RebalanceService rebalance;
    private final ObjectMapper mapper;

    @RabbitListener(queues = Topology.PORTFOLIO_REBALANCE)
    @Transactional
    public void on(EventEnvelope envelope) {
        if (!TransactionStatusChanged.TYPE.equals(envelope.type()) || !inbox.firstTime(envelope.messageId(), CONSUMER)) {
            return;
        }
        TransactionStatusChanged event;
        try {
            event = mapper.treeToValue(envelope.payload(), TransactionStatusChanged.class);
        } catch (JsonProcessingException e) {
            throw new AmqpRejectAndDontRequeueException("Malformed TransactionStatusChanged " + envelope.messageId(), e);
        }
        if (!"SETTLED".equals(event.status()) || !"JOURNAL_SECURITIES".equals(event.orderType())) {
            return;
        }
        Set<Long> accounts = new LinkedHashSet<>();
        if (event.fromAccountId() != null) {
            accounts.add(event.fromAccountId());
        }
        if (event.toAccountId() != null) {
            accounts.add(event.toAccountId());
        }
        for (Long account : accounts) {
            rebalance.evaluate(account, event.orderRef()).ifPresent(r -> log.info(
                    "Account {} after {}: rebalanceRequired={}, max drift {} pp", account, event.orderRef(),
                    r.rebalanceRequired(), r.maxAbsoluteDriftPp()));
        }
    }
}
