package com.palm.messaging.trace;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Reads {@code X-Correlation-Id}, {@code X-User} and {@code X-Impersonate} into the MDC for the duration
 * of the request, generates the correlation id when the caller sent none, and echoes it in the response.
 * One access-log line per API call shows the chain: {@code corrId user→onBehalfOf METHOD path status ms}.
 */
public class TraceFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger("palm.trace");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long started = System.nanoTime();
        try (TraceContext.Scope ignored = TraceContext.open(request.getHeader(TraceContext.CORRELATION_HEADER),
                request.getHeader(TraceContext.USER_HEADER), request.getHeader(TraceContext.IMPERSONATE_HEADER))) {
            response.setHeader(TraceContext.CORRELATION_HEADER, TraceContext.correlationId());
            try {
                chain.doFilter(request, response);
            } finally {
                if (request.getRequestURI().startsWith("/api/")) {
                    log.info("{} {} {} {}ms", request.getMethod(), request.getRequestURI(), response.getStatus(),
                            (System.nanoTime() - started) / 1_000_000);
                }
            }
        }
    }

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }
}
