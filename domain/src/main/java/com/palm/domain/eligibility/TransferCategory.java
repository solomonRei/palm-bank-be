package com.palm.domain.eligibility;

import com.palm.domain.model.RegistrationType;

/** Tax category of a transfer, derived from the registration types of both accounts. */
public enum TransferCategory {
    STANDARD,
    IRA_CONTRIBUTION,
    IRA_DISTRIBUTION,
    IRA_TRANSFER,
    ROTH_CONVERSION;

    public static TransferCategory classify(RegistrationType from, RegistrationType to) {
        if (!from.isIra() && !to.isIra()) return STANDARD;
        if (!from.isIra()) return IRA_CONTRIBUTION;
        if (!to.isIra()) return IRA_DISTRIBUTION;
        if (from.isPreTaxIra() && to.isRoth()) return ROTH_CONVERSION;
        return IRA_TRANSFER;
    }
}
