package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.AuthorizationRef;
import com.palm.domain.eligibility.ConditionCode;
import com.palm.domain.eligibility.TransferCategory;
import com.palm.domain.model.Asset;
import com.palm.domain.policy.PolicyKey;
import com.palm.domain.port.AccountSnapshot;
import com.palm.domain.port.AuthorizationType;
import com.palm.domain.port.TransferAuthorization;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Third-party transfers (receiver title differs from the sender's) need a document on file:
 * a Standing LOA (SLOA) for this payee, or a one-time LOA. The document must cover the payee, the
 * asset and the amount. On top of that:
 * <ul>
 *   <li>JOINT / TRUST / CORPORATE senders: the document must be signed by every owner/signer;</li>
 *   <li>transfers worth {@link PolicyKey#MEDALLION_THRESHOLD} (policy, default 100 000) or more need a
 *       Medallion Signature Guarantee.</li>
 * </ul>
 * Missing documents are DOCUMENT conditions: the transfer is ELIGIBLE in principle, but execution is
 * blocked until the document is registered in IAM and the check is repeated.
 * IRA flows are skipped: {@link IraRulesHandler} already requires them to stay with the owner.
 */
public class ThirdPartyAuthorizationHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        AccountSnapshot sender = ctx.sender().orElseThrow();
        AccountSnapshot receiver = ctx.receiver().orElseThrow();
        BigDecimal quantity = ctx.request().getQuantity();
        if (ctx.category() != TransferCategory.STANDARD || sender.profile().owners().isEmpty()
                || sender.profile().isFirstPartyTo(receiver.profile()) || quantity == null || quantity.signum() <= 0) {
            return Outcome.CONTINUE;
        }
        String assetCode = ctx.request().getAssetCode();
        List<TransferAuthorization> onFile = ctx.authorizations().findActive(sender.id(), ctx.now());
        Optional<TransferAuthorization> document = onFile.stream()
                .filter(a -> a.type() == AuthorizationType.SLOA || a.type() == AuthorizationType.LOA)
                .filter(a -> a.covers(receiver.id(), assetCode, quantity))
                .min(Comparator.comparing(a -> a.type() == AuthorizationType.SLOA ? 0 : 1)); // standing first
        if (document.isEmpty()) {
            ctx.result().addCondition(ConditionCode.LOA_REQUIRED, "Third-party transfer to account " + receiver.id()
                    + " requires a LOA or SLOA naming this payee and covering " + quantity.stripTrailingZeros()
                    .toPlainString() + " " + assetCode, name());
            return Outcome.CONTINUE;
        }
        TransferAuthorization doc = document.get();
        ctx.result().authorization(new AuthorizationRef(doc.id(), doc.type()));
        if (sender.profile().registrationType().requiresAllSigners() && !doc.signedByAllOwners()) {
            ctx.result().addCondition(ConditionCode.ALL_OWNER_SIGNATURES_REQUIRED, doc.type() + " " + doc.id()
                    + " must be signed by every owner of the " + sender.profile().registrationType() + " account", name());
        }
        BigDecimal value = marketValue(ctx.asset(), quantity);
        BigDecimal medallion = ctx.policy(PolicyKey.MEDALLION_THRESHOLD);
        if (value.compareTo(medallion) >= 0 && !doc.medallionGuaranteed()) {
            ctx.result().addCondition(ConditionCode.MEDALLION_GUARANTEE_REQUIRED, "Transfer value "
                    + value.stripTrailingZeros().toPlainString() + " reaches " + medallion.toPlainString()
                    + ": the " + doc.type() + " needs a Medallion Signature Guarantee", name());
        }
        return Outcome.CONTINUE;
    }

    private static BigDecimal marketValue(Optional<Asset> asset, BigDecimal quantity) {
        BigDecimal price = asset.map(Asset::getLastPrice).orElse(null);
        return price == null ? quantity : quantity.multiply(price);
    }

    @Override
    public String name() {
        return "ThirdPartyAuthorization";
    }
}
