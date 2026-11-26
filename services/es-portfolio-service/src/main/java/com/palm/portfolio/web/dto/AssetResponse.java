package com.palm.portfolio.web.dto;

import com.palm.portfolio.entity.AssetEntity;
import com.palm.portfolio.entity.AssetStatus;
import com.palm.portfolio.entity.AssetType;
import com.palm.portfolio.market.MarketSession;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record AssetResponse(String code, AssetType type, String name, String currency, int quantityScale,
                            AssetStatus status, BigDecimal lastPrice, Instant priceAsOf,
                            BigDecimal previousClose, BigDecimal eodClose, LocalDate eodDate, Instant lastTradeAt,
                            String exchange, MarketSession session) {

    public static AssetResponse from(AssetEntity a) {
        return from(a, null);
    }

    public static AssetResponse from(AssetEntity a, MarketSession session) {
        return new AssetResponse(a.getCode(), a.getType(), a.getName(), a.getCurrency(), a.getQuantityScale(),
                a.getStatus(), a.getLastPrice(), a.getPriceAsOf(), a.getPreviousClose(), a.getEodClose(),
                a.getEodDate(), a.getLastTradeAt(), a.getExchange(), session);
    }
}
