package com.palm.portfolio.web.dto;

import com.palm.portfolio.entity.AssetStatus;
import com.palm.portfolio.entity.AssetType;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public record AssetUpsertRequest(@NotNull AssetType type,
                                 @NotBlank @Size(max = 128) String name,
                                 @NotNull @Pattern(regexp = "[A-Za-z]{3}") String currency,
                                 @Min(0) @Max(4) int quantityScale,
                                 AssetStatus status,
                                 @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal lastPrice,
                                 Instant priceAsOf,
                                 @Size(max = 16) String exchange) {
}
