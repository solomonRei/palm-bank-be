package com.palm.domain.eligibility;

import com.palm.domain.model.RegistrationType;
import com.palm.domain.port.AccountOwner;
import com.palm.domain.port.AccountProfile;
import com.palm.domain.port.AccountSnapshot;
import com.palm.domain.port.AuthorizationPort;
import com.palm.domain.port.AuthorizationType;
import com.palm.domain.port.TransferHistoryPort;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.Optional;

/**
 * IRS rules shared by the journal chain ({@code IraRulesHandler}) and the ACH chain
 * ({@code AchIraRulesHandler}): an IRA contribution and an IRA distribution follow the same law
 * whether the money comes from another account or from a bank.
 */
public final class IraRules {

    private IraRules() {
    }

    /**
     * Annual contribution limit check for {@code taxYear}.
     *
     * @return rejection message, empty when the contribution fits
     */
    public static Optional<String> contributionLimitViolation(AccountOwner iraOwner, int taxYear, BigDecimal amount,
                                                              TransferHistoryPort history) {
        LocalDate dob = iraOwner.dateOfBirth();
        boolean catchUp = dob != null && Period.between(dob, LocalDate.of(taxYear, 12, 31)).getYears()
                >= IraLimits.CATCH_UP_AGE;
        BigDecimal limit = IraLimits.contributionLimit(taxYear, catchUp);
        Instant from = LocalDate.of(taxYear, 1, 1).atStartOfDay(ZoneOffset.UTC).toInstant();
        BigDecimal used = history.iraContributionsSince(iraOwner.partyId(), from);
        if (used.add(amount).compareTo(limit) <= 0) {
            return Optional.empty();
        }
        return Optional.of("IRA contribution limit for " + taxYear + " is " + limit.toPlainString()
                + (catchUp ? " (incl. age-50 catch-up)" : "") + "; already contributed "
                + used.stripTrailingZeros().toPlainString() + ", requested " + amount.stripTrailingZeros().toPlainString());
    }

    /**
     * Distribution paperwork and tax consequences: a distribution request with a withholding election
     * on file (DOCUMENT condition), taxable-income warning for pre-tax IRAs, 10% early-distribution
     * tax before 59 1/2, 25% for a SIMPLE IRA in its first two years. Beneficiaries pay no early tax.
     */
    public static void distributionConsequences(AccountSnapshot ira, AuthorizationPort authorizations, Instant now,
                                                EligibilityResult.Builder result, String rule) {
        authorizations.findActive(ira.id(), now).stream()
                .filter(a -> a.type() == AuthorizationType.IRA_DISTRIBUTION_FORM)
                .findFirst()
                .ifPresentOrElse(
                        form -> result.authorization(new AuthorizationRef(form.id(), form.type())),
                        () -> result.addCondition(ConditionCode.IRA_DISTRIBUTION_FORM_REQUIRED,
                                "A distribution request with a tax-withholding election must be on file in IAM", rule));
        AccountProfile profile = ira.profile();
        RegistrationType type = profile.registrationType();
        if (!type.isRoth()) {
            result.addWarning(WarningCode.IRA_DISTRIBUTION_TAXABLE, "Distribution is taxable income; "
                    + "10% federal withholding applies unless the owner elected otherwise", rule);
        }
        if (type.isInherited()) {
            return;
        }
        boolean underPenaltyAge = profile.primaryOwnerAgeMonths(now)
                .map(m -> m < IraLimits.PENALTY_FREE_AGE_MONTHS).orElse(false);
        if (type == RegistrationType.IRA_SIMPLE && withinSimpleTwoYears(profile, now) && underPenaltyAge) {
            result.addWarning(WarningCode.SIMPLE_IRA_EARLY_PENALTY, "SIMPLE IRA in its first 2 years: "
                    + "early distribution carries a 25% additional tax", rule);
        } else if (underPenaltyAge) {
            result.addWarning(WarningCode.EARLY_DISTRIBUTION_PENALTY, "Owner is under 59 1/2: "
                    + "a 10% additional tax applies unless an exception covers it", rule);
        }
    }

    public static boolean withinSimpleTwoYears(AccountProfile ira, Instant now) {
        return ira.openedAt() != null && ira.openedAt().plusYears(IraLimits.SIMPLE_IRA_TWO_YEARS)
                .isAfter(now.atZone(ZoneOffset.UTC).toLocalDate());
    }
}
