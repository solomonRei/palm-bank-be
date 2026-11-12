package com.palm.domain.eligibility;

import java.util.Objects;

public record Warning(WarningCode code, String message, String rule) {
    public Warning {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(message, "message");
        Objects.requireNonNull(rule, "rule");
    }
}
