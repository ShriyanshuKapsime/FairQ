package com.fairqueue.core;

import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.exception.ResourceUnavailableException;
import com.fairqueue.core.model.AllocationOutcome;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.RequestStatus;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.core.model.ServiceResource;
import com.fairqueue.core.model.QueueRequest;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResourceCompatibilityTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC);

    @Test
    void distinguishesNoWaitingRequestsAndNoCompatibleResourceOutcomes() {
        QueueEngine engine = new DefaultQueueEngine(QueueProfile.illustrativeBaseline(), new FcfsPolicy(), FIXED_CLOCK);
        engine.registerResource(ServiceResource.create("R-GEN", "General Desk", Set.of("GENERAL")));

        AllocationResult emptyResult = engine.allocateNext();
        assertEquals(AllocationOutcome.NO_WAITING_REQUESTS, emptyResult.getOutcome());
        assertTrue(emptyResult.getDecisionRecord().isEmpty());

        engine.register(QueueRequest.create("REQ-SPEC", "Specialist", Set.of("SPECIALIST", "LAB"), 0.9));
        AllocationResult incompatibleResult = engine.allocateNext();
        assertEquals(AllocationOutcome.NO_COMPATIBLE_RESOURCE, incompatibleResult.getOutcome());
        assertEquals(1, incompatibleResult.getWaitingRequestCount());
        assertEquals(1, incompatibleResult.getAvailableResourceCount());
        assertTrue(incompatibleResult.getIneligibleWaitingRequestIds().contains("REQ-SPEC"));
        assertTrue(incompatibleResult.getDecisionRecord().isEmpty());
    }

    @Test
    void enforcesHardCapabilityMatchEvenWhenOtherRequestsArrivedEarlier() {
        QueueEngine engine = new DefaultQueueEngine(QueueProfile.illustrativeBaseline(), new FcfsPolicy(), FIXED_CLOCK);
        engine.registerResource(ServiceResource.create("R-A", "Resource A", Set.of("TYPE_A")));

        // REQ-1 arrives first but needs TYPE_B; REQ-2 arrives second and needs TYPE_A.
        engine.register(QueueRequest.create("REQ-1", "Cat B", Set.of("TYPE_B"), 1.0));
        engine.register(QueueRequest.create("REQ-2", "Cat A", Set.of("TYPE_A"), 0.1));

        AllocationResult result = engine.allocateNext();
        assertEquals(AllocationOutcome.ALLOCATED, result.getOutcome());
        var record = result.getDecisionRecord().orElseThrow();
        assertEquals("REQ-2", record.getSelectedRequestId());
        assertEquals("R-A", record.getSelectedResourceId());
        assertEquals(1, record.getIneligibleRequestIds().size());
        assertTrue(record.getIneligibleRequestIds().contains("REQ-1"));
    }

    @Test
    void offlineResourceIsExcludedUntilBroughtBackAvailable() {
        QueueEngine engine = new DefaultQueueEngine(QueueProfile.illustrativeBaseline(), new FcfsPolicy(), FIXED_CLOCK);
        engine.registerResource(ServiceResource.create("R-1", "Desk 1", Set.of("CAP_X")));
        engine.setResourceStatus("R-1", ResourceStatus.OFFLINE);
        engine.register(QueueRequest.create("REQ-1", "Work", Set.of("CAP_X"), 0.5));

        AllocationResult offlineResult = engine.allocateNext();
        assertEquals(AllocationOutcome.NO_COMPATIBLE_RESOURCE, offlineResult.getOutcome());
        assertEquals(1, offlineResult.getOfflineResourceCount());

        engine.setResourceStatus("R-1", ResourceStatus.AVAILABLE);
        AllocationResult onlineResult = engine.allocateNext();
        assertEquals(AllocationOutcome.ALLOCATED, onlineResult.getOutcome());
        assertEquals("REQ-1", onlineResult.getDecisionRecord().orElseThrow().getSelectedRequestId());

        // Cannot take a BUSY resource offline directly.
        assertThrows(ResourceUnavailableException.class,
                () -> engine.setResourceStatus("R-1", ResourceStatus.OFFLINE));
        // Completing frees the resource.
        engine.startService("REQ-1");
        engine.complete("REQ-1");
        assertEquals(RequestStatus.COMPLETED, engine.getSnapshot().getRequests().getFirst().getStatus());
    }
}
