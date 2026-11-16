package com.palm.domain.ach.chain;

import com.palm.domain.eligibility.ReasonCode;

/** Loads the brokerage account; nothing else can be checked without it (STOP). */
public class AchAccountExistsHandler extends AchHandler {

    @Override
    protected Outcome check(AchContext ctx) {
        Long id = ctx.request().accountId();
        return ctx.env().accounts().findAccount(id).map(a -> {
            ctx.setAccount(a);
            return Outcome.CONTINUE;
        }).orElseGet(() -> {
            ctx.reject(ReasonCode.ACCOUNT_NOT_FOUND, "Account " + id + " does not exist", name());
            return Outcome.STOP;
        });
    }

    @Override
    public String name() {
        return "AchAccountExists";
    }
}
