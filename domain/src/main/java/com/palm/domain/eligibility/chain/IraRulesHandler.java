package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.IraRules;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.eligibility.TransferCategory;
import com.palm.domain.eligibility.WarningCode;
import com.palm.domain.model.Asset;
import com.palm.domain.model.AssetType;
import com.palm.domain.model.RegistrationType;
import com.palm.domain.port.AccountOwner;
import com.palm.domain.port.AccountProfile;
import com.palm.domain.port.AccountSnapshot;

import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.Optional;

/**
 * Classifies the transfer ({@link TransferCategory}) and applies IRS rules for IRAs:
 * <ul>
 *   <li>contribution (non-IRA -> IRA): cash only, owner's own money, annual limit per person
 *       (7 500 / 8 600 at 50+ in 2026), never into an inherited IRA;</li>
 *   <li>distribution (IRA -> non-IRA): only to the owner's own account, distribution form with a
 *       withholding election on file (DOCUMENT condition), tax warnings (10% before 59 1/2,
 *       25% for SIMPLE IRA in the first 2 years);</li>
 *   <li>IRA -> IRA: same owner (trustee-to-trustee), Roth never back to pre-tax, inherited only to
 *       inherited, SIMPLE IRA only to SIMPLE in the first 2 years, pre-tax -> Roth is a taxable conversion.</li>
 * </ul>
 */
public class IraRulesHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        AccountSnapshot sender = ctx.sender().orElseThrow();
        AccountSnapshot receiver = ctx.receiver().orElseThrow();
        RegistrationType from = sender.profile().registrationType();
        RegistrationType to = receiver.profile().registrationType();
        TransferCategory category = TransferCategory.classify(from, to);
        ctx.setCategory(category);
        switch (category) {
            case IRA_CONTRIBUTION -> contribution(ctx, sender, receiver);
            case IRA_DISTRIBUTION -> distribution(ctx, sender, receiver);
            case IRA_TRANSFER, ROTH_CONVERSION -> iraToIra(ctx, sender, receiver, category);
            case STANDARD -> { }
        }
        return Outcome.CONTINUE;
    }

    private void contribution(ValidationContext ctx, AccountSnapshot sender, AccountSnapshot receiver) {
        if (receiver.profile().registrationType().isInherited()) {
            ctx.reject(ReasonCode.IRA_INHERITED_RESTRICTED, "An inherited IRA cannot receive contributions", name());
            return;
        }
        Optional<Asset> asset = ctx.asset();
        if (asset.isPresent() && asset.get().getType() == AssetType.SECURITY) {
            ctx.reject(ReasonCode.IRA_INKIND_CONTRIBUTION, "IRA contributions must be made in cash; securities "
                    + "can enter an IRA only by rollover or transfer from another IRA", name());
            return;
        }
        Optional<AccountOwner> iraOwner = receiver.profile().primaryOwner();
        if (iraOwner.isEmpty() || !sender.profile().beneficialOwnerIds().contains(iraOwner.get().partyId())) {
            ctx.reject(ReasonCode.IRA_THIRD_PARTY_FUNDS, "IRA " + receiver.id()
                    + " can only be funded from an account of its owner", name());
            return;
        }
        BigDecimal amount = ctx.request().getQuantity();
        if (amount == null || amount.signum() <= 0) {
            return;
        }
        int year = ctx.now().atZone(ZoneOffset.UTC).getYear();
        IraRules.contributionLimitViolation(iraOwner.get(), year, amount, ctx.history())
                .ifPresent(msg -> ctx.reject(ReasonCode.IRA_CONTRIBUTION_LIMIT_EXCEEDED, msg, name()));
    }

    private void distribution(ValidationContext ctx, AccountSnapshot sender, AccountSnapshot receiver) {
        AccountProfile ira = sender.profile();
        Optional<AccountOwner> owner = ira.primaryOwner();
        if (owner.isEmpty() || !receiver.profile().beneficialOwnerIds().contains(owner.get().partyId())) {
            ctx.reject(ReasonCode.IRA_DISTRIBUTION_THIRD_PARTY, "IRA distributions are paid only to an account of "
                    + "the IRA owner; move the money to the owner first", name());
            return;
        }
        IraRules.distributionConsequences(sender, ctx.authorizations(), ctx.now(), ctx.result(), name());
    }

    private void iraToIra(ValidationContext ctx, AccountSnapshot sender, AccountSnapshot receiver,
                          TransferCategory category) {
        AccountProfile from = sender.profile();
        AccountProfile to = receiver.profile();
        Optional<Long> fromOwner = from.primaryOwner().map(AccountOwner::partyId);
        if (fromOwner.isEmpty() || !fromOwner.equals(to.primaryOwner().map(AccountOwner::partyId))) {
            ctx.reject(ReasonCode.IRA_OWNER_MISMATCH, "IRA assets move only between IRAs of the same owner", name());
        }
        if (from.registrationType().isInherited() != to.registrationType().isInherited()) {
            ctx.reject(ReasonCode.IRA_INHERITED_RESTRICTED, "Inherited IRA assets move only to another inherited IRA", name());
        }
        if (from.registrationType().isRoth() && !to.registrationType().isRoth()) {
            ctx.reject(ReasonCode.IRA_ROTH_TO_PRE_TAX, "Roth IRA assets cannot move to a pre-tax IRA", name());
        }
        if (from.registrationType() == RegistrationType.IRA_SIMPLE
                && to.registrationType() != RegistrationType.IRA_SIMPLE
                && IraRules.withinSimpleTwoYears(from, ctx.now())) {
            ctx.reject(ReasonCode.SIMPLE_IRA_TWO_YEAR_RULE, "During the first 2 years a SIMPLE IRA can transfer "
                    + "only to another SIMPLE IRA (opened " + from.openedAt() + ")", name());
        }
        if (category == TransferCategory.ROTH_CONVERSION) {
            ctx.result().addWarning(WarningCode.ROTH_CONVERSION_TAXABLE, "Converting pre-tax IRA assets to Roth "
                    + "is taxable income in the year of conversion", name());
        }
    }

    @Override
    public String name() {
        return "IraRules";
    }
}
