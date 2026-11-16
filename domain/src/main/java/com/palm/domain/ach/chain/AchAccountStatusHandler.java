package com.palm.domain.ach.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.model.AccountStatus;
import com.palm.domain.port.AccountOwner;
import com.palm.domain.port.AccountSnapshot;

import java.util.List;

/**
 * CLOSED accounts move no money. A FROZEN account has a debit block: deposits are accepted,
 * withdrawals are not. Account holds (AML, legal) block both; every owner must have passed KYC.
 */
public class AchAccountStatusHandler extends AchHandler {

    @Override
    protected Outcome check(AchContext ctx) {
        AccountSnapshot account = ctx.account();
        if (account.status() == AccountStatus.CLOSED
                || (account.status() == AccountStatus.FROZEN && ctx.request().isWithdrawal())) {
            ctx.reject(ReasonCode.ACCOUNT_NOT_ACTIVE, "Account " + account.id() + " is " + account.status()
                    + (account.status() == AccountStatus.FROZEN ? ": withdrawals are blocked" : ""), name());
        }
        if (!account.profile().restrictions().isEmpty()) {
            ctx.reject(ReasonCode.ACCOUNT_RESTRICTED, "Account " + account.id() + " is restricted: "
                    + String.join(", ", account.profile().restrictions().stream().sorted().toList()), name());
        }
        List<String> unverified = account.profile().owners().stream()
                .filter(o -> !o.kycVerified()).map(AccountOwner::alias).toList();
        if (!unverified.isEmpty()) {
            ctx.reject(ReasonCode.KYC_NOT_VERIFIED, "Identity verification (KYC) is not complete for "
                    + String.join(", ", unverified), name());
        }
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "AchAccountStatus";
    }
}
