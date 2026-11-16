package com.palm.domain.ach.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.port.MoneyMovementSettings;

/** Account configuration (IAM): money movement suspended, or this ACH direction switched off. */
public class AchEntitlementHandler extends AchHandler {

    @Override
    protected Outcome check(AchContext ctx) {
        MoneyMovementSettings settings = ctx.account().profile().settings();
        Long id = ctx.account().id();
        if (settings.transfersSuspended()) {
            ctx.reject(ReasonCode.TRANSFERS_SUSPENDED, "Money movement is suspended on account " + id, name());
        }
        boolean enabled = ctx.request().isDeposit() ? settings.achDepositEnabled() : settings.achWithdrawalEnabled();
        if (!enabled) {
            ctx.reject(ReasonCode.ACH_DIRECTION_DISABLED, "ACH " + (ctx.request().isDeposit() ? "deposits" : "withdrawals")
                    + " are disabled for account " + id, name());
        }
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "AchEntitlement";
    }
}
