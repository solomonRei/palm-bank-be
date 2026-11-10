package com.palm.domain.model;

import java.util.EnumSet;
import java.util.Set;

/**
 * Account registration (form of ownership). It decides which documents and tax rules apply to
 * a transfer, independently of {@link AccountType}, which only says which assets the account holds.
 */
public enum RegistrationType {
    INDIVIDUAL,
    JOINT,
    IRA_TRADITIONAL,
    IRA_ROTH,
    IRA_SEP,
    IRA_SIMPLE,
    IRA_ROLLOVER,
    IRA_INHERITED,
    CUSTODIAL_UTMA,
    TRUST,
    CORPORATE;

    private static final Set<RegistrationType> IRA = EnumSet.of(IRA_TRADITIONAL, IRA_ROTH, IRA_SEP, IRA_SIMPLE,
            IRA_ROLLOVER, IRA_INHERITED);
    /** Registrations where a third-party instruction must be signed by every owner / authorized signer. */
    private static final Set<RegistrationType> ALL_SIGNERS = EnumSet.of(JOINT, TRUST, CORPORATE);

    public boolean isIra() {
        return IRA.contains(this);
    }

    public boolean isRoth() {
        return this == IRA_ROTH;
    }

    public boolean isInherited() {
        return this == IRA_INHERITED;
    }

    /** Pre-tax IRA that can be converted to Roth (Traditional, SEP, Rollover, SIMPLE after 2 years). */
    public boolean isPreTaxIra() {
        return this == IRA_TRADITIONAL || this == IRA_SEP || this == IRA_ROLLOVER || this == IRA_SIMPLE;
    }

    public boolean requiresAllSigners() {
        return ALL_SIGNERS.contains(this);
    }
}
