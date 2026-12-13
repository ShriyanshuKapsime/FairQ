package com.fairqueue;

import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.model.AllocationOutcome;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.RequestStatus;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.simulation.SimulatedClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Cross-module integration test verifying {@code ApplicationSession} (fairqueue-demo)
 * wired to {@code DefaultQueueEngine} (fairqueue-core) and {@code SimulatedClock} (fairqueue-simulation).
 */
class CoreDemoSimulationIntegrationTest {

    @Test
    void applicationSessionDrivesRealEngineWorkflowDeterministically() {
        SimulatedClock clock = new SimulatedClock(Instant.parse("2026-01-01T10:00:00Z"));
        QueueEngine engine = new DefaultQueueEngine(QueueProfile.illustrativeBaseline(), new FcfsPolicy(), clock);
        ApplicationSession session = new ApplicationSession(engine);

        session.registerResource("RES-01", "General Counter", "GENERAL");
        session.registerResource("RES-02", "Specialist Desk", "GENERAL, SPECIALIST");

        session.registerRequest("REQ-001", "Routine", "GENERAL", 0.2);
        clock.advanceBy(Duration.ofSeconds(10));
        session.registerRequest("REQ-002", "Specialist", "SPECIALIST", 0.9);

        // First allocation picks REQ-001 (FCFS) on RES-01 (deterministic ID).
        AllocationResult r1 = session.allocateNext();
        assertEquals(AllocationOutcome.ALLOCATED, r1.getOutcome());
        assertEquals("REQ-001", r1.getDecisionRecord().orElseThrow().getSelectedRequestId());
        assertEquals("RES-01", r1.getDecisionRecord().orElseThrow().getSelectedResourceId());

        // Second allocation picks REQ-002 on RES-02 (only compatible available resource).
        AllocationResult r2 = session.allocateNext();
        assertEquals(AllocationOutcome.ALLOCATED, r2.getOutcome());
        assertEquals("REQ-002", r2.getDecisionRecord().orElseThrow().getSelectedRequestId());
        assertEquals("RES-02", r2.getDecisionRecord().orElseThrow().getSelectedResourceId());

        // Explicit startService -> complete flow.
        session.startService("REQ-001");
        clock.advanceBy(Duration.ofSeconds(25));
        session.completeRequest("REQ-001");

        QueueSnapshot snapshot = session.getSnapshot();
        assertEquals(1, snapshot.getCompletedCount());
        assertEquals(1, snapshot.getAssignedCount());
        assertEquals(1, snapshot.getAvailableResourceCount());
        assertEquals(1, snapshot.getBusyResourceCount());
        assertTrue(snapshot.getRequests().stream()
                .anyMatch(r -> r.getRequestId().equals("REQ-001") && r.getStatus() == RequestStatus.COMPLETED));
        assertTrue(snapshot.getResources().stream()
                .anyMatch(res -> res.getResourceId().equals("RES-01") && res.getStatus() == ResourceStatus.AVAILABLE));
    }
}
