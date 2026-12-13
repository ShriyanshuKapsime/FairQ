package com.fairqueue.simulation;

import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.algorithm.StaticPriorityPolicy;
import com.fairqueue.core.config.AgingPolicyConfig;
import com.fairqueue.core.config.CapabilitySpecificityFirstPolicy;
import com.fairqueue.core.config.FairnessPolicyConfig;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.model.ServiceResource;
import com.fairqueue.simulation.persistence.FairQueueDataStore;
import com.fairqueue.simulation.persistence.ParameterSweepStorage;
import com.fairqueue.simulation.persistence.StorageLoadResult;
import com.fairqueue.simulation.report.ResearchCsvExporter;
import com.fairqueue.simulation.report.ResearchPdfExporter;
import com.fairqueue.simulation.sweep.HeatmapMatrixData;
import com.fairqueue.simulation.sweep.InvalidSweepConfigurationException;
import com.fairqueue.simulation.sweep.ParameterCombination;
import com.fairqueue.simulation.sweep.ParameterSweepCombinationResult;
import com.fairqueue.simulation.sweep.ParameterSweepConfig;
import com.fairqueue.simulation.sweep.ParameterSweepRunner;
import com.fairqueue.simulation.sweep.ParameterSweepType;
import com.fairqueue.simulation.sweep.ParameterSweepValidator;
import com.fairqueue.simulation.sweep.ParameterSweepReport;
import com.fairqueue.simulation.sweep.ParetoAnalyzer;
import com.fairqueue.simulation.sweep.ParetoCandidate;
import com.fairqueue.simulation.sweep.ResearchInsightGenerator;
import com.fairqueue.simulation.sweep.SweepCancelledException;
import com.fairqueue.simulation.sweep.SweepValidationResult;
import com.fairqueue.simulation.sweep.WeightCriterion;
import com.fairqueue.simulation.sweep.WorkloadTransformer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies Phase 6.1 multi-dimensional parameter sweeps, validation & combinatorial guard,
 * deterministic workload scaling, seeded repetition reproducibility, cancellation partial saves,
 * Pareto frontier dominance, factual insight generation, heatmap matrix building, JSON persistence,
 * and CSV/PDF research exporters.
 */
class Phase61ParameterSweepTest {

    private static SimulationWorkload sampleWorkload() {
        QueueProfile profile = QueueProfile.builder("p61", "1.0", "Research Baseline")
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofSeconds(180), true))
                .fairnessPolicyConfig(new FairnessPolicyConfig(5, 1, true))
                .build();

        return new SimulationWorkload(
                "wk-p61",
                "Emergency Multi-Capability Baseline",
                "Mixed urgency requests across specialized desks",
                profile,
                List.of(
                        ServiceResource.create("R-GEN", "General Desk", Set.of("GEN")),
                        ServiceResource.create("R-CARDIO", "Cardio Desk", Set.of("GEN", "CARDIO")),
                        ServiceResource.create("R-TRAUMA", "Trauma Desk", Set.of("TRAUMA"))),
                List.of(
                        new SimulationRequestSpec("REQ-1", "Routine Check", "Routine", Set.of("GEN"), 0.20, 0, 90),
                        new SimulationRequestSpec("REQ-2", "Cardio Consult", "Priority", Set.of("CARDIO"), 0.65, 20, 120),
                        new SimulationRequestSpec("REQ-3", "Trauma Alert", "Critical", Set.of("TRAUMA"), 0.95, 40, 100),
                        new SimulationRequestSpec("REQ-4", "Follow-up", "Routine", Set.of("GEN"), 0.25, 60, 80),
                        new SimulationRequestSpec("REQ-5", "Acute Pain", "Urgent", Set.of("GEN"), 0.85, 80, 110),
                        new SimulationRequestSpec("REQ-6", "Trauma Followup", "Urgent", Set.of("TRAUMA"), 0.80, 100, 90)),
                Set.of());
    }

    private static List<ExperimentRunner.PolicyEntry> standardPolicies() {
        return List.of(
                new ExperimentRunner.PolicyEntry("FCFS", FcfsPolicy::new),
                new ExperimentRunner.PolicyEntry("STATIC_PRIORITY", StaticPriorityPolicy::new),
                new ExperimentRunner.PolicyEntry("AFAS_FAIRQUEUE", FairQueuePolicy::new));
    }

    @Test
    void validatorExpandsWeightGridSingleVariableAndEnforcesCombinatorialLimits() {
        ParameterSweepValidator validator = new ParameterSweepValidator();

        // 1. Valid 0.25 simplex weight grid -> (5 * 6) / 2 = 15 points summing strictly to 1.0
        ParameterSweepConfig gridCfg = new ParameterSweepConfig(
                "sw-grid", "AHP Weight Simplex", "test", "Test", "wk", "WK",
                ParameterSweepType.WEIGHT_GRID, WeightCriterion.URGENCY,
                List.of(0.4), 0.25,
                List.of(1.0), List.of(3), List.of(1.0), 0,
                List.of("FCFS", "AFAS_FAIRQUEUE"), "Capability Specificity First",
                "bal", "Balanced", 0.4, 0.3, 0.3,
                180, 5, ExperimentMode.DETERMINISTIC, 1, 42L,
                0.75, 120, 0.0, 0.0, 120);

        SweepValidationResult gridRes = validator.validateAndExpand(gridCfg, 3);
        assertTrue(gridRes.valid());
        assertEquals(15, gridRes.combinations().size());
        assertEquals(30, gridRes.totalPolicyExecutions());
        for (ParameterCombination c : gridRes.combinations()) {
            assertEquals(1.0, c.urgencyWeight() + c.agingWeight() + c.fairnessDebtWeight(), 1e-6);
        }

        // 2. Single-variable sweep preserves ratio of the other two weights
        ParameterSweepConfig singleCfg = new ParameterSweepConfig(
                "sw-single", "Urgency Sensitivity", "test", "Test", "wk", "WK",
                ParameterSweepType.WEIGHT_SINGLE_VARIABLE, WeightCriterion.URGENCY,
                List.of(0.2, 0.5, 0.8), 0.2,
                List.of(1.0), List.of(3), List.of(1.0), 0,
                List.of("AFAS_FAIRQUEUE"), "Capability Specificity First",
                "custom", "Custom", 0.4, 0.2, 0.4, // wA:wF = 1:2
                180, 5, ExperimentMode.DETERMINISTIC, 1, 42L,
                0.75, 120, 0.0, 0.0, 120);
        SweepValidationResult singleRes = validator.validateAndExpand(singleCfg, 3);
        assertTrue(singleRes.valid());
        assertEquals(3, singleRes.combinations().size());
        ParameterCombination c3 = singleRes.combinations().get(2); // wU=0.8 -> remaining 0.2 split 1:2 => 0.0667 / 0.1333
        assertEquals(0.8, c3.urgencyWeight(), 1e-4);
        assertEquals(1.0, c3.urgencyWeight() + c3.agingWeight() + c3.fairnessDebtWeight(), 1e-6);
        assertEquals(2.0, c3.fairnessDebtWeight() / c3.agingWeight(), 1e-2);

        // 3. Reject invalid grid step that doesn't divide 1.0 and reject combination cap overflow
        ParameterSweepConfig badStep = new ParameterSweepConfig(
                "sw-badstep", "Bad Step", "test", "Test", "wk", "WK",
                ParameterSweepType.WEIGHT_GRID, WeightCriterion.URGENCY,
                List.of(0.4), 0.3,
                List.of(1.0), List.of(3), List.of(1.0), 0,
                List.of("FCFS"), "Capability Specificity First",
                "bal", "Balanced", 0.4, 0.3, 0.3,
                180, 5, ExperimentMode.DETERMINISTIC, 1, 42L,
                0.75, 120, 0.0, 0.0, 120);
        assertFalse(validator.validateAndExpand(badStep, 3).valid());

        ParameterSweepConfig huge = new ParameterSweepConfig(
                "sw-huge", "Huge Combined", "test", "Test", "wk", "WK",
                ParameterSweepType.COMBINED, WeightCriterion.URGENCY,
                List.of(0.1, 0.2, 0.3, 0.4, 0.5, 0.6), 0.25,
                List.of(0.5, 1.0, 1.5, 2.0), List.of(1, 2, 3, 4), List.of(0.5, 1.0, 1.5), 0,
                List.of("FCFS"), "Capability Specificity First",
                "bal", "Balanced", 0.4, 0.3, 0.3,
                180, 5, ExperimentMode.DETERMINISTIC, 1, 42L,
                0.75, 120, 0.0, 0.0, 50); // 6*4*4*3 = 288 > 50
        SweepValidationResult capRes = validator.validateAndExpand(huge, 3);
        assertFalse(capRes.valid());
        assertTrue(capRes.errors().getFirst().contains("exceeds configured safety limit"));

        // 4. Reject offlineResourceCount >= min capacity
        ParameterSweepConfig badOffline = new ParameterSweepConfig(
                "sw-off", "Bad Offline", "test", "Test", "wk", "WK",
                ParameterSweepType.RESOURCE_CAPACITY, WeightCriterion.URGENCY,
                List.of(0.4), 0.25,
                List.of(1.0), List.of(2, 3), List.of(1.0), 2,
                List.of("FCFS"), "Capability Specificity First",
                "bal", "Balanced", 0.4, 0.3, 0.3,
                180, 5, ExperimentMode.DETERMINISTIC, 1, 42L,
                0.75, 120, 0.0, 0.0, 120);
        assertFalse(validator.validateAndExpand(badOffline, 3).valid());
    }

    @Test
    void workloadTransformerScalesArrivalDurationAndPreservesAuthenticCapabilities() {
        SimulationWorkload base = sampleWorkload();
        WorkloadTransformer transformer = new WorkloadTransformer();

        // Double arrival load halves arrival offsets; double duration doubles service times; cap=5 clones existing specialized resources
        ParameterCombination expanded = new ParameterCombination(1, "load2x-cap5", 0.5, 0.3, 0.2, 2.0, 5, 1.5, 1);
        SimulationWorkload out = transformer.transform(base, expanded);

        assertEquals(5, out.getResources().size());
        assertEquals(1, out.getOfflineResourceIds().size());
        // No resource gets universal fake wildcard capability; every resource matches one of the baseline capability sets
        List<Set<String>> baseCapSets = base.getResources().stream().map(ServiceResource::getCapabilities).toList();
        for (ServiceResource r : out.getResources()) {
            assertTrue(baseCapSets.contains(r.getCapabilities()));
        }
        // REQ-6 base arrival=100, dur=90 -> load 2.0 => arrival 50, dur 1.5 => 135
        SimulationRequestSpec req6 = out.getRequests().stream()
                .filter(r -> r.requestId().equals("REQ-6")).findFirst().orElseThrow();
        assertEquals(50L, req6.arrivalOffsetSeconds());
        assertEquals(135L, req6.serviceDurationSeconds());

        // Downscaling to cap=2 prioritizes diverse capability coverage (R-CARDIO [GEN,CARDIO] + R-TRAUMA [TRAUMA] or distinct sets)
        ParameterCombination reduced = new ParameterCombination(2, "cap2", 0.5, 0.3, 0.2, 1.0, 2, 1.0, 0);
        SimulationWorkload smaller = transformer.transform(base, reduced);
        assertEquals(2, smaller.getResources().size());
        Set<String> unionCaps = new java.util.HashSet<>();
        smaller.getResources().forEach(r -> unionCaps.addAll(r.getCapabilities()));
        assertTrue(unionCaps.containsAll(Set.of("GEN", "CARDIO", "TRAUMA")));
    }

    @Test
    void stochasticSweepIsSeedReproducibleBuildsHeatmapParetoInsightsAndSupportsCancellation() {
        SimulationWorkload base = sampleWorkload();
        ParameterSweepRunner runner = new ParameterSweepRunner();

        ParameterSweepConfig config = new ParameterSweepConfig(
                "sw-combined",
                "Load vs Capacity Study",
                "healthcare", "Hospital Emergency Triage",
                "wk-p61", "Emergency Multi-Capability Baseline",
                ParameterSweepType.COMBINED, WeightCriterion.URGENCY,
                List.of(0.45), 0.25,
                List.of(0.75, 1.5), List.of(2, 4), List.of(1.0), 0,
                List.of("FCFS", "STATIC_PRIORITY", "AFAS_FAIRQUEUE"),
                "Capability Specificity First",
                "bal", "Balanced",
                0.45, 0.25, 0.30,
                180, 5,
                ExperimentMode.SEEDED_STOCHASTIC,
                3, 987654321L,
                0.75, 120, 0.20, 0.15,
                120);

        ParameterSweepReport report1 = runner.execute(
                config, base, standardPolicies(), new CapabilitySpecificityFirstPolicy(),
                true, new AtomicBoolean(false), null);
        ParameterSweepReport report2 = runner.execute(
                config, base, standardPolicies(), new CapabilitySpecificityFirstPolicy(),
                true, new AtomicBoolean(false), null);

        assertFalse(report1.partialDueToCancellation());
        assertEquals(4, report1.combinationResults().size());
        assertEquals(12, report1.paretoCandidates().size());
        assertFalse(report1.insights().isEmpty());

        // Exact reproducibility across same seed
        for (int i = 0; i < report1.combinationResults().size(); i++) {
            List<PolicyExperimentMetrics> m1 = report1.combinationResults().get(i).experimentReport().policyResults();
            List<PolicyExperimentMetrics> m2 = report2.combinationResults().get(i).experimentReport().policyResults();
            assertEquals(m1.size(), m2.size());
            for (int p = 0; p < m1.size(); p++) {
                assertEquals(
                        m1.get(p).getAverageWaitingSeconds().orElseThrow(),
                        m2.get(p).getAverageWaitingSeconds().orElseThrow(),
                        1e-9);
                assertEquals(3, m1.get(p).getRepetitionResults().size());
            }
        }

        // Heatmap matrix for COMBINED load vs capacity builds 2x2 matrix for AFAS_FAIRQUEUE
        HeatmapMatrixData heatmap = HeatmapMatrixData.build(
                report1, "AFAS_FAIRQUEUE", "Avg Wait (s)", PolicyExperimentMetrics::getAverageWaitingSeconds);
        assertEquals(2, heatmap.xLabels().size());
        assertEquals(2, heatmap.yLabels().size());
        assertNotNull(heatmap.values()[0][0]);

        // At least one non-dominated Pareto candidate exists
        assertTrue(report1.paretoCandidates().stream().anyMatch(ParetoCandidate::paretoEfficient));

        // Mid-sweep cancellation preserves completed combinations cleanly
        AtomicBoolean cancelFlag = new AtomicBoolean(false);
        SweepCancelledException cancelled = assertThrows(SweepCancelledException.class, () ->
                runner.execute(config, base, standardPolicies(), new CapabilitySpecificityFirstPolicy(),
                        true, cancelFlag, progress -> {
                            if (progress.completedCombinations() >= 1) {
                                cancelFlag.set(true);
                            }
                        }));
        assertTrue(cancelled.getPartialReport().partialDueToCancellation());
        assertEquals(1, cancelled.getPartialReport().combinationResults().size());
    }

    @Test
    void paretoAnalyzerHandlesMissingObjectivesAndInsightGeneratorReportsInconclusiveWhenEmpty() {
        ParetoAnalyzer analyzer = new ParetoAnalyzer();
        List<ParetoCandidate> emptyPareto = analyzer.analyze(List.of(), true);
        assertTrue(emptyPareto.isEmpty());

        ParameterSweepConfig minimalCfg = new ParameterSweepConfig(
                "sw-empty", "Empty Insight Test", "test", "Test", "wk", "WK",
                ParameterSweepType.ARRIVAL_LOAD, WeightCriterion.URGENCY,
                List.of(0.4), 0.25,
                List.of(1.0), List.of(2), List.of(1.0), 0,
                List.of("FCFS"), "Capability Specificity First",
                "bal", "Balanced", 0.4, 0.3, 0.3,
                180, 5, ExperimentMode.DETERMINISTIC, 1, 1L,
                0.75, 120, 0.0, 0.0, 10);

        List<String> inconclusive = new ResearchInsightGenerator().generateInsights(minimalCfg, List.of(), List.of());
        assertEquals(1, inconclusive.size());
        assertTrue(inconclusive.getFirst().startsWith("Inconclusive:"));

        // Direct dominates test
        ParetoAnalyzer.RawCandidate a = new ParetoAnalyzer.RawCandidate(1, "c1", "AFAS", "AFAS", 20.0, 40.0, 0, 0.90, 50.0, 0.80);
        ParetoAnalyzer.RawCandidate b = new ParetoAnalyzer.RawCandidate(2, "c2", "FCFS", "FCFS", 35.0, 60.0, 1, 0.75, 45.0, 0.80);
        assertTrue(ParetoAnalyzer.dominates(a, b, true));
        assertFalse(ParetoAnalyzer.dominates(b, a, true));
    }

    @Test
    void storagePersistsRecoversCorruptionAndExportersGenerateValidCsvAndPdf(@TempDir Path tempDir) throws Exception {
        SimulationWorkload base = sampleWorkload();
        ParameterSweepRunner runner = new ParameterSweepRunner();
        ParameterSweepConfig config = new ParameterSweepConfig(
                "sw-persist-01",
                "Weight Sensitivity Study",
                "healthcare", "Hospital Emergency Triage",
                "wk-p61", "Emergency Multi-Capability Baseline",
                ParameterSweepType.WEIGHT_SINGLE_VARIABLE, WeightCriterion.URGENCY,
                List.of(0.20, 0.50, 0.80), 0.25,
                List.of(1.0), List.of(3), List.of(1.0), 0,
                List.of("FCFS", "AFAS_FAIRQUEUE"),
                "Capability Specificity First",
                "bal", "Balanced",
                0.40, 0.30, 0.30,
                180, 5,
                ExperimentMode.DETERMINISTIC,
                1, 101L,
                0.75, 120, 0.0, 0.0,
                120);

        ParameterSweepReport report = runner.execute(
                config, base,
                List.of(new ExperimentRunner.PolicyEntry("FCFS", FcfsPolicy::new),
                        new ExperimentRunner.PolicyEntry("AFAS_FAIRQUEUE", FairQueuePolicy::new)),
                new CapabilitySpecificityFirstPolicy(),
                true, new AtomicBoolean(false), null);

        FairQueueDataStore store = new FairQueueDataStore(tempDir);
        ParameterSweepStorage researchStorage = store.research();
        researchStorage.save(report);

        // Write a malformed JSON file to verify resilience without losing valid sweeps
        Path corrupt = tempDir.resolve("research").resolve("broken.json");
        Files.writeString(corrupt, "{ invalid json", StandardCharsets.UTF_8);

        StorageLoadResult<ParameterSweepReport> loaded = researchStorage.loadAll();
        assertEquals(1, loaded.items().size());
        assertFalse(loaded.recoveryWarnings().isEmpty());
        ParameterSweepReport restored = loaded.items().getFirst();
        assertEquals(report.sweepId(), restored.sweepId());
        assertEquals(report.combinationResults().size(), restored.combinationResults().size());
        assertEquals(report.paretoCandidates().size(), restored.paretoCandidates().size());
        assertEquals(report.insights(), restored.insights());

        // CSV Export verification
        Path csvPath = tempDir.resolve("research-report.csv");
        new ResearchCsvExporter().exportToFile(restored, csvPath);
        String csv = Files.readString(csvPath, StandardCharsets.UTF_8);
        assertTrue(csv.contains("# FairQueue Research Parameter Sweep Report"));
        assertTrue(csv.contains("ParetoEfficient,DominanceSummary"));
        assertTrue(csv.contains("AFAS_FAIRQUEUE"));
        assertTrue(csv.contains("InsightIndex,InsightText"));

        // PDF Export verification (header, EOF, vector bar primitives)
        Path pdfPath = tempDir.resolve("research-report.pdf");
        new ResearchPdfExporter().exportToFile(restored, pdfPath);
        byte[] pdfBytes = Files.readAllBytes(pdfPath);
        String pdfText = new String(pdfBytes, StandardCharsets.ISO_8859_1);
        assertTrue(pdfText.startsWith("%PDF-1.4"));
        assertTrue(pdfText.contains("%%EOF"));
        assertTrue(pdfText.contains("FairQueue Research Parameter Sweep Report"));
        assertTrue(pdfText.contains(" re f")); // vector bar rectangle fill

        // Delete removes file cleanly
        assertTrue(researchStorage.delete(report.sweepId()));
        assertTrue(researchStorage.loadAll().items().isEmpty());
        assertNotEquals(0, pdfBytes.length);
    }
}
