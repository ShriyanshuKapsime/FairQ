package com.fairqueue.core;

import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.model.AllocationOutcome;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.ServiceResource;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FcfsBaselineTest {

    @Test
    void selectsStrictlyByArrivalOrderRegardlessOfUrgency() {
        SteppingClock clock = new SteppingClock(Instant.parse("2026-01-01T09:00:00Z"));
        QueueEngine engine = new DefaultQueueEngine(QueueProfile.illustrativeBaseline(), new FcfsPolicy(), clock);

        engine.registerResource(ServiceResource.create("R-1", "Counter 1", Set.of("COMMON")));
        engine.register(QueueRequest.create("REQ-LOW-FIRST", "Routine", Set.of("COMMON"), 0.1));
        clock.advanceSeconds(5);
        engine.register(QueueRequest.create("REQ-HIGH-SECOND", "Urgent", Set.of("COMMON"), 1.0));

        AllocationResult first = engine.allocateNext();
        assertEquals(AllocationOutcome.ALLOCATED, first.getOutcome());
        assertEquals("REQ-LOW-FIRST", first.getDecisionRecord().orElseThrow().getSelectedRequestId());
        assertEquals(1, first.getDecisionRecord().orElseThrow().getBypassedEligibleRequestIds().size());
        assertEquals("REQ-HIGH-SECOND",
                first.getDecisionRecord().orElseThrow().getBypassedEligibleRequestIds().getFirst());
    }

    @Test
    void breaksEqualArrivalTimestampsDeterministicallyByRequestId() {
        Clock fixed = Clock.fixed(Instant.parse("2026-01-01T09:00:00Z"), ZoneOffset.UTC);
        QueueEngine engine = new DefaultQueueEngine(QueueProfile.illustrativeBaseline(), new FcfsPolicy(), fixed);

        engine.registerResource(ServiceResource.create("R-2", "Counter 2", Set.of("COMMON")));
        engine.registerResource(ServiceResource.create("R-1", "Counter 1", Set.of("COMMON")));

        engine.register(QueueRequest.create("REQ-B", "Routine", Set.of("COMMON"), 0.3));
        engine.register(QueueRequest.create("REQ-A", "Routine", Set.of("COMMON"), 0.3));

        AllocationResult first = engine.allocateNext();
        var record1 = first.getDecisionRecord().orElseThrow();
        assertEquals("REQ-A", record1.getSelectedRequestId());
        assertEquals("R-1", record1.getSelectedResourceId());

        AllocationResult second = engine.allocateNext();
        var record2 = second.getDecisionRecord().orElseThrow();
        assertEquals("REQ-B", record2.getSelectedRequestId());
        assertEquals("R-2", record2.getSelectedResourceId());

        AllocationResult third = engine.allocateNext();
        assertEquals(AllocationOutcome.NO_WAITING_REQUESTS, third.getOutcome());
    }

    private static final class SteppingClock extends Clock {
        private final AtomicReference<Instant> current;

        private SteppingClock(Instant initial) {
            this.current = new AtomicReference<>(initial);
        }

        void advanceSeconds(long seconds) {
            current.updateAndGet(t -> t.plusSeconds(seconds));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }
}
