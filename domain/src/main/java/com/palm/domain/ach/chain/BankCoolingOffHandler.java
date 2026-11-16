package com.palm.domain.ach.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.policy.PolicyKey;

import java.time.Duration;
import java.time.Instant;

/**
 * Account-takeover protection: no withdrawals to a bank link approved less than
 * {@link PolicyKey#ACH_COOLING_OFF_DAYS} days ago (brokers hold new links for several days).
 */
public class BankCoolingOffHandler extends AchHandler {

    @Override
    protected Outcome check(AchContext ctx) {
        if (!ctx.request().isWithdrawal()) {
            return Outcome.CONTINUE;
        }
        ctx.bank().filter(b -> b.approvedAt() != null).ifPresent(bank -> {
            int days = ctx.policy(PolicyKey.ACH_COOLING_OFF_DAYS).intValue();
            Instant allowedFrom = bank.approvedAt().plus(Duration.ofDays(days));
            if (ctx.now().isBefore(allowedFrom)) {
                ctx.reject(ReasonCode.BANK_COOLING_OFF, "Bank relationship " + bank.id() + " was linked on "
                        + bank.approvedAt() + "; withdrawals to a new bank account are allowed from " + allowedFrom, name());
            }
        });
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "BankCoolingOff";
    }
}
