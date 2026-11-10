package com.palm.domain.model;

import lombok.AllArgsConstructor;
import lombok.Value;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Asset reference data. For CASH the code is a currency code (USD), for SECURITY a security
 * identifier (EDU-ACME, AAPL). {@code quantityScale} is the number of allowed decimals.
 * {@code lastPrice}/{@code priceAsOf} are an informational market quote (nullable) loaded by
 * the seed script; eligibility rules do not depend on them.
 */
@Value
@AllArgsConstructor
public class Asset {
    String code;
    AssetType type;
    String name;
    String currency;
    int quantityScale;
    AssetStatus status;
    BigDecimal lastPrice;
    Instant priceAsOf;

    public Asset(String code, AssetType type, String name, String currency, int quantityScale, AssetStatus status) {
        this(code, type, name, currency, quantityScale, status, null, null);
    }

    public boolean isSuspended() {
        return status == AssetStatus.SUSPENDED;
    }
}
