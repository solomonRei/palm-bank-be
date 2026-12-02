package com.palm.alert.rules;

import com.palm.alert.model.AlertDraft;
import com.palm.messaging.EventEnvelope;

import java.util.List;

/**
 * PATTERN: Strategy (behavioral).
 * <p>
 * One rule = one way of turning a bus event into alerts. The {@link AlertRuleRegistry} picks the
 * rules registered for {@link EventEnvelope#type()}; the dispatcher does not know any rule.
 * Adding an alert means adding one class - nothing else changes.
 */
public interface AlertRule {

    /** Envelope type this rule handles, e.g. {@code TransactionStatusChanged}. */
    String eventType();

    /** 0..n alerts to raise; must be side-effect free. */
    List<AlertDraft> evaluate(EventEnvelope event);
}
