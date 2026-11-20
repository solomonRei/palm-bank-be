package com.palm.messaging;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import com.palm.messaging.trace.TraceContext;

import java.util.UUID;

/**
 * Every message on the bus has the same envelope.
 *
 * @param messageId     unique id; consumers deduplicate on it (at-least-once delivery)
 * @param type          payload type, e.g. {@code OrderSubmitted}, {@code TransactionStatusChanged}
 * @param source        producing service
 * @param correlationId business correlation, usually the order reference {@code ORD-15}
 * @param payload       one of the records in {@link com.palm.messaging.contract}
 * @param traceId       technical trace: the {@code X-Correlation-Id} of the HTTP request (or consumed
 *                      message) that produced this event; consumers continue the same trace
 * @param actor         user that caused it, {@code "ho-helen>client-a"} when impersonating; null for system jobs
 */
public record EventEnvelope(String messageId,
                            String type,
                            String source,
                            String correlationId,
                            Instant occurredAt,
                            JsonNode payload,
                            String traceId,
                            String actor) {

    /** Takes trace id and actor from the current {@link TraceContext}. */
    public static EventEnvelope of(String type, String source, String correlationId, Instant at, JsonNode payload) {
        String user = TraceContext.user();
        String onBehalf = TraceContext.impersonate();
        String actor = user == null ? onBehalf : onBehalf == null ? user : user + ">" + onBehalf;
        return new EventEnvelope(UUID.randomUUID().toString(), type, source, correlationId, at, payload,
                TraceContext.correlationId(), actor);
    }

}
