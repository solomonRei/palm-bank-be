package com.palm.iam.web.error;

import java.time.Instant;

/** Uniform error body shared by all services: clients look at {@code code}. */
public record ErrorBody(Instant timestamp, int status, String code, String message, String path) {
}
