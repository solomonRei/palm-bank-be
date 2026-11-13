package com.palm.domain.eligibility.strategy;

import com.palm.domain.eligibility.ConditionCode;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.eligibility.chain.ValidationContext;
import com.palm.domain.policy.PolicyKey;
import com.palm.domain.model.Asset;
import com.palm.domain.model.AssetType;
import com.palm.domain.port.AccountSnapshot;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;

/**
 * Cash rules:
 * <ul>
 *   <li>no currency conversion: the receiver must settle in the transfer currency;</li>
 *   <li>precision limited by the currency scale (2 decimals);</li>
 *   <li>single-transfer limit ({@link PolicyKey#CASH_SINGLE_LIMIT}, default 1 000 000);</li>
 *   <li>daily outgoing limit per sender account type and currency (calendar day, UTC):
 *       {@link PolicyKey#CASH_DAILY_LIMIT}, defaults CURRENT 5 000, BROKERAGE 50 000 - counts COMPLETED
 *       transfers of the day plus this one;</li>
 *   <li>amounts from {@link PolicyKey#CASH_APPROVAL_THRESHOLD} (default 3 000) are ELIGIBLE only with a
 *       four-eyes approval (condition, not a reason).</li>
 * </ul>
 * Thresholds are policies: code defaults that a deployment can override per scope.
 */
public class CashEligibilityStrategy implements AssetEligibilityStrategy {

    @Override
    public AssetType assetType() {
        return AssetType.CASH;
    }

    @Override
    public void evaluate(ValidationContext ctx) {
        Asset asset = ctx.asset().orElseThrow();
        AccountSnapshot sender = ctx.sender().orElseThrow();
        AccountSnapshot receiver = ctx.receiver().orElseThrow();
        BigDecimal amount = ctx.request().getQuantity();

        ctx.result().addCheckedRule(name() + ".CurrencyCompatible");
        if (!asset.getCurrency().equals(receiver.settlementCurrency())) {
            ctx.reject(ReasonCode.CURRENCY_MISMATCH, "Receiver account settles in " + receiver.settlementCurrency()
                    + " but transfer is in " + asset.getCurrency() + "; conversion is not supported", name());
        }
        ctx.result().addCheckedRule(name() + ".Precision");
        if (amount.stripTrailingZeros().scale() > asset.getQuantityScale()) {
            ctx.reject(ReasonCode.PRECISION_EXCEEDED, "Cash amount may have at most "
                    + asset.getQuantityScale() + " decimal places", name());
        }
        ctx.result().addCheckedRule(name() + ".Limit");
        BigDecimal maxAmount = ctx.policy(PolicyKey.CASH_SINGLE_LIMIT);
        if (amount.compareTo(maxAmount) > 0) {
            ctx.reject(ReasonCode.LIMIT_EXCEEDED, "Single cash transfer is limited to "
                    + maxAmount.toPlainString() + " " + asset.getCurrency(), name());
        }
        if (amount.signum() > 0) {
            checkDailyLimit(ctx, sender, asset, amount);
            ctx.result().addCheckedRule(name() + ".ApprovalThreshold");
            BigDecimal threshold = ctx.policy(PolicyKey.CASH_APPROVAL_THRESHOLD);
            if (amount.compareTo(threshold) >= 0) {
                ctx.result().addCondition(ConditionCode.APPROVAL_REQUIRED, "Cash transfers from "
                        + threshold.toPlainString() + " require approval by a second operator", name());
            }
        }
    }

    private void checkDailyLimit(ValidationContext ctx, AccountSnapshot sender, Asset asset, BigDecimal amount) {
        ctx.result().addCheckedRule(name() + ".DailyLimit");
        BigDecimal limit = ctx.policy(PolicyKey.CASH_DAILY_LIMIT);
        Instant startOfDay = ctx.now().atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant();
        BigDecimal usedToday = ctx.history().executedOutgoingSince(sender.id(), asset.getCode(), startOfDay);
        if (usedToday.add(amount).compareTo(limit) > 0) {
            ctx.reject(ReasonCode.DAILY_LIMIT_EXCEEDED, "Daily outgoing limit for " + sender.type() + " accounts is "
                    + limit.toPlainString() + " " + asset.getCurrency() + "; already sent today "
                    + usedToday.stripTrailingZeros().toPlainString() + ", requested "
                    + amount.stripTrailingZeros().toPlainString(), name());
        }
    }

    @Override
    public String name() {
        return "CashStrategy";
    }
}
