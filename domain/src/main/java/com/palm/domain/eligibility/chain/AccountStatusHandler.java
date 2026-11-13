package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.model.AccountStatus;
import com.palm.domain.port.AccountSnapshot;

/**
 * Sender must be ACTIVE. Receiver must be ACTIVE or FROZEN: a frozen account has a debit block
 * (cannot send) but may still receive incoming funds; a CLOSED account accepts nothing.
 */
public class AccountStatusHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        AccountSnapshot sender = ctx.sender().orElseThrow();
        AccountSnapshot receiver = ctx.receiver().orElseThrow();
        if (sender.status() != AccountStatus.ACTIVE) {
            ctx.reject(ReasonCode.SENDER_ACCOUNT_NOT_ACTIVE,
                    "Sender account " + sender.id() + " is " + sender.status(), name());
        }
        if (receiver.status() == AccountStatus.CLOSED) {
            ctx.reject(ReasonCode.RECEIVER_ACCOUNT_NOT_ACTIVE,
                    "Receiver account " + receiver.id() + " is " + receiver.status(), name());
        }
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "AccountStatus";
    }
}
