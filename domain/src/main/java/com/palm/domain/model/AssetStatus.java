package com.palm.domain.model;

/**
 * SUSPENDED = trading/transfer halt on the asset (educational rule).
 * RESTRICTED = security carries a restrictive legend (SEC Rule 144): it cannot be moved until the
 * legend is removed with the issuer's consent.
 */
public enum AssetStatus {
    ACTIVE,
    SUSPENDED,
    RESTRICTED
}
