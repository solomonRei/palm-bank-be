package com.palm.domain.eligibility;

import java.util.Objects;

/** A requirement attached to a positive decision, e.g. four-eyes approval of a large transfer. */
public record Condition(ConditionCode code, String message, String rule) {
    public Condition {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(message, "message");
        Objects.requireNonNull(rule, "rule");
    }
}
