package com.fairqueue.simulation;

import com.fairqueue.core.ahp.WeightPresetCatalog;
import com.fairqueue.core.algorithm.AgingDebtPolicy;
import com.fairqueue.core.algorithm.AgingOnlyPolicy;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.algorithm.StaticPriorityPolicy;
import com.fairqueue.core.config.AgingPolicyConfig;
import com.fairqueue.core.config.CapabilitySpecificityFirstPolicy;
import com.fairqueue.core.config.FairnessPolicyConfig;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.model.ServiceResource;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkloadComparisonRunnerTest {

    @Test
    void comparesAllFivePoliciesDeterministicallyOnIdenticalWorkload() {
        QueueProfile baseProfile = QueueProfile.builder("sim-test", "1.0", "Benchmark")
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofSeconds(120), true))
                .fairnessPolicyConfig(new FairnessPolicyConfig(4, 1, true))
                .weightProfile(WeightPresetCatalog.balanced())
                .resourceSelectionPolicy(new CapabilitySpecificityFirstPolicy())
                .build();

        SimulationWorkload workload = new SimulationWorkload(
                "w-1",
                "Contention Benchmark",
                "Shared server contention",
                baseProfile,
                List.of(ServiceResource.create("R-1", "Shared Counter", Set.of("GEN"))),
                List.of(
                        new SimulationRequestSpec("S-1", "Low Early", "Routine", Set.of("GEN"), 0.1, 0, 60),
                        new SimulationRequestSpec("S-2", "Urgent 1", "Urgent", Set.of("GEN"), 0.9, 10, 60),
                        new SimulationRequestSpec("S-3", "Urgent 2", "Urgent", Set.of("GEN"), 0.95, 20, 60),
                        new SimulationRequestSpec("S-4", "Urgent 3", "Urgent", Set.of("GEN"), 0.9, 30, 60)
                )
        );

        List<PolicyComparisonTarget> targets = List.of(
                new PolicyComparisonTarget("FCFS", new FcfsPolicy()),
                new PolicyComparisonTarget("Static Priority", new StaticPriorityPolicy()),
                new PolicyComparisonTarget("Aging Only", new AgingOnlyPolicy()),
                new PolicyComparisonTarget("Aging + Debt", new AgingDebtPolicy()),
                new PolicyComparisonTarget("FairQueue AFAS", new FairQueuePolicy())
        );

        WorkloadComparisonRunner runner = new WorkloadComparisonRunner();
        List<PolicyComparisonMetrics> run1 = runner.comparePolicies(workload, targets);
        List<PolicyComparisonMetrics> run2 = runner.comparePolicies(workload, targets);

        assertEquals(5, run1.size());
        for (int i = 0; i < run1.size(); i++) {
            PolicyComparisonMetrics m1 = run1.get(i);
            PolicyComparisonMetrics m2 = run2.get(i);
            assertEquals(4, m1.getRequestsCompleted());
            assertEquals(0, m1.getRequestsWaiting());
            assertEquals(m1.getAverageWaitingDuration(), m2.getAverageWaitingDuration());
            assertEquals(m1.getMaxWaitingDuration(), m2.getMaxWaitingDuration());
            assertEquals(m1.getTotalBypasses(), m2.getTotalBypasses());
            assertEquals(m1.getTotalDebtAccrued(), m2.getTotalDebtAccrued());
            assertTrue(m1.getResourceUtilizationRatio().isPresent());
        }
    }
}
