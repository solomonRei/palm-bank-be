package com.palm.alert.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.alert.model.AlertDraft;
import com.palm.alert.rules.AlertRule;
import com.palm.alert.rules.AlertRuleRegistry;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.OrderStatusChanged;
import com.palm.messaging.inbox.InboxGuard;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

/**
 * One event, one transaction: inbox check (idempotent consumer) -> SLA tracking -> rules -> alerts.
 * Unknown event types are acknowledged and ignored.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlertEventProcessor {

    public static final String CONSUMER = "alert-service";

    private final InboxGuard inbox;
    private final AlertRuleRegistry registry;
    private final OrderSlaTracker slaTracker;
    private final AlertRaiser raiser;
    private final ObjectMapper mapper;
    private final Clock clock;

    /** @return number of alerts raised by this event (0 for duplicates and unknown types). */
    @Transactional
    public int process(EventEnvelope event) {
        if (!inbox.firstTime(event.messageId(), CONSUMER)) {
            log.debug("Duplicate message {} ignored", event.messageId());
            return 0;
        }
        if (OrderStatusChanged.TYPE.equals(event.type())) {
            try {
                slaTracker.track(mapper.treeToValue(event.payload(), OrderStatusChanged.class), clock.instant());
            } catch (JsonProcessingException e) {
                throw new IllegalArgumentException("Malformed OrderStatusChanged payload", e);
            }
        }
        List<AlertRule> rules = registry.rulesFor(event.type());
        int raised = 0;
        for (AlertRule rule : rules) {
            for (AlertDraft draft : rule.evaluate(event)) {
                if (raiser.raise(draft, event.messageId()).isPresent()) raised++;
            }
        }
        return raised;
    }
}
