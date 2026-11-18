package com.palm.service.workflow;

import com.palm.domain.model.SettlementReceipt;
import com.palm.persistence.model.PositionEntity;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Concrete product: moves money; the amount is normalised to the currency scale. */
public class CashProcessor implements TransferProcessor {

    @Override
    public SettlementReceipt settle(SettlementContext ctx) {
        int scale = ctx.asset().getQuantityScale();
        // eligibility guarantees the amount fits the scale; UNNECESSARY fails loudly otherwise
        BigDecimal amount = ctx.request().getQuantity().setScale(scale, RoundingMode.UNNECESSARY);
        ctx.senderPosition().debit(amount);
        PositionEntity target = ctx.receiverPositionOrCreate();
        target.credit(amount);
        String note = "CASH_MOVEMENT " + amount.toPlainString() + " " + ctx.asset().getCurrency()
                + " from account " + ctx.request().getFromAccountId() + " to account " + ctx.request().getToAccountId();
        return new SettlementReceipt(name(), note, ctx.senderPosition().getQuantity(), target.getQuantity());
    }

    @Override
    public String name() {
        return "CashProcessor";
    }
}
