package com.palm.portfolio.ledger;

import com.palm.portfolio.service.DemoClock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

/**
 * Moves the {@link DemoClock} to moments that show the business calendar at work: a weekend, the evening
 * after the EOD cutoff, an exchange holiday, a few seconds before the cutoff, or straight to the next opening
 * (which lets waiting orders settle). Times are business-calendar local (New York by default).
 */
@Service
@RequiredArgsConstructor
public class DemoClockService {

    public enum Preset { REAL, WEEKEND, AFTER_CUTOFF, HOLIDAY, BEFORE_CUTOFF, MIDDAY, NEXT_OPEN }

    /** State of the demo clock for the API. */
    public record State(boolean simulated, Instant now, Instant realNow, long offsetSeconds,
                        BusinessCalendar.Window window) {
    }

    private final DemoClock clock;
    private final BusinessCalendar calendar;

    public State state() {
        return new State(clock.isSimulated(), clock.instant(), clock.realNow(), clock.offset().toSeconds(),
                calendar.window());
    }

    public State apply(Preset preset) {
        if (preset == Preset.REAL) {
            clock.reset();
            return state();
        }
        clock.setNow(at(preset));
        return state();
    }

    /** A wall-clock moment in the given zone (the calendar's zone when null). */
    public State setLocal(LocalDateTime local, String zone) {
        clock.setNow(local.atZone(zone == null ? calendar.zone() : ZoneId.of(zone)).toInstant());
        return state();
    }

    public State reset() {
        clock.reset();
        return state();
    }

    private Instant at(Preset preset) {
        ZoneId zone = calendar.zone();
        LocalDate today = clock.realNow().atZone(zone).toLocalDate();
        return switch (preset) {
            case WEEKEND -> today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY)).atTime(12, 0).atZone(zone).toInstant();
            case AFTER_CUTOFF -> businessDay(today).atTime(calendar.cutoffTime().plusHours(1)).atZone(zone).toInstant();
            case BEFORE_CUTOFF -> businessDay(today).atTime(calendar.cutoffTime().minusSeconds(2)).atZone(zone).toInstant();
            case MIDDAY -> businessDay(today).atTime(LocalTime.NOON).atZone(zone).toInstant();
            case HOLIDAY -> calendar.nextHoliday(today).orElse(today.plusDays(1)).atTime(12, 0).atZone(zone).toInstant();
            case NEXT_OPEN -> calendar.nextOpen(clock.instant()).plusSeconds(1);
            case REAL -> clock.realNow();
        };
    }

    private LocalDate businessDay(LocalDate from) {
        LocalDate d = from;
        while (!calendar.isBusinessDay(d)) {
            d = d.plusDays(1);
        }
        return d;
    }
}
