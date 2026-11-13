package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.model.Asset;

import java.util.Optional;

/** Resolves the asset. Unknown asset -> STOP, because receiver/balance/strategy rules depend on it. */
public class AssetKnownHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        String code = ctx.request().getAssetCode();
        Optional<Asset> asset = ctx.assets().findByCode(code);
        if (asset.isEmpty()) {
            ctx.reject(ReasonCode.UNKNOWN_ASSET, "Asset '" + code + "' is not supported", name());
            return Outcome.STOP;
        }
        ctx.setAsset(asset.get());
        ctx.result().assetType(asset.get().getType());
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "AssetKnown";
    }
}
