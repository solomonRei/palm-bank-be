package com.palm.api.responses;

import com.palm.domain.model.Asset;
import com.palm.domain.model.AssetStatus;
import com.palm.domain.model.AssetType;

import java.math.BigDecimal;
import java.time.Instant;

public record AssetResponse(String code, AssetType type, String name, String currency, int quantityScale,
                            AssetStatus status, BigDecimal lastPrice, Instant priceAsOf) {
    public static AssetResponse from(Asset a) {
        return new AssetResponse(a.getCode(), a.getType(), a.getName(), a.getCurrency(), a.getQuantityScale(),
                a.getStatus(), a.getLastPrice(), a.getPriceAsOf());
    }
}
