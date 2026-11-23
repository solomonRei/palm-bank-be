package com.palm.messaging.trace;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;

/**
 * Service-to-service calls carry the caller's correlation id and identity, so the downstream service
 * logs the same {@code corrId} and can apply the same user's permissions. A call made outside any
 * request (scheduled job) gets a fresh correlation id.
 */
public class TraceRestClientInterceptor implements ClientHttpRequestInterceptor {

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        var headers = request.getHeaders();
        String corr = TraceContext.correlationId();
        headers.set(TraceContext.CORRELATION_HEADER, corr == null ? TraceContext.newCorrelationId() : corr);
        if (TraceContext.user() != null && !headers.containsKey(TraceContext.USER_HEADER)) {
            headers.set(TraceContext.USER_HEADER, TraceContext.user());
        }
        if (TraceContext.impersonate() != null && !headers.containsKey(TraceContext.IMPERSONATE_HEADER)) {
            headers.set(TraceContext.IMPERSONATE_HEADER, TraceContext.impersonate());
        }
        return execution.execute(request, body);
    }
}
