package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.port.AccountSnapshot;

/**
 * Account-level holds set in IAM (AML_HOLD, LEGAL_HOLD, ACATS_IN_PROGRESS, DECEASED_OWNER) block
 * both sending and receiving. An account in an outgoing ACATS transfer is frozen (FINRA Rule 11870).
 */
public class AccountRestrictionsHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        report(ctx, "Sender", ctx.sender().orElseThrow());
        report(ctx, "Receiver", ctx.receiver().orElseThrow());
        return Outcome.CONTINUE;
    }

    private void report(ValidationContext ctx, String side, AccountSnapshot account) {
        if (!account.profile().restrictions().isEmpty()) {
            ctx.reject(ReasonCode.ACCOUNT_RESTRICTED, side + " account " + account.id() + " is restricted: "
                    + String.join(", ", account.profile().restrictions().stream().sorted().toList()), name());
        }
    }

    @Override
    public String name() {
        return "AccountRestrictions";
    }
}
