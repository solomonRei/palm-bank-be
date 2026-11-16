package com.palm.domain.ach.chain;

import com.palm.domain.ach.CashBalance;
import com.palm.domain.eligibility.ReasonCode;

import java.math.BigDecimal;

/**
 * A withdrawal may take only the withdrawable cash: deposits still on hold (not yet final, could be
 * returned by the bank) and money already reserved for other withdrawals are excluded.
 */
public class WithdrawableCashHandler extends AchHandler {

    @Override
    protected Outcome check(AchContext ctx) {
        BigDecimal amount = ctx.request().amount();
        if (!ctx.request().isWithdrawal() || amount == null || amount.signum() <= 0) {
            return Outcome.CONTINUE;
        }
        CashBalance cash = ctx.cash();
        if (amount.compareTo(cash.withdrawable()) > 0) {
            ctx.reject(ReasonCode.INSUFFICIENT_WITHDRAWABLE, "Requested " + plain(amount) + " USD but only "
                    + plain(cash.withdrawable()) + " is withdrawable (cash " + plain(cash.cash()) + ", on hold "
                    + plain(cash.onHold()) + ")", name());
        }
        return Outcome.CONTINUE;
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }

    @Override
    public String name() {
        return "WithdrawableCash";
    }
}
