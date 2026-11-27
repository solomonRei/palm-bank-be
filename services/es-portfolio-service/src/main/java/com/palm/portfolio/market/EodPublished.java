package com.palm.portfolio.market;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Payload of {@code market.eod.published}: the official closes of one trading day. */
public record EodPublished(LocalDate eodDate, List<Close> closes, Instant publishedAt) {

    public static final String TYPE = "MarketEodPublished";

    public record Close(String code, BigDecimal eodClose, BigDecimal previousClose, String currency) {
    }
}
