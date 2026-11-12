package com.palm.domain.eligibility;

import java.math.BigDecimal;
import java.util.Map;

/**
 * IRS annual IRA contribution limits (Traditional + Roth combined, per person).
 * 2025: 7 000 + 1 000 catch-up; 2026: 7 500 + 1 100 catch-up (IRS news release, Nov 2025).
 * Catch-up applies when the owner is 50 or older by the end of the year.
 */
public final class IraLimits {

    public record Limit(BigDecimal base, BigDecimal catchUp) {
    }

    private static final Map<Integer, Limit> BY_YEAR = Map.of(
            2025, new Limit(new BigDecimal("7000"), new BigDecimal("1000")),
            2026, new Limit(new BigDecimal("7500"), new BigDecimal("1100")));
    private static final int EARLIEST = 2025;
    private static final int LATEST = 2026;

    public static final int CATCH_UP_AGE = 50;
    /** Distributions before 59 1/2 carry the 10% additional tax. */
    public static final int PENALTY_FREE_AGE_MONTHS = 59 * 12 + 6;
    public static final int SIMPLE_IRA_TWO_YEARS = 2;

    private IraLimits() {
    }

    /** Limit of the year; later years fall back to the latest known one. */
    public static BigDecimal contributionLimit(int year, boolean catchUpEligible) {
        Limit l = BY_YEAR.get(Math.max(EARLIEST, Math.min(year, LATEST)));
        return catchUpEligible ? l.base().add(l.catchUp()) : l.base();
    }
}
