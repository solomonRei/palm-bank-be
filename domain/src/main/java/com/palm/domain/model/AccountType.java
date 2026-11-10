package com.palm.domain.model;

import java.util.EnumSet;
import java.util.Set;

/**
 * Account types of the educational model. Each type declares which asset kinds it may hold
 * (business rule "the receiver account supports the selected asset kind").
 */
public enum AccountType {
    /** Current account: money only. */
    CURRENT(EnumSet.of(AssetType.CASH)),
    /** Brokerage account: money and securities. */
    BROKERAGE(EnumSet.of(AssetType.CASH, AssetType.SECURITY)),
    /** Custody account: securities only. */
    CUSTODY(EnumSet.of(AssetType.SECURITY));

    private final Set<AssetType> supportedAssets;

    AccountType(Set<AssetType> supportedAssets) {
        this.supportedAssets = supportedAssets;
    }

    public boolean supports(AssetType assetType) {
        return supportedAssets.contains(assetType);
    }

    public Set<AssetType> supportedAssets() {
        return Set.copyOf(supportedAssets);
    }
}
