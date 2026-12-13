package com.fairqueue;

import com.fairqueue.core.ahp.AhpWeightCalculator;
import com.fairqueue.core.ahp.PairwiseComparisonMatrix;
import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.algorithm.StaticPriorityPolicy;
import com.fairqueue.core.config.CapabilitySpecificityFirstPolicy;
import com.fairqueue.demo.domain.HospitalDomainAdapter;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.demo.state.PolicyCatalog;
import com.fairqueue.simulation.CustomScenario;
import com.fairqueue.simulation.ExperimentConfig;
import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.ExperimentRunner;
import com.fairqueue.simulation.ScenarioRequestEntry;
import com.fairqueue.simulation.ScenarioResourceEntry;
import com.fairqueue.simulation.persistence.DomainConfigRecord;
import com.fairqueue.simulation.persistence.FairQueueDataStore;
import com.fairqueue.simulation.persistence.StoredWeightProfile;
import com.fairqueue.simulation.persistence.WeightProfileOrigin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end Phase 5 workflow test verifying restart persistence across separate {@link ApplicationSession}
 * instances, custom scenario creation, experiment execution, report persistence, and CSV/PDF export.
 */
class Phase5WorkflowIntegrationTest {

    @Test
    void phase5PersistenceScenarioExperimentAndExportSurviveRestart(@TempDir Path tempDir) throws Exception {
        FairQueueDataStore dataStore = new FairQueueDataStore(tempDir);
        ApplicationSession session1 = new ApplicationSession(dataStore);
        try {
            // 1. Create and persist custom AHP weight profile + duplicate + rename
            PairwiseComparisonMatrix matrix = PairwiseComparisonMatrix.forThreeCriteria(3.0, 5.0, 2.0);
            WeightProfile ahpProfile = new AhpWeightCalculator().buildThreeCriterionProfile(
                    "ahp-hospital-focus",
                    "1.0-ahp",
                    "AHP Hospital Focus",
                    matrix,
                    AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR,
                    Instant.now(),
                    false);
            StoredWeightProfile storedAhp = new StoredWeightProfile(ahpProfile, WeightProfileOrigin.AHP_GENERATED);
            session1.saveStoredWeightProfile(storedAhp);

            StoredWeightProfile duplicated = session1.duplicateWeightProfile(
                    storedAhp, "ahp-hospital-copy", "AHP Hospital Copy");
            session1.renameWeightProfile(duplicated, "ahp-hospital-renamed", "AHP Hospital Tuned");

            // 2. Save domain config override
            var healthcare = session1.listDomainProfiles().stream()
                    .filter(d -> d.getDomainId().equals(HospitalDomainAdapter.DOMAIN_ID))
                    .findFirst()
                    .orElseThrow();
            session1.saveDomainConfiguration(new DomainConfigRecord(
                    healthcare.getDomainId(),
                    180,
                    9,
                    1,
                    PolicyCatalog.SchedulingPolicyOption.FAIRQUEUE_AFAS.createPolicy().getName(),
                    PolicyCatalog.ResourcePolicyOption.CAPABILITY_SPECIFICITY.createPolicy().getName(),
                    "ahp-hospital-renamed"));
            session1.switchDomain(healthcare, false);
            assertEquals(180L, session1.getProfile().getAgingPolicyConfig().getAgingSaturationTime().toSeconds());
            assertEquals(9, session1.getProfile().getFairnessPolicyConfig().getMaxDebt());

            // 3. Build custom scenario and persist
            CustomScenario customScenario = new CustomScenario(
                    "scen-er-surge",
                    "ER Night Surge",
                    "High-load custom hospital scenario",
                    healthcare.getDomainId(),
                    List.of(
                            new ScenarioResourceEntry("BAY-1", "Trauma Bay 1", "Trauma", Set.of("TRIAGE", "TRAUMA"), true, "Active"),
                            new ScenarioResourceEntry("DESK-1", "General Desk", "General", Set.of("TRIAGE"), true, "Active")
                    ),
                    List.of(
                            new ScenarioRequestEntry("P-1", "Minor Check", "Follow-up appointment", "Follow-up appointment", Set.of("TRIAGE"), 0, 90, ""),
                            new ScenarioRequestEntry("P-2", "Urgent Trauma", "Emergency patient", "Emergency patient", Set.of("TRIAGE", "TRAUMA"), 5, 120, "")
                    ),
                    Instant.now(), Instant.now());
            session1.saveScenario(customScenario);

            // 4. Execute experiment on custom scenario and save report
            ExperimentConfig expConfig = new ExperimentConfig(
                    "exp-er-surge-01",
                    "ER Night Surge Comparison",
                    healthcare.getDomainId(),
                    healthcare.getDomainName(),
                    customScenario.scenarioId(),
                    customScenario.name(),
                    List.of("FAIRQUEUE_AFAS", "FCFS", "STATIC_PRIORITY"),
                    "Capability Specificity First",
                    ahpProfile.getProfileId(),
                    ahpProfile.getLabel(),
                    ahpProfile.getUrgencyWeight(),
                    ahpProfile.getAgingWeight(),
                    ahpProfile.getFairnessDebtWeight(),
                    180, 9, 1, 77L);

            ExperimentReport report = session1.executeExperiment(
                    expConfig,
                    customScenario.toSimulationWorkload(healthcare),
                    List.of(
                            new ExperimentRunner.PolicyEntry("FAIRQUEUE_AFAS", FairQueuePolicy::new),
                            new ExperimentRunner.PolicyEntry("FCFS", FcfsPolicy::new),
                            new ExperimentRunner.PolicyEntry("STATIC_PRIORITY", StaticPriorityPolicy::new)
                    ),
                    new CapabilitySpecificityFirstPolicy(),
                    ahpProfile,
                    new AtomicBoolean(false),
                    null);
            session1.saveExperimentReport(report);

            // 5. Export CSV and PDF
            Path csvOut = tempDir.resolve("er-surge.csv");
            Path pdfOut = tempDir.resolve("er-surge.pdf");
            session1.exportReportCsv(report, csvOut);
            session1.exportReportPdf(report, pdfOut);
            assertTrue(Files.size(csvOut) > 100);
            assertTrue(Files.size(pdfOut) > 500);
        } finally {
            session1.shutdown();
        }

        // 6. Simulate application restart on the same data directory
        ApplicationSession session2 = new ApplicationSession(new FairQueueDataStore(tempDir));
        try {
            assertTrue(session2.getStoredWeightProfiles().stream()
                    .anyMatch(p -> p.profile().getProfileId().equals("ahp-hospital-renamed")));
            assertFalse(session2.getStoredWeightProfiles().stream()
                    .anyMatch(p -> p.profile().getProfileId().equals("ahp-hospital-copy")));

            var overrideOpt = session2.getDomainConfigOverride(HospitalDomainAdapter.DOMAIN_ID);
            assertTrue(overrideOpt.isPresent());
            assertEquals(180L, overrideOpt.get().agingSaturationSeconds());
            assertEquals(9, overrideOpt.get().maxDebt());

            assertEquals(1, session2.getSavedScenarios().size());
            assertEquals("ER Night Surge", session2.getSavedScenarios().getFirst().name());

            assertEquals(1, session2.getSavedExperiments().size());
            assertEquals("ER Night Surge Comparison", session2.getSavedExperiments().getFirst().experimentName());
        } finally {
            session2.shutdown();
        }
    }
}
