package com.fairqueue.core;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.algorithm.StaticPriorityPolicy;
import com.fairqueue.core.config.AgingPolicyConfig;
import com.fairqueue.core.config.CapabilitySpecificityFirstPolicy;
import com.fairqueue.core.config.FairnessPolicyConfig;
import com.fairqueue.core.config.LeastUtilizedCompatiblePolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.engine.OperationalMetricsCalculator;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.model.AllocationDecisionRecord;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.CandidateScoreBreakdown;
import com.fairqueue.core.model.QueueEventType;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.QueueTimelineEvent;
import com.fairqueue.core.model.ServiceResource;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OperationalMetricsAndTimelineTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    @Test
    void emptyStateReportsUnavailableDurationsAndUtilization() {
        QueueEngine engine = new DefaultQueueEngine(QueueProfile.illustrativeBaseline(), new FcfsPolicy(),
                Clock.fixed(T0, ZoneOffset.UTC));
        OperationalMetrics metrics = new OperationalMetricsCalculator().calculate(engine.getSnapshot());

        assertEquals(0, metrics.getTotalRequests());
        assertEquals(0, metrics.getTotalResources());
        assertTrue(metrics.getAverageWaitingDuration().isEmpty());
        assertTrue(metrics.getMaxWaitingDuration().isEmpty());
        assertTrue(metrics.getResourceUtilizationRatio().isEmpty());
    }

    @Test
    void preservesDecisionTimeScoresAndRecordsAccurateFairnessTimeline() {
        SteppingClock clock = new SteppingClock(T0);
        QueueProfile profile = QueueProfile.builder("p3-test", "1.0", "Test")
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofSeconds(100), true))
                .fairnessPolicyConfig(new FairnessPolicyConfig(4, 1, true))
                .weightProfile(WeightProfile.of("w", "1.0", "Balanced", 0.5, 0.3, 0.2, T0, true))
                .resourceSelectionPolicy(new CapabilitySpecificityFirstPolicy())
                .build();
        QueueEngine engine = new DefaultQueueEngine(profile, new FairQueuePolicy(), clock);

        engine.registerResource(ServiceResource.create("R-GEN", "General", Set.of("GEN")));
        engine.registerResource(ServiceResource.create("R-MULTI", "Multi", Set.of("GEN", "SPEC")));

        engine.register(QueueRequest.create("REQ-LOW", "Routine", Set.of("GEN"), 0.2));
        clock.advanceSeconds(10);
        engine.register(QueueRequest.create("REQ-HIGH", "Urgent", Set.of("GEN"), 0.9));
        engine.register(QueueRequest.create("REQ-BLOCKED", "Audit", Set.of("AUDIT"), 0.95));

        clock.advanceSeconds(20);
        // Opportunity #1: REQ-HIGH selected; REQ-LOW bypassed (debt 0 -> 1); REQ-BLOCKED ineligible (debt stays 0).
        AllocationResult opp1 = engine.allocateNext();
        AllocationDecisionRecord rec1 = opp1.getDecisionRecord().orElseThrow();
        assertEquals("REQ-HIGH", rec1.getSelectedRequestId());
        assertEquals("R-GEN", rec1.getSelectedResourceId());
        assertEquals(List.of("R-GEN", "R-MULTI"), rec1.getAvailableResourceIds());
        assertEquals(1, rec1.getBypassedDebtUpdates().size());
        assertEquals("REQ-LOW", rec1.getBypassedDebtUpdates().getFirst().getRequestId());
        assertEquals(0, rec1.getBypassedDebtUpdates().getFirst().getDebtBefore());
        assertEquals(1, rec1.getBypassedDebtUpdates().getFirst().getDebtAfter());
        assertTrue(rec1.getIneligibleReasons().containsKey("REQ-BLOCKED"));

        // Capture REQ-LOW's recorded decision-time breakdown from Opp #1 before Opp #2 & startService change state!
        CandidateScoreBreakdown lowAtOpp1 = rec1.getCandidateBreakdowns().stream()
                .filter(b -> b.getRequestId().equals("REQ-LOW"))
                .findFirst()
                .orElseThrow();
        assertEquals(0.5, lowAtOpp1.getUrgencyWeight(), 1e-9);
        assertEquals(0.3, lowAtOpp1.getAgingWeight(), 1e-9);
        assertEquals(0.2, lowAtOpp1.getFairnessWeight(), 1e-9);
        assertEquals(0, lowAtOpp1.getRawDebtAtDecision());
        assertFalse(lowAtOpp1.isSelected());

        // Opportunity #2: REQ-LOW is assigned to R-MULTI with debt=1 preserved until startService.
        AllocationResult opp2 = engine.allocateNext();
        assertEquals("REQ-LOW", opp2.getDecisionRecord().orElseThrow().getSelectedRequestId());

        engine.startService("REQ-LOW");
        clock.advanceSeconds(30);
        engine.complete("REQ-LOW");

        // Verify Opp #1 historical snapshot was NOT mutated after REQ-LOW progressed and cleared debt.
        QueueSnapshot finalSnapshot = engine.getSnapshot();
        AllocationDecisionRecord archivedOpp1 = finalSnapshot.getDecisionHistory().getFirst();
        CandidateScoreBreakdown archivedLow = archivedOpp1.getCandidateBreakdowns().stream()
                .filter(b -> b.getRequestId().equals("REQ-LOW"))
                .findFirst()
                .orElseThrow();
        assertEquals(lowAtOpp1.getFinalScore(), archivedLow.getFinalScore(), 1e-9);
        assertEquals(0, archivedLow.getRawDebtAtDecision());

        // Verify REQ-LOW's timeline event sequence in exact chronological/sequence order.
        List<QueueTimelineEvent> lowEvents = finalSnapshot.getTimelineEventsForRequest("REQ-LOW");
        List<QueueEventType> types = lowEvents.stream().map(QueueTimelineEvent::getEventType).toList();
        assertEquals(List.of(
                QueueEventType.REQUEST_REGISTERED,
                QueueEventType.ELIGIBLE_AT_OPPORTUNITY,
                QueueEventType.REQUEST_BYPASSED_DEBT_UPDATED,
                QueueEventType.ELIGIBLE_AT_OPPORTUNITY,
                QueueEventType.REQUEST_ASSIGNED,
                QueueEventType.SERVICE_STARTED,
                QueueEventType.SERVICE_COMPLETED
        ), types);

        // Verify SERVICE_STARTED recorded debt clearing 1 -> 0.
        QueueTimelineEvent startEvent = lowEvents.stream()
                .filter(e -> e.getEventType() == QueueEventType.SERVICE_STARTED)
                .findFirst()
                .orElseThrow();
        assertEquals(1, startEvent.getDebtBefore().orElseThrow());
        assertEquals(0, startEvent.getDebtAfter().orElseThrow());

        // Verify OperationalMetrics reports real timing data (60s total elapsed, 30s busy on 1 of 2 resources = 0.25).
        OperationalMetrics metrics = new OperationalMetricsCalculator().calculate(finalSnapshot);
        assertEquals(3, metrics.getTotalRequests());
        assertEquals(1, metrics.getCompletedRequests());
        assertTrue(metrics.getAverageWaitingDuration().isPresent());
        assertTrue(metrics.getMaxWaitingDuration().isPresent());
        assertEquals(0.25, metrics.getResourceUtilizationRatio().orElseThrow(), 1e-6);
    }

    @Test
    void runtimePolicySwitchingAndResetNotifyListenersAndAffectNextAllocation() {
        SteppingClock clock = new SteppingClock(T0);
        QueueEngine engine = new DefaultQueueEngine(QueueProfile.illustrativeBaseline(), new FcfsPolicy(), clock);
        AtomicInteger notifications = new AtomicInteger();
        engine.addListener(snap -> notifications.incrementAndGet());

        engine.registerResource(ServiceResource.create("R-1", "Desk 1", Set.of("GEN")));
        engine.register(QueueRequest.create("REQ-EARLY-LOW", "Routine", Set.of("GEN"), 0.1));
        clock.advanceSeconds(5);
        engine.register(QueueRequest.create("REQ-LATE-HIGH", "Urgent", Set.of("GEN"), 0.95));

        // Switch from FCFS to StaticPriority at runtime before allocating.
        engine.setSchedulingPolicy(new StaticPriorityPolicy());
        engine.setResourceSelectionPolicy(new LeastUtilizedCompatiblePolicy());
        AllocationResult res = engine.allocateNext();
        assertEquals("REQ-LATE-HIGH", res.getDecisionRecord().orElseThrow().getSelectedRequestId());
        assertEquals("Least Utilized Compatible",
                res.getDecisionRecord().orElseThrow().getResourceSelectionPolicyName());
        assertTrue(notifications.get() >= 5);

        engine.reset();
        QueueSnapshot afterReset = engine.getSnapshot();
        assertEquals(0, afterReset.getTotalRequestCount());
        assertEquals(0, afterReset.getTotalResourceCount());
        assertEquals(0, afterReset.getDecisionHistory().size());
        assertEquals(0, afterReset.getTimelineEvents().size());
    }

    @Test
    void returnsZeroUtilizationForIdleValidWindowAndSeparatesOfflineCapacity() {
        SteppingClock clock = new SteppingClock(T0);
        QueueEngine engine = new DefaultQueueEngine(QueueProfile.illustrativeBaseline(), new FcfsPolicy(), clock);
        engine.registerResource(ServiceResource.create("R-1", "Desk 1", Set.of("GEN")));
        engine.registerResource(ServiceResource.create("R-OFF", "Desk 2", Set.of("GEN")));
        engine.setResourceStatus("R-OFF", com.fairqueue.core.model.ResourceStatus.OFFLINE);

        // Advance clock 60s with zero work performed -> must return 0.0 (NOT empty).
        clock.advanceSeconds(60);
        OperationalMetrics idleMetrics = new OperationalMetricsCalculator().calculate(engine.getSnapshot());
        assertEquals(0.0, idleMetrics.getResourceUtilizationRatio().orElseThrow(), 1e-9);
        assertEquals(0.0, idleMetrics.getAvailableCapacityUtilizationRatio().orElseThrow(), 1e-9);

        // Execute 30s service on R-1 while R-OFF stays offline over a 60s elapsed window ->
        // Total-fleet util = 30 / (60 * 2) = 0.25; Available-capacity util = 30 / (60 * 1) = 0.50.
        engine.reset();
        SteppingClock clock2 = new SteppingClock(T0);
        QueueEngine engine2 = new DefaultQueueEngine(QueueProfile.illustrativeBaseline(), new FcfsPolicy(), clock2);
        engine2.registerResource(ServiceResource.create("R-1", "Desk 1", Set.of("GEN")));
        engine2.registerResource(ServiceResource.create("R-OFF", "Desk 2", Set.of("GEN")));
        engine2.setResourceStatus("R-OFF", com.fairqueue.core.model.ResourceStatus.OFFLINE);

        engine2.register(QueueRequest.create("REQ-1", "Work", Set.of("GEN"), 0.5));
        engine2.allocateNext();
        engine2.startService("REQ-1");
        clock2.advanceSeconds(60); // 60s busy over 60s window => wait, test 30s busy over 60s:
        engine2.complete("REQ-1");
        clock2.advanceSeconds(60); // total span = 120s, busy = 60s -> Fleet=60/(120*2)=0.25, Avail=60/(120*1)=0.50
        OperationalMetrics mixedMetrics = new OperationalMetricsCalculator().calculate(engine2.getSnapshot());
        assertEquals(0.25, mixedMetrics.getResourceUtilizationRatio().orElseThrow(), 1e-6);
        assertEquals(0.50, mixedMetrics.getAvailableCapacityUtilizationRatio().orElseThrow(), 1e-6);

        // Taking all remaining resources OFFLINE leaves available-capacity utilization undefined (empty).
        engine2.setResourceStatus("R-1", com.fairqueue.core.model.ResourceStatus.OFFLINE);
        OperationalMetrics allOfflineMetrics = new OperationalMetricsCalculator().calculate(engine2.getSnapshot());
        assertTrue(allOfflineMetrics.getAvailableCapacityUtilizationRatio().isEmpty());
        assertTrue(allOfflineMetrics.getResourceUtilizationRatio().isPresent());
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
