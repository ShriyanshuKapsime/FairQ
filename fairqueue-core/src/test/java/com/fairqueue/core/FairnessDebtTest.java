package com.fairqueue.core;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.algorithm.FairnessDebtManager;
import com.fairqueue.core.algorithm.StaticPriorityPolicy;
import com.fairqueue.core.config.AgingPolicyConfig;
import com.fairqueue.core.config.FairnessPolicyConfig;
import com.fairqueue.core.config.FirstAvailableResourcePolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.config.TieBreakingPolicy;
import com.fairqueue.core.config.UrgencyPolicy;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.engine.SchedulingContext;
import com.fairqueue.core.model.AllocationOutcome;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.RequestStatus;
import com.fairqueue.core.model.ServiceResource;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FairnessDebtTest {

    @Test
    void incrementsOnlyBypassedEligibleRequestsAndNeverIneligibleRequests() {
        SteppingClock clock = new SteppingClock(Instant.parse("2026-01-01T10:00:00Z"));
        QueueProfile profile = QueueProfile.builder("debt-test", "1.0", "Test")
                .fairnessPolicyConfig(new FairnessPolicyConfig(3, 1, true))
                .build();
        QueueEngine engine = new DefaultQueueEngine(profile, new StaticPriorityPolicy(), clock);

        engine.registerResource(ServiceResource.create("R-GEN", "General Desk", Set.of("GEN")));

        engine.register(QueueRequest.create("REQ-HIGH", "Urgent", Set.of("GEN"), 0.9));
        engine.register(QueueRequest.create("REQ-LOW", "Routine", Set.of("GEN"), 0.2));
        engine.register(QueueRequest.create("REQ-INELIGIBLE", "Lab Only", Set.of("LAB"), 0.5));

        // Opportunity 1: REQ-HIGH selected; REQ-LOW eligible & bypassed (+1 debt); REQ-INELIGIBLE receives 0.
        AllocationResult opp1 = engine.allocateNext();
        assertEquals(AllocationOutcome.ALLOCATED, opp1.getOutcome());
        assertEquals("REQ-HIGH", opp1.getDecisionRecord().orElseThrow().getSelectedRequestId());
        assertEquals(1, findRequest(opp1.getSnapshot(), "REQ-LOW").getFairnessDebt());
        assertEquals(0, findRequest(opp1.getSnapshot(), "REQ-INELIGIBLE").getFairnessDebt());

        // Failed allocateNext() (no compatible free resource) must NOT increment debt.
        AllocationResult blocked = engine.allocateNext();
        assertEquals(AllocationOutcome.NO_COMPATIBLE_RESOURCE, blocked.getOutcome());
        assertEquals(1, findRequest(blocked.getSnapshot(), "REQ-LOW").getFairnessDebt());
        assertEquals(0, findRequest(blocked.getSnapshot(), "REQ-INELIGIBLE").getFairnessDebt());

        // Complete REQ-HIGH to free R-GEN, submit another urgent request, and verify debt caps at Dmax=3.
        engine.startService("REQ-HIGH");
        engine.complete("REQ-HIGH");

        for (int i = 2; i <= 5; i++) {
            String nextHighId = "REQ-HIGH-" + i;
            engine.register(QueueRequest.create(nextHighId, "Urgent", Set.of("GEN"), 0.9));
            AllocationResult opp = engine.allocateNext();
            assertEquals(nextHighId, opp.getDecisionRecord().orElseThrow().getSelectedRequestId());
            engine.startService(nextHighId);
            engine.complete(nextHighId);
        }

        QueueSnapshot snapshot = engine.getSnapshot();
        QueueRequest cappedLow = findRequest(snapshot, "REQ-LOW");
        assertEquals(3, cappedLow.getFairnessDebt());
        assertEquals(0, findRequest(snapshot, "REQ-INELIGIBLE").getFairnessDebt());

        FairnessDebtManager debtManager = new FairnessDebtManager();
        assertEquals(1.0, debtManager.normalizeDebt(cappedLow.getFairnessDebt(), profile.getFairnessPolicyConfig()), 1e-9);
    }

    @Test
    void preservesDebtWhileAssignedAndClearsDebtOnlyWhenServiceStarts() {
        SteppingClock clock = new SteppingClock(Instant.parse("2026-01-01T10:00:00Z"));
        QueueProfile profile = QueueProfile.builder("clear-test", "1.0", "Test")
                .fairnessPolicyConfig(new FairnessPolicyConfig(5, 1, true))
                .build();
        QueueEngine engine = new DefaultQueueEngine(profile, new StaticPriorityPolicy(), clock);

        engine.registerResource(ServiceResource.create("R-1", "Desk 1", Set.of("GEN")));
        engine.register(QueueRequest.create("REQ-HIGH", "Urgent", Set.of("GEN"), 0.9));
        engine.register(QueueRequest.create("REQ-WAIT", "Normal", Set.of("GEN"), 0.3));

        // REQ-WAIT bypassed once -> debt = 1
        engine.allocateNext();
        assertEquals(1, findRequest(engine.getSnapshot(), "REQ-WAIT").getFairnessDebt());

        engine.startService("REQ-HIGH");
        engine.complete("REQ-HIGH");

        // Now REQ-WAIT is allocated (WAITING -> ASSIGNED): debt MUST remain 1 until startService().
        AllocationResult assignedResult = engine.allocateNext();
        assertEquals("REQ-WAIT", assignedResult.getDecisionRecord().orElseThrow().getSelectedRequestId());
        QueueRequest assigned = findRequest(assignedResult.getSnapshot(), "REQ-WAIT");
        assertEquals(RequestStatus.ASSIGNED, assigned.getStatus());
        assertEquals(1, assigned.getFairnessDebt());

        // Explicit startService() transitions ASSIGNED -> SERVING and clears fairness debt to 0.
        QueueRequest serving = engine.startService("REQ-WAIT");
        assertEquals(RequestStatus.SERVING, serving.getStatus());
        assertEquals(0, serving.getFairnessDebt());
    }

    @Test
    void purePolicyInvocationNeverMutatesRequestDebt() {
        Instant now = Instant.parse("2026-01-01T10:05:00Z");
        QueueProfile profile = QueueProfile.builder("pure-test", "1.0", "Test")
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofMinutes(10), true))
                .fairnessPolicyConfig(new FairnessPolicyConfig(4, 1, true))
                .weightProfile(WeightProfile.of("w", "1.0", "Test", 0.5, 0.3, 0.2, now, true))
                .resourceSelectionPolicy(new FirstAvailableResourcePolicy())
                .tieBreakingPolicy(TieBreakingPolicy.ARRIVAL_THEN_ID)
                .build();

        QueueRequest r1 = QueueRequest.snapshot(
                "REQ-1", "General", "General", Set.of("GEN"), 0.8,
                RequestStatus.WAITING, now.minusSeconds(60), null, null, null, null, 0);
        QueueRequest r2 = QueueRequest.snapshot(
                "REQ-2", "General", "General", Set.of("GEN"), 0.2,
                RequestStatus.WAITING, now.minusSeconds(120), null, null, null, null, 2);
        ServiceResource res = ServiceResource.create("R-1", "Desk 1", Set.of("GEN"));

        SchedulingContext context = new SchedulingContext(
                now,
                profile,
                List.of(r1, r2),
                Map.of("REQ-1", List.of(res), "REQ-2", List.of(res)));

        FairQueuePolicy policy = new FairQueuePolicy();
        policy.selectCandidate(context);

        assertEquals(0, r1.getFairnessDebt());
        assertEquals(2, r2.getFairnessDebt());
    }

    private static QueueRequest findRequest(QueueSnapshot snapshot, String id) {
        return snapshot.getRequests().stream()
                .filter(r -> r.getRequestId().equals(id))
                .findFirst()
                .orElseThrow();
    }

    private static final class SteppingClock extends Clock {
        private final AtomicReference<Instant> current;

        private SteppingClock(Instant initial) {
            this.current = new AtomicReference<>(initial);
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
