package com.palm.domain.ach.chain;

import com.palm.domain.ach.AchEnvironment;
import com.palm.domain.ach.AchRequest;
import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.rules.RuleHandler;

import java.time.Instant;

/**
 * Assembles and runs the ACH chain. Order matters only for STOP handlers (account, bank link) and
 * for reading: entitlement before limits, money before IRA paperwork, approval last.
 */
public final class AchChain {

    private final RuleHandler<AchContext> head;
    private final String rulesVersion;

    public AchChain(String rulesVersion) {
        this.rulesVersion = rulesVersion;
        head = new AchAccountExistsHandler();
        head.linkWith(new AchAccountStatusHandler())
                .linkWith(new AchEntitlementHandler())
                .linkWith(new BankRelationshipValidHandler())
                .linkWith(new AchAmountHandler())
                .linkWith(new BankCoolingOffHandler())
                .linkWith(new AchReturnBlockHandler())
                .linkWith(new AchDailyLimitHandler())
                .linkWith(new WithdrawableCashHandler())
                .linkWith(new AchIraRulesHandler())
                .linkWith(new AchApprovalHandler())
                .linkWith(new AchDuplicateHandler());
    }

    public EligibilityResult evaluate(AchRequest request, AchEnvironment env, Instant now) {
        EligibilityResult.Builder result = EligibilityResult.builder()
                .transferId(request.orderId() == null ? 0L : request.orderId())
                .strategy("AchChain")
                .checkedAt(now)
                .rulesVersion(rulesVersion);
        head.handle(new AchContext(request, env, now, result));
        return result.build();
    }

    public RuleHandler<AchContext> head() {
        return head;
    }
}
