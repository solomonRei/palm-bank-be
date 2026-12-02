package com.palm.alert.rules;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.alert.model.AlertDraft;
import com.palm.messaging.EventEnvelope;

import java.util.List;

/** Template for rules: converts the JSON payload to its contract record, then applies the rule. */
public abstract class TypedAlertRule<P> implements AlertRule {

    private final ObjectMapper mapper;
    private final Class<P> payloadType;
    private final String eventType;

    protected TypedAlertRule(ObjectMapper mapper, Class<P> payloadType, String eventType) {
        this.mapper = mapper;
        this.payloadType = payloadType;
        this.eventType = eventType;
    }

    @Override
    public final String eventType() {
        return eventType;
    }

    @Override
    public final List<AlertDraft> evaluate(EventEnvelope event) {
        try {
            return apply(mapper.treeToValue(event.payload(), payloadType), event);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Malformed " + eventType + " payload: " + e.getOriginalMessage(), e);
        }
    }

    protected abstract List<AlertDraft> apply(P payload, EventEnvelope event);

    /** "1500.5 USD" without trailing zeros. */
    protected static String amount(java.math.BigDecimal quantity, String asset) {
        return (quantity == null ? "?" : quantity.stripTrailingZeros().toPlainString()) + " " + (asset == null ? "" : asset);
    }

    protected static boolean isAch(String orderType) {
        return orderType != null && orderType.startsWith("ACH_");
    }
}
