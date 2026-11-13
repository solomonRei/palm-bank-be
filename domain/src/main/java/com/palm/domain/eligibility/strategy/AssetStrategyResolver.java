package com.palm.domain.eligibility.strategy;

import com.palm.domain.model.AssetType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Strategy selection component: maps an asset type to its eligibility algorithm. */
public class AssetStrategyResolver {

    private final Map<AssetType, AssetEligibilityStrategy> strategies = new EnumMap<>(AssetType.class);

    public AssetStrategyResolver(List<AssetEligibilityStrategy> available) {
        for (AssetEligibilityStrategy s : available) {
            if (strategies.put(s.assetType(), s) != null) {
                throw new IllegalStateException("Duplicate strategy for " + s.assetType());
            }
        }
    }

    public AssetEligibilityStrategy resolve(AssetType type) {
        AssetEligibilityStrategy strategy = strategies.get(type);
        if (strategy == null) {
            throw new IllegalArgumentException("No eligibility strategy for asset type " + type);
        }
        return strategy;
    }
}
