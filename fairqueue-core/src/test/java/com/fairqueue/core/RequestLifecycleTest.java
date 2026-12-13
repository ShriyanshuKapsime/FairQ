package com.fairqueue.core;

import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.exception.InvalidRequestException;
import com.fairqueue.core.exception.InvalidStateTransitionException;
import com.fairqueue.core.model.AllocationOutcome;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.RequestStatus;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.core.model.ServiceResource;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestLifecycleTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    @Test
    void enforcesExplicitWaitingAssignedServingCompletedTransitions() {
        MutableTestClock clock = new MutableTestClock(T0);
        QueueEngine engine = new DefaultQueueEngine(QueueProfile.illustrativeBaseline(), new FcfsPolicy(), clock);

        engine.registerResource(ServiceResource.create("R-1", "Desk 1", Set.of("GENERAL")));
        QueueRequest registered = engine.register(
                QueueRequest.create("REQ-1", "General", Set.of("GENERAL"), 0.4));
        assertEquals(RequestStatus.WAITING, registered.getStatus());

        // Cannot complete or start service before allocation.
        assertThrows(InvalidStateTransitionException.class, () -> engine.startService("REQ-1"));
        assertThrows(InvalidStateTransitionException.class, () -> engine.complete("REQ-1"));

        clock.advanceSeconds(10);
        AllocationResult allocation = engine.allocateNext();
        assertEquals(AllocationOutcome.ALLOCATED, allocation.getOutcome());

        QueueRequest assigned = findRequest(allocation.getSnapshot(), "REQ-1");
        assertEquals(RequestStatus.ASSIGNED, assigned.getStatus());
        assertEquals("R-1", assigned.getAssignedResourceId().orElseThrow());

        // Must NOT auto-transition to SERVING; complete() must fail until startService() is called.
        assertThrows(InvalidStateTransitionException.class, () -> engine.complete("REQ-1"));

        clock.advanceSeconds(5);
        QueueRequest serving = engine.startService("REQ-1");
        assertEquals(RequestStatus.SERVING, serving.getStatus());
        assertTrue(serving.getServiceStartTimestamp().isPresent());

        clock.advanceSeconds(30);
        QueueRequest completed = engine.complete("REQ-1");
        assertEquals(RequestStatus.COMPLETED, completed.getStatus());
        assertTrue(completed.getTerminalTimestamp().isPresent());

        QueueSnapshot snapshot = engine.getSnapshot();
        ServiceResource resource = snapshot.getResources().getFirst();
        assertEquals(ResourceStatus.AVAILABLE, resource.getStatus());
        assertEquals(1L, resource.getCompletedCount());
        assertEquals(30_000L, resource.getTotalBusyMillis());

        // Terminal states reject further transitions.
        assertThrows(InvalidStateTransitionException.class, () -> engine.cancel("REQ-1"));
        assertThrows(InvalidStateTransitionException.class, () -> engine.startService("REQ-1"));
    }

    @Test
    void cancellingAssignedOrServingRequestReleasesResourceWithoutCountingCompletion() {
        MutableTestClock clock = new MutableTestClock(T0);
        QueueEngine engine = new DefaultQueueEngine(QueueProfile.illustrativeBaseline(), new FcfsPolicy(), clock);

        engine.registerResource(ServiceResource.create("R-1", "Desk 1", Set.of("GENERAL")));
        engine.register(QueueRequest.create("REQ-1", "General", Set.of("GENERAL"), 0.2));
        engine.register(QueueRequest.create("REQ-2", "General", Set.of("GENERAL"), 0.2));

        engine.allocateNext(); // REQ-1 -> ASSIGNED on R-1
        QueueRequest cancelledAssigned = engine.cancel("REQ-1");
        assertEquals(RequestStatus.CANCELLED, cancelledAssigned.getStatus());

        ServiceResource released = engine.getSnapshot().getResources().getFirst();
        assertEquals(ResourceStatus.AVAILABLE, released.getStatus());
        assertEquals(0L, released.getCompletedCount());

        // Now REQ-2 can be allocated and started, then cancelled mid-service.
        engine.allocateNext();
        engine.startService("REQ-2");
        clock.advanceSeconds(12);
        QueueRequest cancelledServing = engine.cancel("REQ-2");
        assertEquals(RequestStatus.CANCELLED, cancelledServing.getStatus());

        ServiceResource afterSecondCancel = engine.getSnapshot().getResources().getFirst();
        assertEquals(ResourceStatus.AVAILABLE, afterSecondCancel.getStatus());
        assertEquals(0L, afterSecondCancel.getCompletedCount());
        assertEquals(12_000L, afterSecondCancel.getTotalBusyMillis());
    }

    @Test
    void rejectsInvalidSubmissionsAndDuplicateIds() {
        QueueEngine engine = new DefaultQueueEngine();
        assertThrows(InvalidRequestException.class, () -> engine.register(null));
        assertThrows(InvalidRequestException.class,
                () -> QueueRequest.create(" ", "General", Set.of("GENERAL"), 0.5));
        assertThrows(InvalidRequestException.class,
                () -> QueueRequest.create("REQ-BAD", "General", Set.of("GENERAL"), 1.2));
        assertThrows(InvalidRequestException.class,
                () -> QueueRequest.create("REQ-BAD", "General", Set.of("GENERAL"), -0.1));

        engine.register(QueueRequest.create("REQ-1", "General", Set.of("GENERAL"), 0.5));
        assertThrows(InvalidRequestException.class,
                () -> engine.register(QueueRequest.create("REQ-1", "General", Set.of("GENERAL"), 0.5)));
    }

    @Test
    void snapshotAndModelCollectionsAreImmutable() {
        QueueEngine engine = new DefaultQueueEngine();
        engine.registerResource(ServiceResource.create("R-1", "Desk 1", Set.of("GENERAL")));
        engine.register(QueueRequest.create("REQ-1", "General", Set.of("GENERAL"), 0.5));

        QueueSnapshot snapshot = engine.getSnapshot();
        assertThrows(UnsupportedOperationException.class, () -> snapshot.getRequests().clear());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.getResources().clear());
        assertThrows(UnsupportedOperationException.class,
                () -> snapshot.getRequests().getFirst().getRequiredCapabilities().add("HACK"));
        assertThrows(UnsupportedOperationException.class,
                () -> snapshot.getResources().getFirst().getCapabilities().add("HACK"));
    }

    private static QueueRequest findRequest(QueueSnapshot snapshot, String id) {
        return snapshot.getRequests().stream()
                .filter(r -> r.getRequestId().equals(id))
                .findFirst()
                .orElseThrow();
    }

    private static final class MutableTestClock extends Clock {
        private final AtomicReference<Instant> current;

        private MutableTestClock(Instant initial) {
            this.current = new AtomicReference<>(initial);
        }

        void advanceSeconds(long seconds) {
            current.updateAndGet(t -> t.plusSeconds(seconds));
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }
}
