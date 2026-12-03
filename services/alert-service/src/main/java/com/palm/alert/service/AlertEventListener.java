package com.palm.alert.service;

import com.palm.messaging.EventEnvelope;
import com.palm.messaging.Topology;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Consumes every domain event (queue {@code alerts.events} is bound to {@code palm.events} with {@code #}). */
@Slf4j
@Component
@RequiredArgsConstructor
public class AlertEventListener {

    private final AlertEventProcessor processor;

    @RabbitListener(queues = Topology.ALERTS_EVENTS)
    public void on(EventEnvelope event) {
        int raised = processor.process(event);
        log.debug("{} {} -> {} alert(s)", event.type(), event.messageId(), raised);
    }
}
