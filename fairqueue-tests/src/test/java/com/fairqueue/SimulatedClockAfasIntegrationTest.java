package com.fairqueue;

import com.fairqueue.core.ahp.AhpWeightCalculator;
import com.fairqueue.core.ahp.PairwiseComparisonMatrix;
import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.config.AgingPolicyConfig;
import com.fairqueue.core.config.CapabilitySpecificityFirstPolicy;
import com.fairqueue.core.config.FairnessPolicyConfig;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.ServiceResource;
import com.fairqueue.simulation.SimulatedClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Cross-module deterministic integration test combining {@link SimulatedClock},
 * {@link AhpWeightCalculator}, {@link FairQueuePolicy}, and {@link CapabilitySpecificityFirstPolicy}.
 */
class SimulatedClockAfasIntegrationTest {

    @Test
    void ahpConfiguredAfasPreventsIndefiniteStarvationAcrossSimulatedTime() {
        Instant t0 = Instant.parse("2026-01-01T08:00:00Z");
        SimulatedClock clock = new SimulatedClock(t0);

        PairwiseComparisonMatrix matrix = PairwiseComparisonMatrix.forThreeCriteria(2.0, 2.0, 1.0);
        WeightProfile weights = new AhpWeightCalculator().buildThreeCriterionProfile(
                "ahp-balanced-int", "1.0", "Balanced Integration",
                matrix, AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR, t0, true);

        QueueProfile profile = QueueProfile.builder("int-profile", "1.0", "Generic Integration")
                .weightProfile(weights)
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofSeconds(120), true))
                .fairnessPolicyConfig(new FairnessPolicyConfig(3, 1, true))
                .resourceSelectionPolicy(new CapabilitySpecificityFirstPolicy())
                .build();

        QueueEngine engine = new DefaultQueueEngine(profile, new FairQueuePolicy(), clock);
        engine.registerResource(ServiceResource.create("R-GEN-ONLY", "General Only", Set.of("GEN")));
        engine.registerResource(ServiceResource.create("R-MULTI", "General + Spec", Set.of("GEN", "SPEC")));

        // Low-urgency request arrives first; high-urgency request also arrives.
        engine.register(QueueRequest.create("REQ-LOW", "Routine", Set.of("GEN"), 0.1));
        engine.register(QueueRequest.create("REQ-HIGH-1", "Urgent", Set.of("GEN"), 0.9));

        // First opportunity picks REQ-HIGH-1 on R-GEN-ONLY (specificity-first keeps R-MULTI free!).
        AllocationResult a1 = engine.allocateNext();
        assertEquals("REQ-HIGH-1", a1.getDecisionRecord().orElseThrow().getSelectedRequestId());
        assertEquals("R-GEN-ONLY", a1.getDecisionRecord().orElseThrow().getSelectedResourceId());

        // Second opportunity picks REQ-LOW on R-MULTI, verifying its debt cleared on startService.
        AllocationResult a2 = engine.allocateNext();
        assertEquals("REQ-LOW", a2.getDecisionRecord().orElseThrow().getSelectedRequestId());
        assertEquals(1, engine.getSnapshot().getRequests().stream()
                .filter(r -> r.getRequestId().equals("REQ-LOW"))
                .findFirst().orElseThrow().getFairnessDebt());

        engine.startService("REQ-LOW");
        assertEquals(0, engine.getSnapshot().getRequests().stream()
                .filter(r -> r.getRequestId().equals("REQ-LOW"))
                .findFirst().orElseThrow().getFairnessDebt());
    }
}
