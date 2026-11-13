package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.port.AccountSnapshot;

import java.util.Optional;

/** Loads both accounts through the {@code AccountDataPort}. Missing account -> STOP (other rules need the data). */
public class AccountsExistHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        Long fromId = ctx.request().getFromAccountId();
        Long toId = ctx.request().getToAccountId();
        Optional<AccountSnapshot> sender = ctx.accounts().findAccount(fromId);
        Optional<AccountSnapshot> receiver = fromId.equals(toId) ? sender : ctx.accounts().findAccount(toId);
        sender.ifPresentOrElse(ctx::setSender,
                () -> ctx.reject(ReasonCode.SENDER_ACCOUNT_NOT_FOUND, "Sender account " + fromId + " does not exist", name()));
        receiver.ifPresentOrElse(ctx::setReceiver,
                () -> ctx.reject(ReasonCode.RECEIVER_ACCOUNT_NOT_FOUND, "Receiver account " + toId + " does not exist", name()));
        return sender.isPresent() && receiver.isPresent() ? Outcome.CONTINUE : Outcome.STOP;
    }

    @Override
    public String name() {
        return "AccountsExist";
    }
}
