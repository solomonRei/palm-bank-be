package com.palm.portfolio.market;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Quote of one asset. {@code change = lastPrice − previousClose}, {@code changePct} in percent.
 * {@code eodClose}/{@code eodDate} is the official close the portfolio is valued at by default.
 */
public record QuoteResponse(String code, BigDecimal lastPrice, Instant lastTradeAt, BigDecimal previousClose,
                            BigDecimal change, BigDecimal changePct, BigDecimal eodClose, LocalDate eodDate,
                            MarketSession session, String currency) {
}
