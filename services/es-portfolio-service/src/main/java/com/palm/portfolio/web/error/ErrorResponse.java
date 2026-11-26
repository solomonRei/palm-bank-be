package com.palm.portfolio.web.error;

import java.time.Instant;

/** Uniform error body shared by all services; clients rely on {@code code}. */
public record ErrorResponse(Instant timestamp, int status, String code, String message, String path) {
}
