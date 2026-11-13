package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.model.AssetStatus;

/**
 * Restricted (legended) securities - SEC Rule 144 - cannot move until the legend is removed
 * with the issuer's consent. AssetKnownHandler stops the chain earlier if the asset is unknown.
 */
public class RestrictedSecurityHandler extends ValidationHandler {

    @Override
    protected Outcome check(ValidationContext ctx) {
        ctx.asset().filter(a -> a.getStatus() == AssetStatus.RESTRICTED).ifPresent(a ->
                ctx.reject(ReasonCode.RESTRICTED_SECURITY, a.getCode() + " carries a restrictive legend (Rule 144); "
                        + "the legend must be removed before the security can be transferred", name()));
        return Outcome.CONTINUE;
    }

    @Override
    public String name() {
        return "RestrictedSecurity";
    }
}
