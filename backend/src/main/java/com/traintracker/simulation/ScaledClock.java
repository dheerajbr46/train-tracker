package com.traintracker.simulation;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

/** A clock that starts at the current time and then runs faster (or slower) than real time. */
final class ScaledClock extends Clock {

    private final Clock base;
    private final double rate;
    private final Instant start;

    ScaledClock(Clock base, double rate) {
        this(base, rate, base.instant());
    }

    private ScaledClock(Clock base, double rate, Instant start) {
        this.base = base;
        this.rate = rate;
        this.start = start;
    }

    @Override
    public Instant instant() {
        long realMillis = base.instant().toEpochMilli() - start.toEpochMilli();
        return start.plusMillis(Math.round(realMillis * rate));
    }

    @Override
    public ZoneId getZone() {
        return base.getZone();
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return new ScaledClock(base.withZone(zone), rate, start);
    }
}
