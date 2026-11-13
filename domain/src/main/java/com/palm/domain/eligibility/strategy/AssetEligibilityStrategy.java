package com.palm.domain.eligibility.strategy;

import com.palm.domain.eligibility.chain.ValidationContext;
import com.palm.domain.model.AssetType;

/**
 * PATTERN: Strategy (behavioral).
 * <p>
 * Asset-specific eligibility algorithm. The evaluator picks the strategy by asset type at run time,
 * the external API stays the same for cash and securities.
 */
public interface AssetEligibilityStrategy {

    AssetType assetType();

    /** Adds asset-specific reasons to the context (never throws on business violations). */
    void evaluate(ValidationContext ctx);

    String name();
}
