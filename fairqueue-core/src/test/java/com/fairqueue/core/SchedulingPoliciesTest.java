package com.fairqueue.core;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.AgingDebtPolicy;
import com.fairqueue.core.algorithm.AgingOnlyPolicy;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.algorithm.PolicySelection;
import com.fairqueue.core.algorithm.SchedulingPolicy;
import com.fairqueue.core.algorithm.StaticPriorityPolicy;
import com.fairqueue.core.config.AgingPolicyConfig;
import com.fairqueue.core.config.CapabilitySpecificityFirstPolicy;
import com.fairqueue.core.config.FairnessPolicyConfig;
import com.fairqueue.core.config.FirstAvailableResourcePolicy;
import com.fairqueue.core.config.LeastUtilizedCompatiblePolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.config.TieBreakingPolicy;
import com.fairqueue.core.config.UrgencyPolicy;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.engine.SchedulingContext;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.CandidateScoreBreakdown;
import com.fairqueue.core.model.QueueRequest;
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

class SchedulingPoliciesTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    @Test
    void staticPrioritySelectsHighestUrgencyRegardlessOfAgingOrDebt() {
        QueueProfile profile = buildProfile(0.5, 0.3, 0.2, TieBreakingPolicy.ARRIVAL_THEN_ID);
        QueueRequest oldWithDebt = waitingRequest("REQ-OLD", 0.4, T0, 5);
        QueueRequest freshUrgent = waitingRequest("REQ-URGENT", 0.9, T0.plusSeconds(500), 0);

        PolicySelection selection = evaluate(new StaticPriorityPolicy(), profile, T0.plusSeconds(600),
                List.of(oldWithDebt, freshUrgent));

        assertEquals("REQ-URGENT", selection.getSelectedRequest().getRequestId());
        assertEquals(2, selection.getCandidateBreakdowns().size());
        CandidateScoreBreakdown winner = selection.getCandidateBreakdowns().getFirst();
        assertEquals(0.9, winner.getUrgencyValue(), 1e-9);
        assertEquals(0.0, winner.getAgingValue(), 1e-9);
        assertEquals(0.0, winner.getFairnessDebtValue(), 1e-9);
        assertEquals(0.9, winner.getFinalScore(), 1e-9);
    }

    @Test
    void agingOnlyExcludesFairnessDebtAndCombinesUrgencyWithAging() {
        // wU = 0.5, wA = 0.5
        QueueProfile profile = buildProfile(0.4, 0.4, 0.2, TieBreakingPolicy.ARRIVAL_THEN_ID);
        // REQ-A: U=0.4, A=1.0 (waited 600s / 600s), debt=0 -> S = 0.5*0.4 + 0.5*1.0 = 0.70
        // REQ-B: U=0.6, A=0.0 (just arrived), high debt=5 -> S = 0.5*0.6 + 0.5*0.0 = 0.30 (debt ignored)
        QueueRequest older = waitingRequest("REQ-A", 0.4, T0, 0);
        QueueRequest highDebtNew = waitingRequest("REQ-B", 0.6, T0.plusSeconds(600), 5);

        PolicySelection selection = evaluate(new AgingOnlyPolicy(), profile, T0.plusSeconds(600),
                List.of(older, highDebtNew));

        assertEquals("REQ-A", selection.getSelectedRequest().getRequestId());
        for (CandidateScoreBreakdown b : selection.getCandidateBreakdowns()) {
            assertEquals(0.0, b.getFairnessDebtValue(), 1e-9);
        }
        assertEquals(0.70, selection.getCandidateBreakdowns().getFirst().getFinalScore(), 1e-9);
    }

    @Test
    void agingDebtExcludesUrgencyAndUsesAgingPlusFairnessDebt() {
        QueueProfile profile = buildProfile(0.5, 0.25, 0.25, TieBreakingPolicy.ARRIVAL_THEN_ID);
        // REQ-URGENT: U=1.0 (ignored), A=0.5 (300s/600s), F=0.0 -> S = 0.5*0.5 + 0.5*0.0 = 0.25
        // REQ-BYPASSED: U=0.1 (ignored), A=0.5 (300s/600s), F=0.8 (4/5) -> S = 0.5*0.5 + 0.5*0.8 = 0.65
        QueueRequest urgentNoDebt = waitingRequest("REQ-URGENT", 1.0, T0.plusSeconds(300), 0);
        QueueRequest bypassed = waitingRequest("REQ-BYPASSED", 0.1, T0.plusSeconds(300), 4);

        PolicySelection selection = evaluate(new AgingDebtPolicy(), profile, T0.plusSeconds(600),
                List.of(urgentNoDebt, bypassed));

        assertEquals("REQ-BYPASSED", selection.getSelectedRequest().getRequestId());
        CandidateScoreBreakdown winner = selection.getCandidateBreakdowns().getFirst();
        assertEquals(0.0, winner.getUrgencyValue(), 1e-9);
        assertEquals(0.65, winner.getFinalScore(), 1e-9);
    }

    @Test
    void fullAfasScoresAllCandidatesAndBreaksTiesDeterministically() {
        // wU=0.5, wA=0.3, wF=0.2; saturation=600s; Dmax=5
        QueueProfile profile = buildProfile(0.5, 0.3, 0.2, TieBreakingPolicy.ARRIVAL_THEN_ID);
        Instant evalTime = T0.plusSeconds(600);

        // REQ-1: U=0.3, A=1.0 (600/600), F=1.0 (5/5) -> S = 0.15 + 0.30 + 0.20 = 0.65
        // REQ-2: U=0.9, A=0.0 (0/600),   F=0.0 (0/5) -> S = 0.45 + 0.00 + 0.00 = 0.45
        QueueRequest starved = waitingRequest("REQ-1", 0.3, T0, 5);
        QueueRequest freshHigh = waitingRequest("REQ-2", 0.9, evalTime, 0);

        PolicySelection selection = evaluate(new FairQueuePolicy(), profile, evalTime,
                List.of(freshHigh, starved));

        assertEquals("REQ-1", selection.getSelectedRequest().getRequestId());
        assertEquals(2, selection.getCandidateBreakdowns().size());
        assertEquals(0.65, selection.getCandidateBreakdowns().get(0).getFinalScore(), 1e-9);
        assertEquals(0.45, selection.getCandidateBreakdowns().get(1).getFinalScore(), 1e-9);
        assertEquals(1, selection.getCandidateBreakdowns().get(0).getRank());
        assertEquals(2, selection.getCandidateBreakdowns().get(1).getRank());

        // Exact tie-breaking test with ARRIVAL_THEN_ID vs URGENCY_THEN_ARRIVAL_THEN_ID
        QueueRequest tieEarlyLowU = waitingRequest("REQ-Z", 0.4, T0, 0);
        QueueRequest tieLateEqualScore = waitingRequest("REQ-A", 0.4, T0.plusSeconds(10), 0);
        // Same U=0.4, same F=0, same evaluation at T0+600? Adjust saturation/time so scores truly tie:
        QueueRequest tieA = waitingRequest("REQ-B", 0.4, T0, 0);
        QueueRequest tieB = waitingRequest("REQ-A", 0.4, T0, 0);
        PolicySelection tieSelection = evaluate(new FairQueuePolicy(), profile, T0.plusSeconds(60),
                List.of(tieA, tieB));
        assertEquals("REQ-A", tieSelection.getSelectedRequest().getRequestId());

        // Verify DEBT_THEN_ARRIVAL_THEN_ID tie-breaker when score ties
        QueueProfile debtTieProfile = QueueProfile.builder("debt-tie", "1.0", "Test")
                .weightProfile(WeightProfile.of("w", "1.0", "Balanced", 0.5, 0.0, 0.5, T0, true))
                .tieBreakingPolicy(TieBreakingPolicy.DEBT_THEN_ARRIVAL_THEN_ID)
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofSeconds(600), true))
                .fairnessPolicyConfig(new FairnessPolicyConfig(5, 1, true))
                .build();
        // Both score 0.50: (U=0.8, F=0.2 [debt=1]) vs (U=0.2, F=0.8 [debt=4])
        QueueRequest lowDebt = waitingRequest("REQ-1", 0.8, T0, 1);
        QueueRequest highDebt = waitingRequest("REQ-2", 0.2, T0.plusSeconds(10), 4);
        PolicySelection debtTie = evaluate(new FairQueuePolicy(), debtTieProfile, T0.plusSeconds(300),
                List.of(lowDebt, highDebt));
        assertEquals("REQ-2", debtTie.getSelectedRequest().getRequestId());
    }

    @Test
    void capabilitySpecificityFirstPreservesGeneralistResources() {
        Clock clock = Clock.fixed(T0, ZoneOffset.UTC);
        QueueProfile profile = QueueProfile.builder("spec-first", "1.0", "Test")
                .resourceSelectionPolicy(new CapabilitySpecificityFirstPolicy())
                .build();
        QueueEngine engine = new DefaultQueueEngine(profile, new FairQueuePolicy(), clock);

        engine.registerResource(ServiceResource.create("R-GENERALIST", "Multi Desk", Set.of("GEN", "LAB", "VIP")));
        engine.registerResource(ServiceResource.create("R-SPECIALIST", "Gen Only Desk", Set.of("GEN")));

        engine.register(QueueRequest.create("REQ-GEN", "General", Set.of("GEN"), 0.5));
        AllocationResult result = engine.allocateNext();

        // Must choose R-SPECIALIST (1 capability) over R-GENERALIST (3 capabilities).
        assertEquals("R-SPECIALIST", result.getDecisionRecord().orElseThrow().getSelectedResourceId());
    }

    @Test
    void leastUtilizedCompatibleSelectsResourceWithLowestBusyTime() {
        SteppingClock clock = new SteppingClock(T0);
        QueueProfile profile = QueueProfile.builder("least-util", "1.0", "Test")
                .resourceSelectionPolicy(new LeastUtilizedCompatiblePolicy())
                .build();
        QueueEngine engine = new DefaultQueueEngine(profile, new FairQueuePolicy(), clock);

        engine.registerResource(ServiceResource.create("R-1", "Desk 1", Set.of("GEN")));
        engine.registerResource(ServiceResource.create("R-2", "Desk 2", Set.of("GEN")));

        // Run a 40s service on R-1 so R-1 has 40,000ms busy time and R-2 has 0ms.
        engine.register(QueueRequest.create("REQ-1", "Gen", Set.of("GEN"), 0.5));
        engine.allocateNext(); // picks R-1 (tie-break ID)
        engine.startService("REQ-1");
        clock.advanceSeconds(40);
        engine.complete("REQ-1");

        // Next request must pick R-2 (0ms busy) rather than R-1 (40,000ms busy).
        engine.register(QueueRequest.create("REQ-2", "Gen", Set.of("GEN"), 0.5));
        AllocationResult second = engine.allocateNext();
        assertEquals("R-2", second.getDecisionRecord().orElseThrow().getSelectedResourceId());
    }

    @Test
    void quantizedComparatorRemainsTransitiveAcrossNearlyEqualScores() {
        QueueProfile profile = buildProfile(1.0, 0.0, 0.0, TieBreakingPolicy.ARRIVAL_THEN_ID);
        List<QueueRequest> candidates = new java.util.ArrayList<>();
        // Construct 40 candidates spaced by 4e-13 inside an epsilon-transitivity hazard window.
        for (int i = 0; i < 40; i++) {
            double u = 0.5000000000000 + (i * 4e-13);
            candidates.add(waitingRequest(String.format("REQ-%02d", 40 - i), u, T0.plusSeconds(i % 3), 0));
        }
        PolicySelection selection = evaluate(new StaticPriorityPolicy(), profile, T0.plusSeconds(10), candidates);
        assertEquals(40, selection.getCandidateBreakdowns().size());
        assertEquals(1, selection.getCandidateBreakdowns().getFirst().getRank());

        // Explicitly test 3 scores separated by 8e-13 (<1e-12 neighbor diff, >1e-12 extreme diff)
        QueueRequest a = waitingRequest("REQ-C", 0.5000000000000, T0, 0);
        QueueRequest b = waitingRequest("REQ-B", 0.5000000000008, T0, 0);
        QueueRequest c = waitingRequest("REQ-A", 0.5000000000016, T0, 0);
        PolicySelection tri = evaluate(new StaticPriorityPolicy(), profile, T0, List.of(a, b, c));
        assertEquals("REQ-A", tri.getSelectedRequest().getRequestId());
    }

    private static QueueProfile buildProfile(double wU, double wA, double wF, TieBreakingPolicy tiePolicy) {
        return QueueProfile.builder("test-profile", "1.0", "Test Domain")
                .urgencyPolicy(UrgencyPolicy.directNormalized())
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofSeconds(600), true))
                .fairnessPolicyConfig(new FairnessPolicyConfig(5, 1, true))
                .weightProfile(WeightProfile.of("w1", "1.0", "Test Weights", wU, wA, wF, T0, true))
                .resourceSelectionPolicy(new FirstAvailableResourcePolicy())
                .tieBreakingPolicy(tiePolicy)
                .build();
    }

    private static QueueRequest waitingRequest(String id, double urgency, Instant arrival, int debt) {
        return QueueRequest.snapshot(
                id, "Category", id, Set.of("GEN"), urgency,
                RequestStatus.WAITING, arrival, null, null, null, null, debt);
    }

    private static PolicySelection evaluate(
            SchedulingPolicy policy,
            QueueProfile profile,
            Instant evalTime,
            List<QueueRequest> requests) {
        ServiceResource res = ServiceResource.create("R-1", "Resource 1", Set.of("GEN"));
        Map<String, List<ServiceResource>> map = new java.util.LinkedHashMap<>();
        for (QueueRequest r : requests) {
            map.put(r.getRequestId(), List.of(res));
        }
        return policy.selectCandidate(new SchedulingContext(evalTime, profile, requests, map));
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
