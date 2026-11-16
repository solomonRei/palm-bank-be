package com.palm.domain.ach.chain;

import com.palm.domain.ach.AchRequest;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.policy.PolicyKey;

import java.math.BigDecimal;

/** Positive USD amount in cents, not above {@link PolicyKey#ACH_SINGLE_LIMIT}. ACH settles only in USD. */
public class AchAmountHandler extends AchHandler {

    @Override
    protected Outcome check(AchContext ctx) {
        BigDecimal amount = ctx.request().amount();
        if (amount == null || amount.signum() <= 0) {
            ctx.reject(ReasonCode.NON_POSITIVE_AMOUNT, "ACH amount must be positive", name());
            return Outcome.CONTINUE;
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            ctx.reject(ReasonCode.PRECISION_EXCEEDED, "ACH amount may have at most 2 decimal places", name());
        }
        if (!AchRequest.USD.equals(ctx.request().currency())
                || !AchRequest.USD.equals(ctx.account().settlementCurrency())) {
            ctx.reject(ReasonCode.CURRENCY_MISMATCH, "ACH moves USD only; account " + ctx.account().id()
                    + " settles in " + ctx.account().settlementCurrency(), name());
        }
        BigDecimal limit = ctx.policy(PolicyKey.ACH_SINGLE_LIMIT);
        if (amount.compareTo(limit) > 0) {
            ctx.reject(ReasonCode.LIMIT_EXCEEDED, "Single ACH transfer is limited to " + limit.toPlainString() + " USD", name());
        }
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "AchAmount";
    }
}
