package com.palm.domain.ach.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.policy.PolicyKey;

import java.time.Duration;

/**
 * After a bank return (R01 insufficient funds, R10 not authorized...) the account may not withdraw for
 * {@link PolicyKey#ACH_RETURN_BLOCK_DAYS} days: the returned deposit may already have been spent.
 */
public class AchReturnBlockHandler extends AchHandler {

    @Override
    protected Outcome check(AchContext ctx) {
        if (!ctx.request().isWithdrawal()) {
            return Outcome.CONTINUE;
        }
        int days = ctx.policy(PolicyKey.ACH_RETURN_BLOCK_DAYS).intValue();
        ctx.env().achHistory().lastReturnSince(ctx.account().id(), ctx.now().minus(Duration.ofDays(days)))
                .ifPresent(r -> ctx.reject(ReasonCode.RECENT_ACH_RETURN, "ACH order " + r.orderId() + " was returned ("
                        + r.returnCode() + ") on " + r.returnedAt() + "; withdrawals are blocked for " + days + " days", name()));
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "AchReturnBlock";
    }
}
