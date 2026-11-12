package com.palm.domain.eligibility;

/** Informational consequences of an allowed transfer (tax effects); they never block execution. */
public enum WarningCode {
    IRA_DISTRIBUTION_TAXABLE,
    EARLY_DISTRIBUTION_PENALTY,
    SIMPLE_IRA_EARLY_PENALTY,
    ROTH_CONVERSION_TAXABLE,
    /** A required document is missing, but Home Office overrode the requirement for this order. */
    DOCUMENT_OVERRIDDEN
}
