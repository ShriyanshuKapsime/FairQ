package com.fairqueue.simulation;

import com.fairqueue.core.ahp.WeightPresetCatalog;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.algorithm.FcfsPolicy;
import com.fairqueue.core.algorithm.StaticPriorityPolicy;
import com.fairqueue.core.config.AgingPolicyConfig;
import com.fairqueue.core.config.CapabilitySpecificityFirstPolicy;
import com.fairqueue.core.config.FairnessPolicyConfig;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.model.ServiceResource;
import com.fairqueue.simulation.persistence.FairQueueDataStore;
import com.fairqueue.simulation.report.CsvReportExporter;
import com.fairqueue.simulation.report.PdfReportExporter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests Phase 5.2 metric math (median, nearest-rank p95, urgent response time, starvation threshold,
 * Jain's fairness index), seeded stochastic reproducibility, repetition aggregation, legacy v1 JSON
 * backward compatibility, and extended CSV/PDF exports.
 */
class Phase52MetricsAndReproducibilityTest {

    @Test
    void metricCalculatorsHandleOddEvenEmptyEqualAndUnequalPopulations() {
        assertNull(ExperimentRunner.calculateMedian(List.of()));
        assertEquals(20.0, ExperimentRunner.calculateMedian(List.of(10.0, 20.0, 90.0)), 1e-9);
        assertEquals(30.0, ExperimentRunner.calculateMedian(List.of(10.0, 20.0, 40.0, 90.0)), 1e-9);

        // Nearest-rank 95th percentile: ceil(0.95 * N) index rank - 1
        assertNull(ExperimentRunner.calculateNearestRankPercentile(List.of(), 0.95));
        List<Double> twenty = java.util.stream.IntStream.rangeClosed(1, 20).mapToDouble(i -> i * 10.0).boxed().toList();
        // ceil(0.95 * 20) = 19 -> index 18 -> 190.0
        assertEquals(190.0, ExperimentRunner.calculateNearestRankPercentile(twenty, 0.95), 1e-9);

        // Jain's Fairness Index: x_i = 1/(1 + wait_i)
        assertNull(ExperimentRunner.calculateJainsFairnessIndex(List.of()));
        assertEquals(1.0, ExperimentRunner.calculateJainsFairnessIndex(List.of(0.0, 0.0, 0.0)), 1e-9);
        assertEquals(1.0, ExperimentRunner.calculateJainsFairnessIndex(List.of(30.0, 30.0, 30.0)), 1e-9);

        double jUnequal = ExperimentRunner.calculateJainsFairnessIndex(List.of(0.0, 100.0, 500.0));
        double x1 = 1.0, x2 = 1.0 / 101.0, x3 = 1.0 / 501.0;
        double expectedJ = Math.pow(x1 + x2 + x3, 2) / (3.0 * (x1 * x1 + x2 * x2 + x3 * x3));
        assertEquals(expectedJ, jUnequal, 1e-9);
        assertTrue(jUnequal > 0.0 && jUnequal < 1.0);
    }

    @Test
    void experimentRunnerCapturesStarvationBoundariesUrgentResponseAndEmptyUrgentUnavailable() {
        QueueProfile baseProfile = QueueProfile.builder("m52", "1.0", "Metrics Test")
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofSeconds(120), true))
                .fairnessPolicyConfig(new FairnessPolicyConfig(5, 1, true))
                .build();

        // Single resource R-GEN, plus R-SPEC offline -> REQ-STILL stays WAITING at simulation end.
        SimulationWorkload workload = new SimulationWorkload(
                "w-starve",
                "Starvation & Response Test",
                "Verifies exact thresholds",
                baseProfile,
                List.of(
                        ServiceResource.create("R-GEN", "Gen Desk", Set.of("GEN")),
                        ServiceResource.create("R-SPEC", "Spec Desk", Set.of("SPEC"))
                ),
                List.of(
                        new SimulationRequestSpec("Q-1", "Low Early", "Routine", Set.of("GEN"), 0.20, 0, 100),
                        new SimulationRequestSpec("Q-2", "Urgent", "Urgent", Set.of("GEN"), 0.85, 0, 100),
                        new SimulationRequestSpec("Q-STILL", "Unservable Wait", "Urgent", Set.of("SPEC"), 0.90, 0, 50)
                ),
                Set.of("R-SPEC"));

        ExperimentConfig cfg = new ExperimentConfig(
                "exp-m52", "Threshold Verification", "test", "Test",
                "w-starve", "Starvation Test",
                List.of("STATIC_PRIORITY"), "Capability Specificity First",
                "preset-balanced", "Balanced",
                0.33, 0.33, 0.34, 120, 5, 1, 1L,
                ExperimentMode.DETERMINISTIC,
                0.75, 100L, 0.0, 0.0);

        ExperimentRunner runner = new ExperimentRunner();
        ExperimentReport report = runner.execute(
                cfg, workload,
                List.of(new ExperimentRunner.PolicyEntry("STATIC_PRIORITY", StaticPriorityPolicy::new)),
                new CapabilitySpecificityFirstPolicy(),
                WeightPresetCatalog.balanced(),
                new AtomicBoolean(false),
                null);

        PolicyExperimentMetrics m = report.policyResults().getFirst();
        // Q-2 (Urgent=0.85) runs 0..100 (wait=0s); Q-1 runs 100..200 (wait=100s == starvationThresholdSeconds=100 -> starved);
        // Q-STILL arrives at 0, waits until simEnd=200s (wait=200s >= 100 -> starved!). Total starved = 2.
        assertEquals(2, m.getCompletedRequests());
        assertEquals(1, m.getWaitingRequests());
        assertEquals(2, m.getStarvationCount());
        assertEquals(2, m.getUrgentRequestCount()); // Q-2 + Q-STILL
        assertEquals(1, m.getAssignedUrgentCount()); // Only Q-2 was assigned
        assertEquals(0.0, m.getUrgentResponseTimeSeconds().orElseThrow(), 1e-6);
        // Sorted waits: [0.0, 100.0, 200.0] -> median=100.0, avg=100.0, max=200.0, p95(ceil(2.85)=3 -> idx 2)=200.0
        assertEquals(100.0, m.getAverageWaitingSeconds().orElseThrow(), 1e-6);
        assertEquals(100.0, m.getMedianWaitingSeconds().orElseThrow(), 1e-6);
        assertEquals(200.0, m.getP95WaitingSeconds().orElseThrow(), 1e-6);
        assertEquals(200.0, m.getMaxWaitingSeconds().orElseThrow(), 1e-6);
        assertTrue(m.getJainsFairnessIndex().isPresent());

        // With high urgentThreshold=0.95, 0 requests qualify -> UrgentResponseTimeSeconds must be Optional.empty() (NOT 0.0)
        ExperimentConfig noUrgentCfg = new ExperimentConfig(
                "exp-no-urg", "No Urgent", "test", "Test", "w-starve", "Starvation Test",
                List.of("STATIC_PRIORITY"), "Capability Specificity First",
                "preset-balanced", "Balanced",
                0.33, 0.33, 0.34, 120, 5, 1, 1L,
                ExperimentMode.DETERMINISTIC, 0.95, 300L, 0.0, 0.0);
        ExperimentReport noUrgentRep = runner.execute(
                noUrgentCfg, workload,
                List.of(new ExperimentRunner.PolicyEntry("STATIC_PRIORITY", StaticPriorityPolicy::new)),
                new CapabilitySpecificityFirstPolicy(), WeightPresetCatalog.balanced(),
                new AtomicBoolean(false), null);
        assertTrue(noUrgentRep.policyResults().getFirst().getUrgentResponseTimeSeconds().isEmpty());
        assertEquals(0, noUrgentRep.policyResults().getFirst().getStarvationCount()); // 200 < 300 threshold
    }

    @Test
    void stochasticModeIsSeedReproducibleRetainsRepetitionsAggregatesStatsAndExportsCsvPdf(@TempDir Path tempDir) throws Exception {
        QueueProfile baseProfile = QueueProfile.builder("stoch", "1.0", "Stochastic Test")
                .agingPolicyConfig(new AgingPolicyConfig(Duration.ofSeconds(120), true))
                .fairnessPolicyConfig(new FairnessPolicyConfig(4, 1, true))
                .build();

        SimulationWorkload baseWorkload = new SimulationWorkload(
                "w-stoch", "Stochastic Contention", "Mixed workload", baseProfile,
                List.of(ServiceResource.create("R-1", "Shared Desk", Set.of("GEN"))),
                List.of(
                        new SimulationRequestSpec("Q1", "Routine 1", "Routine", Set.of("GEN"), 0.20, 0, 80),
                        new SimulationRequestSpec("Q2", "Urgent 1", "Urgent", Set.of("GEN"), 0.90, 10, 70),
                        new SimulationRequestSpec("Q3", "Routine 2", "Routine", Set.of("GEN"), 0.25, 20, 90),
                        new SimulationRequestSpec("Q4", "Urgent 2", "Urgent", Set.of("GEN"), 0.85, 35, 85)
                ));

        // Same seed -> identical generated workload; different seed -> different workload
        StochasticWorkloadGenerator gen = new StochasticWorkloadGenerator();
        SimulationWorkload wSeed1A = gen.generate(baseWorkload, 42L, 1, 0.25, 0.25);
        SimulationWorkload wSeed1B = gen.generate(baseWorkload, 42L, 1, 0.25, 0.25);
        SimulationWorkload wSeed2 = gen.generate(baseWorkload, 999L, 1, 0.25, 0.25);
        assertEquals(wSeed1A.getRequests(), wSeed1B.getRequests());
        assertNotEquals(wSeed1A.getRequests(), wSeed2.getRequests());

        ExperimentConfig stochConfig = new ExperimentConfig(
                "exp-stoch-52", "Stochastic Study", "test", "Test",
                "w-stoch", "Stochastic Contention",
                List.of("FCFS", "FAIRQUEUE_AFAS"), "Capability Specificity First",
                "preset-balanced", "Balanced",
                0.34, 0.33, 0.33, 120, 4, 4, 12345L,
                ExperimentMode.SEEDED_STOCHASTIC, 0.75, 120L, 0.25, 0.25);

        List<ExperimentRunner.PolicyEntry> policies = List.of(
                new ExperimentRunner.PolicyEntry("FCFS", FcfsPolicy::new),
                new ExperimentRunner.PolicyEntry("FAIRQUEUE_AFAS", FairQueuePolicy::new));

        ExperimentRunner runner = new ExperimentRunner();
        ExperimentReport run1 = runner.execute(
                stochConfig, baseWorkload, policies, new CapabilitySpecificityFirstPolicy(),
                WeightPresetCatalog.balanced(), new AtomicBoolean(false), null);
        ExperimentReport run2 = runner.execute(
                stochConfig, baseWorkload, policies, new CapabilitySpecificityFirstPolicy(),
                WeightPresetCatalog.balanced(), new AtomicBoolean(false), null);

        // Full repetition retention & manual aggregate math verification
        for (int p = 0; p < policies.size(); p++) {
            PolicyExperimentMetrics m1 = run1.policyResults().get(p);
            PolicyExperimentMetrics m2 = run2.policyResults().get(p);
            assertEquals(4, m1.getRepetitionResults().size());
            assertEquals(m1.getRepetitionResults(), m2.getRepetitionResults());

            // Verify FCFS & AFAS within each repetition shared the exact same repetition seed & total requests
            List<Double> avgWaits = m1.getRepetitionResults().stream()
                    .map(r -> r.getAverageWaitingSeconds().orElseThrow())
                    .toList();
            MetricAggregateStats expectedStats = MetricAggregateStats.fromValues(avgWaits).orElseThrow();
            MetricAggregateStats actualStats = m1.getAggregateMetrics().orElseThrow().getAverageWaitingSeconds().orElseThrow();
            assertEquals(expectedStats.mean(), actualStats.mean(), 1e-9);
            assertEquals(expectedStats.min(), actualStats.min(), 1e-9);
            assertEquals(expectedStats.max(), actualStats.max(), 1e-9);
            assertEquals(expectedStats.stdDev(), actualStats.stdDev(), 1e-9);
        }

        // Persist v2 report & reload
        FairQueueDataStore store = new FairQueueDataStore(tempDir);
        store.experiments().save(run1);
        List<ExperimentReport> reloaded = store.experiments().loadAll().items();
        assertEquals(1, reloaded.size());
        assertEquals(ExperimentMode.SEEDED_STOCHASTIC, reloaded.getFirst().config().mode());
        assertEquals(4, reloaded.getFirst().policyResults().getFirst().getRepetitionResults().size());
        assertNotNull(reloaded.getFirst().policyResults().getFirst().getAggregateMetrics().orElse(null));

        // Backward-compatibility: load legacy fairqueue-experiment-v1 JSON without Phase 5.2 fields
        String legacyV1Json = """
                {
                  "schema": "fairqueue-experiment-v1",
                  "experimentId": "exp-legacy-v1",
                  "experimentName": "Legacy V1 Report",
                  "executedAt": "2026-01-01T10:00:00Z",
                  "workloadSummary": "Legacy run",
                  "observations": ["Legacy obs"],
                  "config": {
                    "experimentId": "exp-legacy-v1",
                    "experimentName": "Legacy V1 Report",
                    "domainId": "test",
                    "domainName": "Test",
                    "scenarioId": "s1",
                    "scenarioName": "S1",
                    "policyIds": ["FCFS"],
                    "resourceSelectionPolicyId": "Capability Specificity First",
                    "weightProfileId": "preset-balanced",
                    "weightProfileLabel": "Balanced",
                    "urgencyWeight": 0.5,
                    "agingWeight": 0.3,
                    "fairnessDebtWeight": 0.2,
                    "agingSaturationSeconds": 120,
                    "maxDebt": 10,
                    "repetitions": 1,
                    "randomSeed": 42
                  },
                  "policyResults": [
                    {
                      "policyId": "FCFS",
                      "policyName": "FCFS",
                      "weightSummary": "wU=0.50",
                      "totalRequests": 4,
                      "completedRequests": 4,
                      "waitingRequests": 0,
                      "averageWaitingSeconds": 12.5,
                      "maxWaitingSeconds": 25.0,
                      "averageTurnaroundSeconds": 70.0,
                      "throughputPerHour": 20.0,
                      "resourceUtilizationRatio": 0.80,
                      "simulationSpanSeconds": 180,
                      "totalBypasses": 0,
                      "totalDebtAccrued": 0,
                      "averageFairnessDebt": 0.0,
                      "maxFairnessDebt": 0,
                      "fairnessDebtDistribution": {"0": 4},
                      "waitingTimeDistribution": {"0-60s": 4},
                      "allocationDistributionByCategory": {"Routine": 4},
                      "compatibilityFailureCount": 0,
                      "resourceAnalytics": []
                    }
                  ]
                }
                """;
        Files.writeString(tempDir.resolve("experiments").resolve("exp-legacy-v1.json"), legacyV1Json);
        List<ExperimentReport> both = store.experiments().loadAll().items();
        ExperimentReport loadedLegacy = both.stream()
                .filter(r -> r.experimentId().equals("exp-legacy-v1"))
                .findFirst()
                .orElseThrow();
        assertEquals(ExperimentMode.DETERMINISTIC, loadedLegacy.config().mode());
        assertEquals(0.75, loadedLegacy.config().urgentThreshold(), 1e-9);
        assertEquals(300L, loadedLegacy.config().starvationThresholdSeconds());
        assertTrue(loadedLegacy.policyResults().getFirst().getMedianWaitingSeconds().isEmpty());
        assertTrue(loadedLegacy.policyResults().getFirst().getJainsFairnessIndex().isEmpty());

        // Extended CSV & PDF Export parity
        String csv = new CsvReportExporter().toCsv(run1);
        assertTrue(csv.contains("# mode=SEEDED_STOCHASTIC"));
        assertTrue(csv.contains("MedianWaitSeconds,P95WaitSeconds"));
        assertTrue(csv.contains("PolicyId,Metric,Mean,Min,Max,StdDev,SampleCount"));
        assertTrue(csv.contains("PolicyId,RepetitionIndex,RepetitionSeed"));
        assertTrue(csv.contains("WAITING_TIME"));
        assertTrue(csv.contains("FAIRNESS_DEBT"));
        assertTrue(csv.contains("ObservationIndex,ObservationText"));

        byte[] pdf = new PdfReportExporter().toPdfBytes(run1);
        String pdfText = new String(pdf, StandardCharsets.ISO_8859_1);
        assertTrue(pdfText.startsWith("%PDF-1.4") && pdfText.contains("%%EOF"));
        assertTrue(pdfText.contains("Per-Repetition Breakdown"));
        assertTrue(pdfText.contains("Nearest-rank"));
    }
}
