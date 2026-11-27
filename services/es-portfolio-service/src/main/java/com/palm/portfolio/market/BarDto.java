package com.palm.portfolio.market;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One daily bar, as returned by {@code GET /market/bars/{code}} and accepted by {@code PUT}. */
public record BarDto(@NotNull LocalDate date,
                     @NotNull @Positive BigDecimal open,
                     @NotNull @Positive BigDecimal high,
                     @NotNull @Positive BigDecimal low,
                     @NotNull @Positive BigDecimal close,
                     @Positive BigDecimal adjClose,
                     @PositiveOrZero Long volume) {

    static BarDto from(PriceBarEntity b) {
        return new BarDto(b.getBarDate(), b.getOpen(), b.getHigh(), b.getLow(), b.getClose(), b.getAdjClose(),
                b.getVolume());
    }
}
