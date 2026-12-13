package com.fairqueue.simulation;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SimulatedClockTest {

    @Test
    void advancesDeterministicallyAndRejectsBackwardTimeTravel() {
        Instant start = Instant.parse("2026-01-01T00:00:00Z");
        SimulatedClock clock = new SimulatedClock(start);

        assertEquals(start, clock.instant());
        clock.advanceBy(Duration.ofSeconds(45));
        assertEquals(start.plusSeconds(45), clock.instant());

        Instant target = start.plusSeconds(120);
        clock.advanceTo(target);
        assertEquals(target, clock.instant());

        assertThrows(IllegalArgumentException.class, () -> clock.advanceBy(Duration.ofSeconds(-1)));
        assertThrows(IllegalArgumentException.class, () -> clock.advanceTo(start));
    }
}
