package com.palm.domain.ach.chain;

import com.palm.domain.eligibility.ConditionCode;
import com.palm.domain.policy.PolicyKey;

import java.math.BigDecimal;

/** Large withdrawals ({@link PolicyKey#ACH_WITHDRAWAL_APPROVAL_THRESHOLD}) need a four-eyes approval. */
public class AchApprovalHandler extends AchHandler {

    @Override
    protected Outcome check(AchContext ctx) {
        BigDecimal amount = ctx.request().amount();
        BigDecimal threshold = ctx.policy(PolicyKey.ACH_WITHDRAWAL_APPROVAL_THRESHOLD);
        if (ctx.request().isWithdrawal() && amount != null && amount.compareTo(threshold) >= 0
                && !ctx.result().hasCondition(ConditionCode.APPROVAL_REQUIRED)) {
            ctx.result().addCondition(ConditionCode.APPROVAL_REQUIRED, "ACH withdrawals from "
                    + threshold.toPlainString() + " USD require approval by a second operator", name());
        }
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "AchApproval";
    }
}
