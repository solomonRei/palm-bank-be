package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.model.Asset;
import com.palm.domain.port.AccountSnapshot;

public class ReceiverSupportsAssetHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        AccountSnapshot receiver = ctx.receiver().orElseThrow();
        Asset asset = ctx.asset().orElseThrow();
        if (!receiver.type().supports(asset.getType())) {
            ctx.reject(ReasonCode.RECEIVER_DOES_NOT_SUPPORT_ASSET,
                    "Receiver account type " + receiver.type() + " does not accept " + asset.getType(), name());
        }
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "ReceiverSupportsAsset";
    }
}
