package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.ReasonCode;

import java.math.BigDecimal;

public class PositiveAmountHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        BigDecimal quantity = ctx.request().getQuantity();
        if (quantity == null || quantity.signum() <= 0) {
            ctx.reject(ReasonCode.NON_POSITIVE_AMOUNT,
                    "Amount/quantity must be positive, got " + (quantity == null ? "null" : quantity.stripTrailingZeros().toPlainString()), name());
        }
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "PositiveAmount";
    }
}
