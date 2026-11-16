package com.palm.domain.ach.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.policy.PolicyKey;

import java.time.Duration;

/** The same ACH (account, bank link, direction, amount) submitted within the duplicate window is rejected. */
public class AchDuplicateHandler extends AchHandler {

    @Override
    protected Outcome check(AchContext ctx) {
        Duration window = Duration.ofMinutes(ctx.policy(PolicyKey.DUPLICATE_WINDOW_MINUTES).longValue());
        ctx.env().achHistory().findDuplicate(ctx.request(), ctx.now().minus(window))
                .ifPresent(id -> ctx.reject(ReasonCode.DUPLICATE_TRANSFER, "An identical ACH order #" + id
                        + " was submitted less than " + window.toMinutes() + " minutes ago", name()));
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "AchDuplicate";
    }
}
