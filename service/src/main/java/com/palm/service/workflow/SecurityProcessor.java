package com.palm.service.workflow;

import com.palm.domain.model.SettlementReceipt;
import com.palm.persistence.model.PositionEntity;

import java.math.BigDecimal;

/** Concrete product: delivers whole units of a security free of payment. */
public class SecurityProcessor implements TransferProcessor {

    @Override
    public SettlementReceipt settle(SettlementContext ctx) {
        // whole units only; throws ArithmeticException on a fractional quantity
        BigDecimal units = new BigDecimal(ctx.request().getQuantity().toBigIntegerExact());
        ctx.senderPosition().debit(units);
        PositionEntity target = ctx.receiverPositionOrCreate();
        target.credit(units);
        String note = "FREE_OF_PAYMENT_DELIVERY " + units.toPlainString() + " unit(s) of " + ctx.asset().getCode()
                + " from account " + ctx.request().getFromAccountId() + " to account " + ctx.request().getToAccountId();
        return new SettlementReceipt(name(), note, ctx.senderPosition().getQuantity(), target.getQuantity());
    }

    @Override
    public String name() {
        return "SecurityProcessor";
    }
}
