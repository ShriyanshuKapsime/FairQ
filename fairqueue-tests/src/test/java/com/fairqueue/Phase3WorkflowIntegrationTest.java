package com.fairqueue;

import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.config.CapabilitySpecificityFirstPolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.demo.state.PolicyCatalog;
import com.fairqueue.simulation.SimulatedClock;
import javafx.application.Platform;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end Phase 3 session integration test verifying runtime policy switching,
 * illustrative sample loading, reset, decision explorer records, and timeline updates.
 */
class Phase3WorkflowIntegrationTest {

    @Test
    void policySwitchingAndSampleWorkflowProduceRealEngineDecisionsAndTimelines() throws Exception {
        SimulatedClock clock = new SimulatedClock(Instant.parse("2026-01-01T09:00:00Z"));
        QueueProfile profile = QueueProfile.builder("p3-int", "1.0", "Generic Integration")
                .resourceSelectionPolicy(new CapabilitySpecificityFirstPolicy())
                .build();
        QueueEngine engine = new DefaultQueueEngine(profile, new FairQueuePolicy(), clock);
        ApplicationSession session = new ApplicationSession(engine);

        AtomicInteger observerCalls = new AtomicInteger();
        session.addObserver((snap, metrics) -> observerCalls.incrementAndGet());

        session.loadIllustrativeSample();
        flushFxQueueIfRunning();

        QueueSnapshot afterSample = session.getSnapshot();
        assertEquals(3, afterSample.getTotalResourceCount());
        assertEquals(6, afterSample.getTotalRequestCount());
        assertTrue(observerCalls.get() >= 9);

        // With FairQueue AFAS and Specificity-First, first allocation selects REQ-002 (Urgent 0.90, GENERAL)
        // on RES-01 (GENERAL only, leaving multi-skill RES-02 & RES-03 free!).
        AllocationResult afasFirst = session.allocateNext();
        assertTrue(afasFirst.isAllocated());
        assertEquals("REQ-002", afasFirst.getDecisionRecord().orElseThrow().getSelectedRequestId());
        assertEquals("RES-01", afasFirst.getDecisionRecord().orElseThrow().getSelectedResourceId());
        assertTrue(afasFirst.getDecisionRecord().orElseThrow().getIneligibleRequestIds().contains("REQ-006"));
        assertEquals(0, afasFirst.getSnapshot().getRequests().stream()
                .filter(r -> r.getRequestId().equals("REQ-006"))
                .findFirst().orElseThrow().getFairnessDebt());

        // Reset, switch to FCFS, reload sample, and confirm earliest arrival REQ-001 wins instead of REQ-002.
        session.resetSession();
        assertEquals(0, session.getSnapshot().getTotalRequestCount());
        assertEquals(0, session.getSnapshot().getTotalResourceCount());

        session.setSchedulingPolicy(PolicyCatalog.SchedulingPolicyOption.FCFS);
        assertEquals("FCFS (First Come First Served)", session.getActivePolicyName());
        clock.advanceBy(Duration.ofSeconds(5));
        session.loadIllustrativeSample();

        AllocationResult fcfsFirst = session.allocateNext();
        assertEquals("REQ-001", fcfsFirst.getDecisionRecord().orElseThrow().getSelectedRequestId());
        assertFalse(fcfsFirst.getSnapshot().getTimelineEventsForRequest("REQ-001").isEmpty());

        var metrics = session.getMetrics();
        assertEquals(1, metrics.getAssignedRequests());
        assertEquals(5, metrics.getWaitingRequests());

        session.shutdown();
    }

    private static void flushFxQueueIfRunning() throws InterruptedException {
        try {
            CountDownLatch latch = new CountDownLatch(1);
            Platform.runLater(latch::countDown);
            assertTrue(latch.await(5, TimeUnit.SECONDS));
        } catch (IllegalStateException fxNotStarted) {
            // Toolkit not initialized in this JVM; callbacks ran synchronously.
        }
    }
}
