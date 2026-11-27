package com.palm.portfolio.ledger;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class BusinessCalendarTest {

    private static final ZoneId NY = ZoneId.of("America/New_York");

    private static Instant ny(String localDateTime) {
        return java.time.LocalDateTime.parse(localDateTime).atZone(NY).toInstant();
    }

    private final BusinessCalendar calendar = new BusinessCalendar(Clock.systemUTC(), true, "America/New_York",
            "09:30", "16:00", BusinessCalendar.DEFAULT_HOLIDAYS);

    @Test
    void insideTheWindowWorkFinishesRightAway() {
        Instant at = ny("2026-12-02T11:00:00");      // Wednesday
        assertThat(calendar.isOpen(at)).isTrue();
        assertThat(calendar.waitReason(at)).isNull();
        assertThat(calendar.completionTime(at, Duration.ofSeconds(5))).isEqualTo(at.plusSeconds(5));
    }

    @Test
    void afterTheCutoffWorkWaitsForTheNextOpen() {
        Instant at = ny("2026-12-02T17:10:00");
        assertThat(calendar.isOpen(at)).isFalse();
        assertThat(calendar.nextOpen(at)).isEqualTo(ny("2026-12-03T09:30:00"));
        assertThat(calendar.waitReason(at)).contains("cutoff (EOD)");
    }

    @Test
    void beforeTheOpenWorkStartsTheSameDay() {
        assertThat(calendar.nextOpen(ny("2026-12-02T07:00:00"))).isEqualTo(ny("2026-12-02T09:30:00"));
    }

    @Test
    void weekendsAndHolidaysAreSkipped() {
        assertThat(calendar.nextOpen(ny("2026-12-05T12:00:00"))).isEqualTo(ny("2026-12-07T09:30:00")); // Sat -> Mon
        // Thursday 24 Dec after cutoff, 25 Dec holiday -> Monday 28 Dec
        assertThat(calendar.nextOpen(ny("2026-12-24T18:00:00"))).isEqualTo(ny("2026-12-28T09:30:00"));
        assertThat(calendar.waitReason(ny("2026-12-25T12:00:00"))).contains("holiday");
    }

    @Test
    void workThatCannotFinishBeforeTheCutoffIsCarriedOver() {
        Instant at = ny("2026-12-04T15:00:00");      // Friday, one hour before EOD
        Instant done = calendar.completionTime(at, Duration.ofHours(2));
        assertThat(ZonedDateTime.ofInstant(done, NY).toLocalDateTime().toString()).isEqualTo("2026-12-07T11:30");
    }

    @Test
    void disabledCalendarIsAlwaysOpen() {
        BusinessCalendar always = new BusinessCalendar(Clock.systemUTC(), false, "America/New_York", "09:30",
                "16:00", "");
        Instant sunday = ny("2026-12-06T03:00:00");
        assertThat(always.isOpen(sunday)).isTrue();
        assertThat(always.completionTime(sunday, Duration.ofSeconds(5))).isEqualTo(sunday.plusSeconds(5));
    }
}
