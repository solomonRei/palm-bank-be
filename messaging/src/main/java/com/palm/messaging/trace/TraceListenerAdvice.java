package com.palm.messaging.trace;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.amqp.core.Message;

/**
 * Advice on every {@code @RabbitListener} container: before the listener runs, the trace id and actor
 * written by the producer into the {@link com.palm.messaging.EventEnvelope} go back into the MDC, so the
 * consumer's logs, its outgoing HTTP calls and the events it publishes continue the same trace.
 */
public class TraceListenerAdvice implements MethodInterceptor {

    private final ObjectMapper mapper;

    public TraceListenerAdvice(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        Object[] args = invocation.getArguments();
        Message message = args.length > 1 && args[1] instanceof Message m ? m : null;
        String traceId = null, user = null, onBehalf = null;
        if (message != null) {
            try {
                JsonNode body = mapper.readTree(message.getBody());
                traceId = text(body, "traceId");
                String actor = text(body, "actor");
                if (actor != null) {
                    int gt = actor.indexOf('>');
                    user = gt < 0 ? actor : actor.substring(0, gt);
                    onBehalf = gt < 0 ? null : actor.substring(gt + 1);
                }
            } catch (Exception ignored) {
                // not an envelope: the listener reports it; the trace just starts fresh
            }
        }
        try (TraceContext.Scope ignored = TraceContext.open(traceId, user, onBehalf)) {
            return invocation.proceed();
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node == null ? null : node.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }
}
