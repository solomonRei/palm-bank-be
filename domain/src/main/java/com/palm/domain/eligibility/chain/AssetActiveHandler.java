package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.model.Asset;

/** A SUSPENDED asset (trading halt) cannot be transferred. Added to the chain without changing other links. */
public class AssetActiveHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        Asset asset = ctx.asset().orElseThrow();
        if (asset.isSuspended()) {
            ctx.reject(ReasonCode.ASSET_SUSPENDED, "Asset " + asset.getCode() + " is suspended; transfers are halted", name());
        }
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "AssetActive";
    }
}
