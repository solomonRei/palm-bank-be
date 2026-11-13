package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.policy.PolicyKey;

import java.time.Duration;
import java.time.Instant;

/**
 * Protection against an accidental double submission by the operator: the same transfer
 * (sender, receiver, asset, quantity) already executed within the window of
 * {@link PolicyKey#DUPLICATE_WINDOW_MINUTES} (policy, default 10 minutes) is rejected.
 */
public class DuplicateTransferHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        Duration window = Duration.ofMinutes(ctx.policy(PolicyKey.DUPLICATE_WINDOW_MINUTES).longValue());
        Instant since = ctx.now().minus(window);
        ctx.history().findExecutedDuplicate(ctx.request(), since).ifPresent(duplicateId ->
                ctx.reject(ReasonCode.DUPLICATE_TRANSFER, "An identical transfer #" + duplicateId
                        + " was executed less than " + window.toMinutes() + " minutes ago", name()));
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "DuplicateTransfer";
    }
}
