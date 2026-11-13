package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.port.AccountSnapshot;

import java.math.BigDecimal;

public class BalanceHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        BigDecimal requested = ctx.request().getQuantity();
        if (requested == null || requested.signum() <= 0) {
            return Outcome.CONTINUE; // already reported by PositiveAmountHandler; balance check is meaningless
        }
        AccountSnapshot sender = ctx.sender().orElseThrow();
        String code = ctx.request().getAssetCode();
        BigDecimal available = sender.availableQuantity(code);
        if (available.compareTo(requested) < 0) {
            ctx.reject(ReasonCode.INSUFFICIENT_FUNDS,
                    "Insufficient available " + code + ": available " + available.stripTrailingZeros().toPlainString()
                            + ", requested " + requested.stripTrailingZeros().toPlainString(), name());
        }
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "Balance";
    }
}
