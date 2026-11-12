package com.palm.domain.eligibility;

import java.util.Objects;

/** One reason why a transfer is ineligible, with the rule that produced it. */
public record Reason(ReasonCode code, String message, String rule) {
    public Reason {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(message, "message");
        Objects.requireNonNull(rule, "rule");
    }
}
