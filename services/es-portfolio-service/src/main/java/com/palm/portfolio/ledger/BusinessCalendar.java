package com.palm.portfolio.ledger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * When the brokerage processes money movement: business days (Mon-Fri without exchange holidays) between
 * {@code open} and {@code cutoff} in {@code zone} - by default the US regular session, 09:30-16:00 New York,
 * whose close is the end of day (EOD) that positions and prices are stamped with.
 * <p>
 * Work received outside the window, or that would not finish before the cutoff, is carried to the next
 * business day's open. {@code palm.business-hours.enabled=false} processes around the clock (tests).
 */
@Component
public class BusinessCalendar {

    /** NYSE holidays (observed dates) 2026-2027; extend with {@code palm.business-hours.holidays}. */
    static final String DEFAULT_HOLIDAYS = "2026-01-01,2026-01-19,2026-02-16,2026-04-03,2026-05-25,2026-06-19,"
            + "2026-07-03,2026-09-07,2026-11-26,2026-12-25,2027-01-01,2027-01-18,2027-02-15,2027-03-26,2027-05-31,"
            + "2027-06-18,2027-07-05,2027-09-06,2027-11-25,2027-12-24";

    /** The processing window right now, for the API. */
    public record Window(boolean enabled, boolean open, String zone, LocalTime opensAt, LocalTime cutoff,
                         Instant now, Instant nextOpen, Instant closesAt, String reason) {
    }

    private final Clock clock;
    private final boolean enabled;
    private final ZoneId zone;
    private final LocalTime open;
    private final LocalTime cutoff;
    private final Set<LocalDate> holidays;

    public BusinessCalendar(Clock clock,
                            @Value("${palm.business-hours.enabled:true}") boolean enabled,
                            @Value("${palm.business-hours.zone:America/New_York}") String zone,
                            @Value("${palm.business-hours.open:09:30}") String open,
                            @Value("${palm.business-hours.cutoff:16:00}") String cutoff,
                            @Value("${palm.business-hours.holidays:" + DEFAULT_HOLIDAYS + "}") String holidays) {
        this.clock = clock;
        this.enabled = enabled;
        this.zone = ZoneId.of(zone);
        this.open = LocalTime.parse(open);
        this.cutoff = LocalTime.parse(cutoff);
        this.holidays = Arrays.stream(holidays.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .map(LocalDate::parse).collect(Collectors.toUnmodifiableSet());
    }

    public boolean isBusinessDay(LocalDate day) {
        DayOfWeek d = day.getDayOfWeek();
        return d != DayOfWeek.SATURDAY && d != DayOfWeek.SUNDAY && !holidays.contains(day);
    }

    public boolean isOpen(Instant at) {
        if (!enabled) {
            return true;
        }
        ZonedDateTime local = at.atZone(zone);
        LocalTime t = local.toLocalTime();
        return isBusinessDay(local.toLocalDate()) && !t.isBefore(open) && t.isBefore(cutoff);
    }

    /** {@code at} itself when the window is open, otherwise the next opening. */
    public Instant nextOpen(Instant at) {
        if (isOpen(at)) {
            return at;
        }
        ZonedDateTime local = at.atZone(zone);
        LocalDate day = local.toLocalDate();
        if (!isBusinessDay(day) || !local.toLocalTime().isBefore(open)) {
            day = day.plusDays(1);
        }
        while (!isBusinessDay(day)) {
            day = day.plusDays(1);
        }
        return day.atTime(open).atZone(zone).toInstant();
    }

    /** Cutoff of the business day that contains {@code at} (which must be inside the window). */
    private Instant cutoffOf(Instant at) {
        return at.atZone(zone).toLocalDate().atTime(cutoff).atZone(zone).toInstant();
    }

    /**
     * When work of the given length, received at {@code at}, is done: it starts at the next opening and,
     * if it cannot finish before that day's cutoff, starts again at the following opening.
     */
    public Instant completionTime(Instant at, Duration work) {
        if (!enabled) {
            return at.plus(work);
        }
        Instant start = nextOpen(at);
        Instant end = start.plus(work);
        if (end.isAfter(cutoffOf(start))) {
            start = nextOpen(cutoffOf(start));
            end = start.plus(work);
        }
        return end;
    }

    /** Why work received at {@code at} has to wait, or {@code null} when it does not. */
    public String waitReason(Instant at) {
        if (isOpen(at)) {
            return null;
        }
        ZonedDateTime local = at.atZone(zone);
        String when = !isBusinessDay(local.toLocalDate())
                ? (holidays.contains(local.toLocalDate()) ? "an exchange holiday" : "a weekend")
                : local.toLocalTime().isBefore(open) ? "before the open" : "after the " + cutoff + " cutoff (EOD)";
        return "Received " + when + "; processing starts at the next business window (" + open + "-" + cutoff
                + " " + zone + ", Mon-Fri)";
    }

    /** The first exchange holiday on or after {@code from}, if one is configured. */
    public java.util.Optional<LocalDate> nextHoliday(LocalDate from) {
        return holidays.stream().filter(d -> !d.isBefore(from)).min(LocalDate::compareTo);
    }

    public ZoneId zone() {
        return zone;
    }

    public LocalTime openTime() {
        return open;
    }

    public LocalTime cutoffTime() {
        return cutoff;
    }

    public Window window() {
        Instant now = clock.instant();
        boolean isOpen = isOpen(now);
        Instant next = isOpen ? now : nextOpen(now);
        return new Window(enabled, isOpen, zone.getId(), open, cutoff, now, next,
                enabled && isOpen ? cutoffOf(now) : null, waitReason(now));
    }
}
