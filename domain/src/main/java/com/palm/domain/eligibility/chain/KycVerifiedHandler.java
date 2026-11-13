package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.port.AccountOwner;
import com.palm.domain.port.AccountSnapshot;

import java.util.List;

/** Customer Identification Program: every party on both accounts must have a verified identity (KYC). */
public class KycVerifiedHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        report(ctx, ctx.sender().orElseThrow());
        AccountSnapshot receiver = ctx.receiver().orElseThrow();
        if (!receiver.id().equals(ctx.sender().orElseThrow().id())) {
            report(ctx, receiver);
        }
        return Outcome.CONTINUE;
    }

    private void report(ValidationContext ctx, AccountSnapshot account) {
        List<String> unverified = account.profile().owners().stream()
                .filter(o -> !o.kycVerified())
                .map(AccountOwner::alias)
                .toList();
        if (!unverified.isEmpty()) {
            ctx.reject(ReasonCode.KYC_NOT_VERIFIED, "Identity verification (KYC) is not complete for "
                    + String.join(", ", unverified) + " on account " + account.id(), name());
        }
    }

    @Override
    public String name() {
        return "KycVerified";
    }
}
