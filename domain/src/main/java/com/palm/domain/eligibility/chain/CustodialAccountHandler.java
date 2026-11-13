package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.model.RegistrationType;
import com.palm.domain.port.AccountOwner;
import com.palm.domain.port.AccountSnapshot;

/**
 * UTMA/UGMA assets are an irrevocable gift to the minor: they may only move to an account the minor
 * owns, never to the custodian's or a parent's personal account.
 */
public class CustodialAccountHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        AccountSnapshot sender = ctx.sender().orElseThrow();
        if (sender.profile().registrationType() != RegistrationType.CUSTODIAL_UTMA) {
            return Outcome.CONTINUE;
        }
        AccountSnapshot receiver = ctx.receiver().orElseThrow();
        boolean minorOwnsReceiver = sender.profile().minor()
                .map(AccountOwner::partyId)
                .filter(receiver.profile().beneficialOwnerIds()::contains)
                .isPresent();
        if (!minorOwnsReceiver) {
            ctx.reject(ReasonCode.UTMA_BENEFIT_RULE, "Custodial (UTMA) account " + sender.id()
                    + " may only transfer to an account owned by the minor", name());
        }
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "CustodialAccount";
    }
}
