package com.palm.domain.eligibility;

/**
 * Conditions attached to an ELIGIBLE decision that must be met before execution.
 * APPROVAL conditions are met by a four-eyes approval; DOCUMENT conditions by registering the
 * document in IAM (the next check finds it and the condition disappears).
 */
public enum ConditionCode {
    APPROVAL_REQUIRED(Kind.APPROVAL),
    LOA_REQUIRED(Kind.DOCUMENT),
    ALL_OWNER_SIGNATURES_REQUIRED(Kind.DOCUMENT),
    MEDALLION_GUARANTEE_REQUIRED(Kind.DOCUMENT),
    IRA_DISTRIBUTION_FORM_REQUIRED(Kind.DOCUMENT);

    public enum Kind { APPROVAL, DOCUMENT }

    private final Kind kind;

    ConditionCode(Kind kind) {
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
