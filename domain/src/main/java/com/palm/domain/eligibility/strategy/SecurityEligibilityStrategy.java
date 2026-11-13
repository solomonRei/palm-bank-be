package com.palm.domain.eligibility.strategy;

import com.palm.domain.eligibility.ConditionCode;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.eligibility.chain.ValidationContext;
import com.palm.domain.model.Asset;
import com.palm.domain.model.AssetType;
import com.palm.domain.policy.PolicyKey;
import com.palm.domain.port.AccountSnapshot;

import java.math.BigDecimal;

/**
 * Security rules: the sender holds exactly this security identifier, the quantity is a whole
 * number of units, and the quantity does not exceed the educational limit. Deliveries from
 * {@link PolicyKey#SECURITY_APPROVAL_UNITS} units (policy, default 100) need a four-eyes approval (condition).
 */
public class SecurityEligibilityStrategy implements AssetEligibilityStrategy {

    @Override
    public AssetType assetType() {
        return AssetType.SECURITY;
    }

    @Override
    public void evaluate(ValidationContext ctx) {
        Asset asset = ctx.asset().orElseThrow();
        AccountSnapshot sender = ctx.sender().orElseThrow();
        BigDecimal quantity = ctx.request().getQuantity();
        ctx.result().addCheckedRule(name() + ".SecurityIdMatches");
        if (!sender.holds(asset.getCode())) {
            ctx.reject(ReasonCode.SECURITY_NOT_HELD,
                    "Sender account does not hold security " + asset.getCode(), name());
        }
        ctx.result().addCheckedRule(name() + ".WholeUnits");
        if (quantity.stripTrailingZeros().scale() > 0) {
            ctx.reject(ReasonCode.FRACTIONAL_SECURITY_QUANTITY,
                    "Securities are transferred in whole units, got " + quantity.stripTrailingZeros().toPlainString(), name());
        }
        ctx.result().addCheckedRule(name() + ".Limit");
        BigDecimal maxUnits = ctx.policy(PolicyKey.SECURITY_MAX_UNITS);
        if (quantity.compareTo(maxUnits) > 0) {
            ctx.reject(ReasonCode.LIMIT_EXCEEDED,
                    "Single security transfer is limited to " + maxUnits.toPlainString() + " units", name());
        }
        ctx.result().addCheckedRule(name() + ".ApprovalThreshold");
        BigDecimal threshold = ctx.policy(PolicyKey.SECURITY_APPROVAL_UNITS);
        if (quantity.compareTo(threshold) >= 0) {
            ctx.result().addCondition(ConditionCode.APPROVAL_REQUIRED, "Deliveries from "
                    + threshold.toPlainString() + " units require approval by a second operator", name());
        }
    }

    @Override
    public String name() {
        return "SecurityStrategy";
    }
}
