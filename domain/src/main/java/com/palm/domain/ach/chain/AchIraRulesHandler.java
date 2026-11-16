package com.palm.domain.ach.chain;

import com.palm.domain.eligibility.ConditionCode;
import com.palm.domain.eligibility.IraRules;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.eligibility.TransferCategory;
import com.palm.domain.model.RegistrationType;
import com.palm.domain.port.AccountOwner;
import com.palm.domain.port.AccountSnapshot;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.ZoneId;
import java.util.Optional;

/**
 * Registration rules for bank transfers.
 * <ul>
 *   <li>deposit into an IRA = contribution for a tax year: current year, or the previous one until the
 *       filing deadline (April 15); annual limit; never into an inherited IRA;</li>
 *   <li>withdrawal from an IRA = distribution: distribution form on file, tax warnings;</li>
 *   <li>UTMA: money belongs to the minor, every withdrawal needs a second operator's approval.</li>
 * </ul>
 */
public class AchIraRulesHandler extends AchHandler {

    /** Prior-year contributions are accepted until the tax filing deadline. */
    static final MonthDay PRIOR_YEAR_DEADLINE = MonthDay.of(4, 15);
    private static final ZoneId EASTERN = ZoneId.of("America/New_York");

    @Override
    protected Outcome check(AchContext ctx) {
        AccountSnapshot account = ctx.account();
        RegistrationType type = account.profile().registrationType();
        if (type.isIra()) {
            if (ctx.request().isDeposit()) {
                ctx.result().category(TransferCategory.IRA_CONTRIBUTION);
                contribution(ctx, account, type);
            } else {
                ctx.result().category(TransferCategory.IRA_DISTRIBUTION);
                IraRules.distributionConsequences(account, ctx.env().authorizations(), ctx.now(), ctx.result(), name());
            }
        } else if (type == RegistrationType.CUSTODIAL_UTMA && ctx.request().isWithdrawal()) {
            ctx.result().addCondition(ConditionCode.APPROVAL_REQUIRED, "UTMA assets belong to the minor: "
                    + "a withdrawal needs approval by a second operator", name());
        }
        return Outcome.CONTINUE;
    }

    private void contribution(AchContext ctx, AccountSnapshot account, RegistrationType type) {
        if (type.isInherited()) {
            ctx.reject(ReasonCode.IRA_INHERITED_RESTRICTED, "An inherited IRA cannot receive contributions", name());
            return;
        }
        LocalDate today = ctx.now().atZone(EASTERN).toLocalDate();
        int taxYear = ctx.request().iraTaxYear() == null ? today.getYear() : ctx.request().iraTaxYear();
        boolean priorYearOpen = !MonthDay.from(today).isAfter(PRIOR_YEAR_DEADLINE);
        if (taxYear != today.getYear() && !(taxYear == today.getYear() - 1 && priorYearOpen)) {
            ctx.reject(ReasonCode.IRA_TAX_YEAR_INVALID, "Contributions are accepted for " + today.getYear()
                    + (priorYearOpen ? " or " + (today.getYear() - 1) : "") + "; prior-year contributions close on April 15",
                    name());
            return;
        }
        Optional<AccountOwner> owner = account.profile().primaryOwner();
        BigDecimal amount = ctx.request().amount();
        if (owner.isEmpty() || amount == null || amount.signum() <= 0) {
            return;
        }
        IraRules.contributionLimitViolation(owner.get(), taxYear, amount, ctx.env().transfers())
                .ifPresent(msg -> ctx.reject(ReasonCode.IRA_CONTRIBUTION_LIMIT_EXCEEDED, msg, name()));
    }

    @Override
    public String name() {
        return "AchIraRules";
    }
}
