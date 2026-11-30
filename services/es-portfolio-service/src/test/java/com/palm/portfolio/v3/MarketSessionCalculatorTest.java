package com.palm.portfolio.v3;

import com.palm.portfolio.entity.AssetEntity;
import com.palm.portfolio.entity.AssetStatus;
import com.palm.portfolio.entity.AssetType;
import com.palm.portfolio.market.MarketSession;
import com.palm.portfolio.market.MarketSessionCalculator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class MarketSessionCalculatorTest {

    private static MarketSessionCalculator at(String instant) {
        return new MarketSessionCalculator(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC));
    }

    private static AssetEntity security(AssetStatus status) {
        AssetEntity a = new AssetEntity();
        a.setCode("T");
        a.setType(AssetType.SECURITY);
        a.setStatus(status);
        return a;
    }

    /** 2026-12-03 is a Thursday; New York is UTC−5 in December (EST). */
    @ParameterizedTest
    @CsvSource({
            "2026-12-03T08:59:59Z, CLOSED",       // 03:59 NY
            "2026-12-03T09:00:00Z, PRE_MARKET",   // 04:00
            "2026-12-03T14:29:59Z, PRE_MARKET",   // 09:29:59
            "2026-12-03T14:30:00Z, REGULAR",      // 09:30 opening bell
            "2026-12-03T20:59:59Z, REGULAR",      // 15:59:59
            "2026-12-03T21:00:00Z, AFTER_HOURS",  // 16:00 closing bell
            "2026-12-04T00:59:59Z, AFTER_HOURS",  // 19:59:59
            "2026-12-04T01:00:00Z, CLOSED",       // 20:00
            "2026-12-05T15:00:00Z, CLOSED",       // Saturday 10:00
            "2026-12-06T15:00:00Z, CLOSED"        // Sunday 10:00
    })
    void sessionsByNewYorkClock(String instant, MarketSession expected) {
        assertThat(at(instant).sessionOf(security(AssetStatus.ACTIVE))).isEqualTo(expected);
    }

    @Test
    void summerTimeShiftsTheOpenByAnHour() {
        // 2026-07-01 (EDT, UTC−4): 13:30Z is 09:30 in New York
        assertThat(at("2026-07-01T13:30:00Z").sessionOf(security(AssetStatus.ACTIVE))).isEqualTo(MarketSession.REGULAR);
        assertThat(at("2026-07-01T13:29:00Z").sessionOf(security(AssetStatus.ACTIVE))).isEqualTo(MarketSession.PRE_MARKET);
    }

    @Test
    void suspendedIsHaltedAndCashHasNoSession() {
        MarketSessionCalculator regular = at("2026-12-03T15:00:00Z");
        assertThat(regular.sessionOf(security(AssetStatus.SUSPENDED))).isEqualTo(MarketSession.HALTED);
        assertThat(regular.sessionOf(security(AssetStatus.RESTRICTED))).isEqualTo(MarketSession.REGULAR);
        AssetEntity usd = security(AssetStatus.ACTIVE);
        usd.setType(AssetType.CASH);
        assertThat(regular.sessionOf(usd)).isNull();
    }

    @Test
    void tradingDateIsTheNewYorkDate() {
        // 02:00 UTC on Dec 4 is still Dec 3 in New York
        assertThat(at("2026-12-04T02:00:00Z").tradingDate()).isEqualTo(LocalDate.of(2026, 12, 3));
    }
}
