package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.ReasonCode;

public class DistinctAccountsHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        if (ctx.request().getFromAccountId().equals(ctx.request().getToAccountId())) {
            ctx.reject(ReasonCode.SAME_ACCOUNT, "Sender and receiver must be different accounts", name());
        }
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "DistinctAccounts";
    }
}
