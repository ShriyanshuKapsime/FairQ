package com.fairqueue;

import com.fairqueue.core.ahp.AhpWeightCalculator;
import com.fairqueue.core.ahp.PairwiseComparisonMatrix;
import com.fairqueue.core.ahp.WeightPresetCatalog;
import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.algorithm.StaticPriorityPolicy;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.demo.domain.DomainProfileCatalog;
import com.fairqueue.demo.domain.HospitalDomainAdapter;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.simulation.PolicyComparisonMetrics;
import com.fairqueue.simulation.PolicyComparisonTarget;
import com.fairqueue.simulation.SimulationWorkload;
import com.fairqueue.simulation.persistence.FairQueueDataStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Integration tests verifying AHP weight profiles applied to FairQueue AFAS and
 * identical-workload policy comparisons across domain workloads.
 */
class AhpAndPolicyComparisonWorkflowTest {

    @Test
    void generatedAhpWeightsApplyToEngineAndAffectAllocationDecisions(@TempDir Path tempDir) {
        ApplicationSession session = new ApplicationSession(new FairQueueDataStore(tempDir));
        try {
            // Configure AHP weights strongly favoring Fairness Debt (F=7 over U, F=5 over A -> U/F=1/7, A/F=1/5)
            PairwiseComparisonMatrix matrix = PairwiseComparisonMatrix.forThreeCriteria(1.0 / 2.0, 1.0 / 7.0, 1.0 / 5.0);
            WeightProfile fairnessHeavy = new AhpWeightCalculator().buildThreeCriterionProfile(
                    "ahp-fairness-test",
                    "1.0",
                    "Fairness-Heavy AHP",
                    matrix,
                    AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR,
                    Instant.now(),
                    false);
            assertTrue(fairnessHeavy.getFairnessDebtWeight() > fairnessHeavy.getUrgencyWeight());

            session.saveWeightProfile(fairnessHeavy);
            session.applyWeightProfile(fairnessHeavy, true);
            assertTrue(session.getSavedWeightProfiles().stream()
                    .anyMatch(p -> p.getProfileId().equals("ahp-fairness-test")));

            session.registerResource("R-1", "Shared Desk", "GEN");
            // Bypass REQ-LOW once under Static Priority or AFAS, then inspect AFAS decision with fairness weights.
            session.registerRequest("REQ-URGENT-1", "Urgent", "Urgent 1", "GEN", 0.90);
            session.registerRequest("REQ-LOW", "Routine", "Routine", "GEN", 0.15);

            AllocationResult first = session.allocateNext();
            String firstId = first.getDecisionRecord().orElseThrow().getSelectedRequestId();
            session.startService(firstId);
            session.completeRequest(firstId);

            // Now REQ-LOW has debt=1; submit another medium request (0.50). Fairness-heavy weights favor REQ-LOW.
            session.registerRequest("REQ-MED", "Standard", "Standard", "GEN", 0.50);
            AllocationResult second = session.allocateNext();
            assertEquals("REQ-LOW", second.getDecisionRecord().orElseThrow().getSelectedRequestId());
            assertEquals(fairnessHeavy.getFairnessDebtWeight(),
                    second.getDecisionRecord().orElseThrow().getCandidateBreakdowns().getFirst().getFairnessWeight(),
                    1e-6);
        } finally {
            session.shutdown();
        }
    }

    @Test
    void policyComparisonRunsIdenticalWorkloadAcrossPoliciesAndAhpWeights(@TempDir Path tempDir) {
        ApplicationSession session = new ApplicationSession(new FairQueueDataStore(tempDir));
        try {
            DomainProfile hospital = DomainProfileCatalog.createDefaultRegistry()
                    .requireById(HospitalDomainAdapter.DOMAIN_ID);
            SimulationWorkload workload = SimulationWorkload.fromDomainProfile(hospital);

            List<PolicyComparisonMetrics> metrics = session.runPolicyComparison(workload, List.of(
                    new PolicyComparisonTarget("FCFS", new FcfsPolicy()),
                    new PolicyComparisonTarget("Static Priority", new StaticPriorityPolicy()),
                    new PolicyComparisonTarget("AFAS Balanced", new FairQueuePolicy(), WeightPresetCatalog.balanced()),
                    new PolicyComparisonTarget("AFAS Urgency", new FairQueuePolicy(), WeightPresetCatalog.urgencyFocused())
            ));

            assertEquals(4, metrics.size());
            for (PolicyComparisonMetrics row : metrics) {
                assertEquals(workload.getRequests().size(), row.getRequestsCompleted());
                assertEquals(0, row.getRequestsWaiting());
                assertTrue(row.getAverageWaitingDuration().isPresent());
                assertTrue(row.getResourceUtilizationRatio().isPresent());
            }
        } finally {
            session.shutdown();
        }
    }
}
