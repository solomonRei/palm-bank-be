package com.palm.portfolio.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The service clock, with a shift for demonstrations: "pretend it is Saturday" moves every time-based
 * decision of EsPortfolio (business window, journal and ACH settlement, cash holds, market session) to the
 * simulated moment, while the clock keeps ticking from there. {@link #reset()} returns to real time.
 */
public class DemoClock extends Clock {

    private final Clock base;
    private final AtomicReference<Duration> offset;

    public DemoClock(Clock base) {
        this(base, new AtomicReference<>(Duration.ZERO));
    }

    private DemoClock(Clock base, AtomicReference<Duration> offset) {
        this.base = base;
        this.offset = offset;
    }

    @Override
    public Instant instant() {
        return base.instant().plus(offset.get());
    }

    @Override
    public ZoneId getZone() {
        return base.getZone();
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return new DemoClock(base.withZone(zone), offset);   // shares the shift
    }

    /** From now on the clock reads {@code at} and keeps ticking. */
    public void setNow(Instant at) {
        offset.set(Duration.between(base.instant(), at));
    }

    public void reset() {
        offset.set(Duration.ZERO);
    }

    public Duration offset() {
        return offset.get();
    }

    public boolean isSimulated() {
        return !offset.get().isZero();
    }

    public Instant realNow() {
        return base.instant();
    }
}
