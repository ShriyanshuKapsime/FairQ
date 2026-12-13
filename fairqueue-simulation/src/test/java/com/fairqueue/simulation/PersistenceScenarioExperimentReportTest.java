package com.fairqueue.simulation;

import com.fairqueue.core.ahp.AhpWeightCalculator;
import com.fairqueue.core.ahp.PairwiseComparisonMatrix;
import com.fairqueue.core.ahp.WeightPresetCatalog;
import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.AgingOnlyPolicy;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.algorithm.StaticPriorityPolicy;
import com.fairqueue.core.config.CapabilitySpecificityFirstPolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.config.UrgencyPolicy;
import com.fairqueue.core.integration.AbstractDomainAdapter;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.integration.DomainRequestSpec;
import com.fairqueue.core.integration.DomainResourceSpec;
import com.fairqueue.simulation.persistence.AppSettingsRecord;
import com.fairqueue.simulation.persistence.DomainConfigRecord;
import com.fairqueue.simulation.persistence.FairQueueDataStore;
import com.fairqueue.simulation.persistence.StoredWeightProfile;
import com.fairqueue.simulation.persistence.WeightProfileOrigin;
import com.fairqueue.simulation.report.CsvReportExporter;
import com.fairqueue.simulation.report.PdfReportExporter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests local persistence (roundtrip CRUD + corrupted JSON recovery), scenario validation,
 * deterministic experiment execution &amp; cancellation, and CSV/PDF report exports.
 */
class PersistenceScenarioExperimentReportTest {

    private static DomainProfile testDomainProfile() {
        Map<String, Double> scores = Map.of("CRITICAL", 0.95, "STANDARD", 0.45, "ROUTINE", 0.20);
        UrgencyPolicy policy = new UrgencyPolicy(scores, UrgencyPolicy.ResolutionMode.MAPPED_WITH_DIRECT_FALLBACK);
        var adapter = new AbstractDomainAdapter("test-domain", "Test Domain", policy, "Test urgency mapping") {
        };
        return new DomainProfile(
                "test-domain",
                "Test Domain",
                "Test multi-capability scenario domain",
                "Test profile only",
                List.of("CRITICAL", "STANDARD", "ROUTINE"),
                scores,
                List.of(
                        new DomainResourceSpec("RES-A", "General Agent", Set.of("GENERAL"), "General desk"),
                        new DomainResourceSpec("RES-B", "Specialist Agent", Set.of("GENERAL", "SPECIAL"), "Specialist desk")
                ),
                List.of(
                        new DomainRequestSpec("REQ-1", "Routine Check", "ROUTINE", "ROUTINE", Set.of("GENERAL"), 0, 120),
                        new DomainRequestSpec("REQ-2", "Critical Issue", "CRITICAL", "CRITICAL", Set.of("GENERAL"), 5, 90),
                        new DomainRequestSpec("REQ-3", "Special Review", "STANDARD", "STANDARD", Set.of("SPECIAL"), 10, 100)
                ),
                QueueProfile.builder("test-qp", "1.0", "Test Domain").build(),
                new FairQueuePolicy(),
                adapter);
    }

    @Test
    void storagePersistsAndRecoversFromCorruptedFiles(@TempDir Path tempDir) throws Exception {
        FairQueueDataStore store = new FairQueueDataStore(tempDir);

        // Save AHP-generated weight profile with matrix & consistency report
        PairwiseComparisonMatrix matrix = PairwiseComparisonMatrix.forThreeCriteria(3.0, 5.0, 2.0);
        WeightProfile ahp = new AhpWeightCalculator().buildThreeCriterionProfile(
                "ahp-p1", "1.0", "AHP Test Policy", matrix,
                AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR,
                Instant.now(), false);
        store.profiles().saveWeightProfile(new StoredWeightProfile(ahp, WeightProfileOrigin.AHP_GENERATED));

        // Corrupt a matching weight profile JSON file to verify graceful recovery
        Files.writeString(tempDir.resolve("profiles").resolve("weight-broken.json"), "{ invalid-json ");
        var loadedWeights = store.profiles().loadAllWeightProfiles();
        assertEquals(1, loadedWeights.items().size());
        assertEquals("ahp-p1", loadedWeights.items().getFirst().profile().getProfileId());
        assertEquals(WeightProfileOrigin.AHP_GENERATED, loadedWeights.items().getFirst().origin());
        assertTrue(loadedWeights.items().getFirst().profile().getSourceMatrix().isPresent());
        assertFalse(loadedWeights.recoveryWarnings().isEmpty());

        // Delete weight profile cleanly
        store.profiles().deleteWeightProfile("ahp-p1");
        assertTrue(store.profiles().loadAllWeightProfiles().items().stream()
                .noneMatch(p -> p.profile().getProfileId().equals("ahp-p1")));

        // Domain config persistence
        DomainConfigRecord cfg = new DomainConfigRecord(
                "test-domain", 90, 8, 2,
                "FairQueue AFAS", "Capability Specificity First", "ahp-p1");
        store.profiles().saveDomainConfig(cfg);
        var loadedCfgs = store.profiles().loadAllDomainConfigs();
        assertEquals(1, loadedCfgs.items().size());
        assertEquals(90, loadedCfgs.items().getFirst().agingSaturationSeconds());
        assertEquals(8, loadedCfgs.items().getFirst().maxDebt());

        // Scenario save / load / delete
        CustomScenario scenario = CustomScenario.fromDomainSample("scen-1", "Test Surge", testDomainProfile());
        store.scenarios().save(scenario);
        assertEquals(1, store.scenarios().loadAll().items().size());
        store.scenarios().delete("scen-1");
        assertTrue(store.scenarios().loadAll().items().isEmpty());

        // Settings persistence
        AppSettingsRecord settings = new AppSettingsRecord("test-domain", "ahp-p1", 90, 8);
        store.settings().save(settings);
        assertEquals("test-domain", store.settings().load().items().getFirst().activeDomainId());
    }

    @Test
    void scenarioValidatorRejectsInvalidAndUnservableDefinitions() {
        DomainProfile domain = testDomainProfile();
        ScenarioValidator validator = new ScenarioValidator();

        CustomScenario valid = CustomScenario.fromDomainSample("s-ok", "Valid", domain);
        assertTrue(validator.validate(valid, domain).valid());

        CustomScenario broken = new CustomScenario(
                "s-bad",
                "Broken Scenario",
                "Contains duplicate IDs, negative offsets, and missing capabilities",
                domain.getDomainId(),
                List.of(
                        new ScenarioResourceEntry("R1", "Res 1", "Type", Set.of("GENERAL"), true, ""),
                        new ScenarioResourceEntry("R1", "Dup Res", "Type", Set.of("GENERAL"), false, "")
                ),
                List.of(
                        new ScenarioRequestEntry("Q1", "Req 1", "ROUTINE", "ROUTINE", Set.of("GENERAL"), -5, 0, ""),
                        new ScenarioRequestEntry("Q2", "Unservable", "CRITICAL", "CRITICAL", Set.of("ULTRA_RARE"), 0, 30, "")
                ),
                Instant.now(), Instant.now());

        ScenarioValidationResult invalidRes = validator.validate(broken, domain);
        assertFalse(invalidRes.valid());
        assertTrue(invalidRes.errors().size() >= 4, "Should catch duplicate resource, negative arrival, zero duration, unservable cap");
    }

    @Test
    void experimentRunnerIsDeterministicSupportsCancellationAndExportsCsvPdf(@TempDir Path tempDir) throws Exception {
        DomainProfile domain = testDomainProfile();
        CustomScenario scenario = CustomScenario.fromDomainSample("s-exp", "Controlled Run", domain);
        SimulationWorkload workload = scenario.toSimulationWorkload(domain);

        ExperimentConfig config = new ExperimentConfig(
                "exp-001", "Deterministic AFAS Benchmark",
                domain.getDomainId(), domain.getDomainName(),
                scenario.scenarioId(), scenario.name(),
                List.of("FAIRQUEUE_AFAS", "FCFS", "STATIC_PRIORITY", "AGING_ONLY"),
                "Capability Specificity First",
                "balanced", "Balanced Preset",
                0.50, 0.30, 0.20, 120, 10, 2, 42L);

        List<ExperimentRunner.PolicyEntry> policies = List.of(
                new ExperimentRunner.PolicyEntry("FAIRQUEUE_AFAS", FairQueuePolicy::new),
                new ExperimentRunner.PolicyEntry("FCFS", FcfsPolicy::new),
                new ExperimentRunner.PolicyEntry("STATIC_PRIORITY", StaticPriorityPolicy::new),
                new ExperimentRunner.PolicyEntry("AGING_ONLY", AgingOnlyPolicy::new)
        );

        ExperimentRunner runner = new ExperimentRunner();
        ExperimentReport run1 = runner.execute(
                config, workload, policies, new CapabilitySpecificityFirstPolicy(),
                WeightPresetCatalog.balanced(), new AtomicBoolean(false), null);
        ExperimentReport run2 = runner.execute(
                config, workload, policies, new CapabilitySpecificityFirstPolicy(),
                WeightPresetCatalog.balanced(), new AtomicBoolean(false), null);

        assertEquals(4, run1.policyResults().size());
        assertEquals(run1.policyResults().getFirst().getCompletedRequests(),
                run2.policyResults().getFirst().getCompletedRequests());
        assertEquals(run1.policyResults().getFirst().getTotalBypasses(),
                run2.policyResults().getFirst().getTotalBypasses());

        // Cooperative cancellation check
        AtomicBoolean cancelled = new AtomicBoolean(true);
        assertThrows(CancellationException.class, () -> runner.execute(
                config, workload, policies, new CapabilitySpecificityFirstPolicy(),
                WeightPresetCatalog.balanced(), cancelled, null));

        // Persist experiment report and reload
        FairQueueDataStore store = new FairQueueDataStore(tempDir);
        store.experiments().save(run1);
        List<ExperimentReport> reloaded = store.experiments().loadAll().items();
        assertEquals(1, reloaded.size());
        assertEquals("Deterministic AFAS Benchmark", reloaded.getFirst().experimentName());

        // CSV Export verification
        Path csvPath = tempDir.resolve("report.csv");
        new CsvReportExporter().exportToFile(run1, csvPath);
        String csv = Files.readString(csvPath, StandardCharsets.UTF_8);
        assertTrue(csv.contains("# experimentName=Deterministic AFAS Benchmark"));
        assertTrue(csv.contains("FairQueue AFAS"));
        assertTrue(csv.contains("PolicyId,ResourceId,ResourceName"));

        // PDF Export verification
        Path pdfPath = tempDir.resolve("report.pdf");
        new PdfReportExporter().exportToFile(run1, pdfPath);
        byte[] pdfBytes = Files.readAllBytes(pdfPath);
        String pdfText = new String(pdfBytes, StandardCharsets.ISO_8859_1);
        assertTrue(pdfText.startsWith("%PDF-1.4"));
        assertTrue(pdfText.contains("%%EOF"));
        assertTrue(pdfText.contains("Deterministic AFAS Benchmark"));
    }
}
