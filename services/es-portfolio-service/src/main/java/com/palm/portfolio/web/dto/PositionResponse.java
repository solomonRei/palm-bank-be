package com.palm.portfolio.web.dto;

import com.palm.portfolio.entity.AssetType;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * {@code marketValue = quantity × price} (CASH price is 1); null when the security has no quote.
 * {@code price}/{@code priceDate} follow the requested price basis; {@code lastPrice} is always the last trade.
 */
public record PositionResponse(String assetCode, AssetType assetType, BigDecimal quantity, BigDecimal lastPrice,
                               BigDecimal price, LocalDate priceDate, BigDecimal marketValue, String currency) {
}
