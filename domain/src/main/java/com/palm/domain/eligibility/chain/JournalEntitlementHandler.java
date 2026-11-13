package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.model.AssetType;
import com.palm.domain.port.AccountSnapshot;
import com.palm.domain.port.MoneyMovementSettings;

/**
 * Account configuration (IAM) for journals: a suspended account moves nothing; each side may have
 * its direction switched off; security deliveries out and third-party transfers have their own switch.
 */
public class JournalEntitlementHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        AccountSnapshot sender = ctx.sender().orElseThrow();
        AccountSnapshot receiver = ctx.receiver().orElseThrow();
        MoneyMovementSettings out = sender.profile().settings();
        MoneyMovementSettings in = receiver.profile().settings();
        if (out.transfersSuspended()) {
            ctx.reject(ReasonCode.TRANSFERS_SUSPENDED, "Money movement is suspended on sender account " + sender.id(), name());
        }
        if (in.transfersSuspended() && !receiver.id().equals(sender.id())) {
            ctx.reject(ReasonCode.TRANSFERS_SUSPENDED, "Money movement is suspended on receiver account " + receiver.id(), name());
        }
        if (!out.journalsOutEnabled()) {
            ctx.reject(ReasonCode.JOURNAL_DIRECTION_DISABLED, "Outgoing journals are disabled for account " + sender.id(), name());
        }
        if (!in.journalsInEnabled()) {
            ctx.reject(ReasonCode.JOURNAL_DIRECTION_DISABLED, "Incoming journals are disabled for account " + receiver.id(), name());
        }
        boolean security = ctx.asset().map(a -> a.getType() == AssetType.SECURITY).orElse(false);
        if (security && !out.securitiesTransferOutEnabled()) {
            ctx.reject(ReasonCode.SECURITIES_TRANSFER_OUT_DISABLED,
                    "Security deliveries out of account " + sender.id() + " are disabled", name());
        }
        boolean thirdParty = !sender.profile().owners().isEmpty()
                && !sender.profile().isFirstPartyTo(receiver.profile());
        if (thirdParty && !out.thirdPartyTransfersEnabled()) {
            ctx.reject(ReasonCode.THIRD_PARTY_TRANSFERS_DISABLED,
                    "Third-party transfers are disabled for account " + sender.id(), name());
        }
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "JournalEntitlement";
    }
}
