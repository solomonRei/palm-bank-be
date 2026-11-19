package com.palm.api.responses;

import com.palm.domain.eligibility.Reason;

public record ReasonResponse(String code, String message, String rule) {
    public static ReasonResponse from(Reason r) {
        return new ReasonResponse(r.code().name(), r.message(), r.rule());
    }
}
