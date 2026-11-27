package com.palm.portfolio.market;

import com.palm.portfolio.entity.AssetEntity;
import com.palm.portfolio.entity.AssetStatus;
import com.palm.portfolio.entity.AssetType;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Trading session of a US-listed security from the injected {@link Clock}:
 * PRE_MARKET 04:00–09:30, REGULAR 09:30–16:00, AFTER_HOURS 16:00–20:00 (America/New_York), otherwise CLOSED;
 * weekends are CLOSED; a SUSPENDED asset is HALTED. Exchange holidays are not modelled (teaching version).
 */
@Component
public class MarketSessionCalculator {

    public static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    private static final LocalTime PRE_OPEN = LocalTime.of(4, 0);
    private static final LocalTime OPEN = LocalTime.of(9, 30);
    private static final LocalTime CLOSE = LocalTime.of(16, 0);
    private static final LocalTime AFTER_CLOSE = LocalTime.of(20, 0);

    private final Clock clock;

    public MarketSessionCalculator(Clock clock) {
        this.clock = clock;
    }

    /** Session for an asset now; {@code null} for cash, which does not trade on an exchange. */
    public MarketSession sessionOf(AssetEntity asset) {
        if (asset.getType() == AssetType.CASH) {
            return null;
        }
        if (asset.getStatus() == AssetStatus.SUSPENDED) {
            return MarketSession.HALTED;
        }
        return sessionAt(clock.instant());
    }

    public MarketSession sessionAt(Instant instant) {
        ZonedDateTime ny = instant.atZone(NEW_YORK);
        DayOfWeek day = ny.getDayOfWeek();
        if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) {
            return MarketSession.CLOSED;
        }
        LocalTime t = ny.toLocalTime();
        if (t.isBefore(PRE_OPEN) || !t.isBefore(AFTER_CLOSE)) {
            return MarketSession.CLOSED;
        }
        if (t.isBefore(OPEN)) {
            return MarketSession.PRE_MARKET;
        }
        return t.isBefore(CLOSE) ? MarketSession.REGULAR : MarketSession.AFTER_HOURS;
    }

    /** Trading date in New York (the EOD close is stamped with it). */
    public LocalDate tradingDate() {
        return clock.instant().atZone(NEW_YORK).toLocalDate();
    }

    public static LocalDate tradingDateOf(Instant instant) {
        return instant == null ? null : instant.atZone(NEW_YORK).toLocalDate();
    }
}
