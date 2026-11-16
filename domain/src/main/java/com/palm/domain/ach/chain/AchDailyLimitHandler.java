package com.palm.domain.ach.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.policy.PolicyKey;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;

/** Per-direction daily limit (calendar day, UTC): ACH already submitted today plus this one. */
public class AchDailyLimitHandler extends AchHandler {

    @Override
    protected Outcome check(AchContext ctx) {
        BigDecimal amount = ctx.request().amount();
        if (amount == null || amount.signum() <= 0) {
            return Outcome.CONTINUE;
        }
        PolicyKey key = ctx.request().isDeposit() ? PolicyKey.ACH_DEPOSIT_DAILY_LIMIT : PolicyKey.ACH_WITHDRAWAL_DAILY_LIMIT;
        BigDecimal limit = ctx.policy(key);
        Instant startOfDay = ctx.now().atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant();
        BigDecimal used = ctx.env().achHistory().submittedSince(ctx.account().id(), ctx.request().direction(), startOfDay);
        if (used.add(amount).compareTo(limit) > 0) {
            ctx.reject(ReasonCode.DAILY_LIMIT_EXCEEDED, "Daily ACH " + (ctx.request().isDeposit() ? "deposit" : "withdrawal")
                    + " limit is " + limit.toPlainString() + " USD; already submitted today "
                    + used.stripTrailingZeros().toPlainString() + ", requested " + amount.stripTrailingZeros().toPlainString(), name());
        }
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "AchDailyLimit";
    }
}
