package com.palm.domain.ach.chain;

import com.palm.domain.ach.BankRelationshipSnapshot;
import com.palm.domain.ach.BankRelationshipStatus;
import com.palm.domain.eligibility.ReasonCode;

import java.util.Optional;

/**
 * The bank link exists, belongs to this account and is APPROVED (micro-deposits confirmed).
 * ACH is first-party only: the name on the bank account must match an owner of the brokerage
 * account (NACHA/KYC practice, Alpaca rejects mismatching names). Unknown link -> STOP.
 */
public class BankRelationshipValidHandler extends AchHandler {

    @Override
    protected Outcome check(AchContext ctx) {
        Long rid = ctx.request().bankRelationshipId();
        Optional<BankRelationshipSnapshot> found = rid == null ? Optional.empty()
                : ctx.env().bankRelationships().find(rid).filter(b -> b.accountId().equals(ctx.account().id()));
        if (found.isEmpty()) {
            ctx.reject(ReasonCode.BANK_RELATIONSHIP_NOT_FOUND, "Bank relationship " + rid
                    + " is not linked to account " + ctx.account().id(), name());
            return Outcome.STOP;
        }
        BankRelationshipSnapshot bank = found.get();
        ctx.setBank(bank);
        if (!bank.ownerNameMatches()) {
            ctx.reject(ReasonCode.THIRD_PARTY_BANK_ACCOUNT, "Bank account ..." + bank.accountNumberLast4()
                    + " is held in another name; ACH transfers are first-party only", name());
        }
        if (bank.status() != BankRelationshipStatus.APPROVED) {
            ctx.reject(ReasonCode.BANK_RELATIONSHIP_NOT_APPROVED, "Bank relationship " + bank.id() + " is "
                    + bank.status() + (bank.status() == BankRelationshipStatus.PENDING
                    ? ": confirm the micro-deposit amounts first" : ""), name());
        }
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "BankRelationshipValid";
    }
}
