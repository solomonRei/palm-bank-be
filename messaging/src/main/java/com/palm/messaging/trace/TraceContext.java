package com.palm.messaging.trace;

import org.slf4j.MDC;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Request-scoped trace and identity, kept in the SLF4J MDC so every log line carries it and every
 * outgoing call (HTTP via {@link TraceRestClientInterceptor}, events via the outbox envelope) passes it on.
 * <ul>
 *   <li>{@value #CORRELATION_HEADER}: one id for the whole chain browser → service → service → RabbitMQ;</li>
 *   <li>{@value #USER_HEADER}: the signed-in (real) user;</li>
 *   <li>{@value #IMPERSONATE_HEADER}: the user being impersonated, if any. Each service validates it
 *       against IAM before acting on it; this class only carries the raw values.</li>
 * </ul>
 */
public final class TraceContext {

    public static final String CORRELATION_HEADER = "X-Correlation-Id";
    public static final String USER_HEADER = "X-User";
    public static final String IMPERSONATE_HEADER = "X-Impersonate";

    public static final String MDC_CORRELATION = "corrId";
    public static final String MDC_USER = "user";
    public static final String MDC_IMPERSONATE = "onBehalfOf";

    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9._:@-]{1,64}");

    private TraceContext() {
    }

    public static String correlationId() {
        return MDC.get(MDC_CORRELATION);
    }

    /** The signed-in user from {@value #USER_HEADER}, or null for calls without one (scripts, tests). */
    public static String user() {
        return MDC.get(MDC_USER);
    }

    /** The impersonated user from {@value #IMPERSONATE_HEADER}, or null. */
    public static String impersonate() {
        return MDC.get(MDC_IMPERSONATE);
    }

    public static String newCorrelationId() {
        return UUID.randomUUID().toString();
    }

    /** Header values go into logs and downstream headers, so anything unexpected is dropped. */
    static String sanitize(String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        return SAFE.matcher(v).matches() ? v : null;
    }

    /**
     * Opens a scope (HTTP request, message consumer, scheduled job) and restores the previous values on close.
     * A missing correlation id is generated.
     */
    public static Scope open(String correlationId, String user, String impersonate) {
        Scope scope = new Scope(MDC.get(MDC_CORRELATION), MDC.get(MDC_USER), MDC.get(MDC_IMPERSONATE));
        String corr = sanitize(correlationId);
        put(MDC_CORRELATION, corr == null ? newCorrelationId() : corr);
        put(MDC_USER, sanitize(user));
        put(MDC_IMPERSONATE, sanitize(impersonate));
        return scope;
    }

    private static void put(String key, String value) {
        if (value == null) {
            MDC.remove(key);
        } else {
            MDC.put(key, value);
        }
    }

    public static final class Scope implements AutoCloseable {
        private final String corr;
        private final String user;
        private final String impersonate;

        private Scope(String corr, String user, String impersonate) {
            this.corr = corr;
            this.user = user;
            this.impersonate = impersonate;
        }

        @Override
        public void close() {
            put(MDC_CORRELATION, corr);
            put(MDC_USER, user);
            put(MDC_IMPERSONATE, impersonate);
        }
    }
}
