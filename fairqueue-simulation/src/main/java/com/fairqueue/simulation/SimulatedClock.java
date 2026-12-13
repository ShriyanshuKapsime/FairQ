package com.fairqueue.simulation;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Objects;

/**
 * Deterministic {@link Clock} implementation for discrete-event simulation and repeatable testing.
 */
public final class SimulatedClock extends Clock {

    private Instant currentInstant;
    private final ZoneId zone;

    public SimulatedClock(Instant initialInstant) {
        this(initialInstant, ZoneOffset.UTC);
    }

    public SimulatedClock(Instant initialInstant, ZoneId zone) {
        this.currentInstant = Objects.requireNonNull(initialInstant, "initialInstant must not be null");
        this.zone = Objects.requireNonNull(zone, "zone must not be null");
    }

    public synchronized void advanceBy(Duration duration) {
        Objects.requireNonNull(duration, "duration must not be null");
        if (duration.isNegative()) {
            throw new IllegalArgumentException("SimulatedClock cannot move backwards: " + duration);
        }
        this.currentInstant = this.currentInstant.plus(duration);
    }

    public synchronized void advanceTo(Instant targetInstant) {
        Objects.requireNonNull(targetInstant, "targetInstant must not be null");
        if (targetInstant.isBefore(this.currentInstant)) {
            throw new IllegalArgumentException(
                    "SimulatedClock cannot move backwards from " + currentInstant + " to " + targetInstant);
        }
        this.currentInstant = targetInstant;
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return new SimulatedClock(instant(), zone);
    }

    @Override
    public synchronized Instant instant() {
        return currentInstant;
    }
}
