package com.fairqueue.simulation.persistence;

import com.fairqueue.simulation.ExperimentConfig;
import com.fairqueue.simulation.ExperimentMode;
import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.MetricAggregateStats;
import com.fairqueue.simulation.PolicyAggregateMetrics;
import com.fairqueue.simulation.PolicyExperimentMetrics;
import com.fairqueue.simulation.PolicyRepetitionMetrics;
import com.fairqueue.simulation.ResourceAnalytics;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Local JSON persistence for {@link ExperimentReport} records under {@code data/experiments/}.
 *
 * <p>Supports backward-compatible loading of both {@code fairqueue-experiment-v1} and
 * {@code fairqueue-experiment-v2} schemas, safely defaulting unavailable optional metrics.
 */
public final class ExperimentStorage {

    private final Path experimentsDir;

    public ExperimentStorage(Path dataRoot) {
        this.experimentsDir = Objects.requireNonNull(dataRoot, "dataRoot must not be null").resolve("experiments");
    }

    public void save(ExperimentReport report) throws IOException {
        Objects.requireNonNull(report, "report must not be null");
        AtomicFileStore.writeAtomicUtf8(fileFor(report.experimentId()), JsonCodec.stringify(toJsonMap(report)));
    }

    public static Map<String, Object> toJsonMap(ExperimentReport report) {
        Objects.requireNonNull(report, "report must not be null");
        ExperimentConfig cfg = report.config();

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schema", "fairqueue-experiment-v2");
        root.put("experimentId", report.experimentId());
        root.put("experimentName", report.experimentName());
        root.put("executedAt", report.executedAt().toString());
        root.put("workloadSummary", report.workloadSummary());
        root.put("percentileMethodology", report.percentileMethodology());
        root.put("jainsFairnessDefinition", report.jainsFairnessDefinition());
        root.put("observations", report.observations());

        Map<String, Object> cfgMap = new LinkedHashMap<>();
        cfgMap.put("experimentId", cfg.experimentId());
        cfgMap.put("experimentName", cfg.experimentName());
        cfgMap.put("domainId", cfg.domainId());
        cfgMap.put("domainName", cfg.domainName());
        cfgMap.put("scenarioId", cfg.scenarioId());
        cfgMap.put("scenarioName", cfg.scenarioName());
        cfgMap.put("policyIds", cfg.policyIds());
        cfgMap.put("resourceSelectionPolicyId", cfg.resourceSelectionPolicyId());
        cfgMap.put("weightProfileId", cfg.weightProfileId());
        cfgMap.put("weightProfileLabel", cfg.weightProfileLabel());
        cfgMap.put("urgencyWeight", cfg.urgencyWeight());
        cfgMap.put("agingWeight", cfg.agingWeight());
        cfgMap.put("fairnessDebtWeight", cfg.fairnessDebtWeight());
        cfgMap.put("agingSaturationSeconds", cfg.agingSaturationSeconds());
        cfgMap.put("maxDebt", cfg.maxDebt());
        cfgMap.put("repetitions", cfg.repetitions());
        cfgMap.put("randomSeed", cfg.randomSeed());
        cfgMap.put("mode", cfg.mode().name());
        cfgMap.put("urgentThreshold", cfg.urgentThreshold());
        cfgMap.put("starvationThresholdSeconds", cfg.starvationThresholdSeconds());
        cfgMap.put("arrivalVariationRatio", cfg.arrivalVariationRatio());
        cfgMap.put("durationVariationRatio", cfg.durationVariationRatio());
        root.put("config", cfgMap);

        List<Map<String, Object>> resultsList = new ArrayList<>();
        for (PolicyExperimentMetrics m : report.policyResults()) {
            Map<String, Object> mm = new LinkedHashMap<>();
            mm.put("policyId", m.getPolicyId());
            mm.put("policyName", m.getPolicyName());
            mm.put("weightSummary", m.getWeightSummary());
            mm.put("totalRequests", m.getTotalRequests());
            mm.put("completedRequests", m.getCompletedRequests());
            mm.put("waitingRequests", m.getWaitingRequests());
            mm.put("averageWaitingSeconds", m.getAverageWaitingSeconds().orElse(null));
            mm.put("medianWaitingSeconds", m.getMedianWaitingSeconds().orElse(null));
            mm.put("p95WaitingSeconds", m.getP95WaitingSeconds().orElse(null));
            mm.put("maxWaitingSeconds", m.getMaxWaitingSeconds().orElse(null));
            mm.put("averageTurnaroundSeconds", m.getAverageTurnaroundSeconds().orElse(null));
            mm.put("throughputPerHour", m.getThroughputPerHour().orElse(null));
            mm.put("resourceUtilizationRatio", m.getResourceUtilizationRatio().orElse(null));
            mm.put("availableCapacityUtilizationRatio", m.getAvailableCapacityUtilizationRatio().orElse(null));
            mm.put("urgentResponseTimeSeconds", m.getUrgentResponseTimeSeconds().orElse(null));
            mm.put("urgentRequestCount", m.getUrgentRequestCount());
            mm.put("assignedUrgentCount", m.getAssignedUrgentCount());
            mm.put("starvationCount", m.getStarvationCount());
            mm.put("jainsFairnessIndex", m.getJainsFairnessIndex().orElse(null));
            mm.put("simulationSpanSeconds", m.getSimulationSpanSeconds());
            mm.put("totalBypasses", m.getTotalBypasses());
            mm.put("totalDebtAccrued", m.getTotalDebtAccrued());
            mm.put("averageFairnessDebt", m.getAverageFairnessDebt());
            mm.put("maxFairnessDebt", m.getMaxFairnessDebt());
            mm.put("fairnessDebtDistribution", m.getFairnessDebtDistribution());
            mm.put("waitingTimeDistribution", m.getWaitingTimeDistribution());
            mm.put("allocationDistributionByCategory", m.getAllocationDistributionByCategory());
            mm.put("compatibilityFailureCount", m.getCompatibilityFailureCount());

            List<Map<String, Object>> resList = new ArrayList<>();
            for (ResourceAnalytics ra : m.getResourceAnalytics()) {
                Map<String, Object> rm = new LinkedHashMap<>();
                rm.put("resourceId", ra.resourceId());
                rm.put("displayName", ra.displayName());
                rm.put("busyMillis", ra.busyMillis());
                rm.put("idleMillis", ra.idleMillis());
                rm.put("utilizationRatio", ra.utilizationRatio());
                rm.put("allocationCount", ra.allocationCount());
                resList.add(rm);
            }
            mm.put("resourceAnalytics", resList);

            List<Map<String, Object>> repList = new ArrayList<>();
            for (PolicyRepetitionMetrics rep : m.getRepetitionResults()) {
                repList.add(serializeRepetition(rep));
            }
            mm.put("repetitionResults", repList);
            mm.put("aggregateMetrics", m.getAggregateMetrics().map(ExperimentStorage::serializeAggregate).orElse(null));

            resultsList.add(mm);
        }
        root.put("policyResults", resultsList);
        return root;
    }

    public StorageLoadResult<ExperimentReport> loadAll() {
        if (!Files.exists(experimentsDir)) {
            return new StorageLoadResult<>(List.of(), List.of());
        }
        List<ExperimentReport> loaded = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        try (Stream<Path> files = Files.list(experimentsDir)) {
            List<Path> sorted = files
                    .filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList();
            for (Path file : sorted) {
                try {
                    String json = Files.readString(file, StandardCharsets.UTF_8);
                    loaded.add(parseReport(JsonCodec.parseObject(json)));
                } catch (Exception ex) {
                    warnings.add("Skipped corrupted experiment '" + file.getFileName() + "': " + ex.getMessage());
                }
            }
        } catch (IOException ex) {
            warnings.add("Failed to scan experiments directory: " + ex.getMessage());
        }
        return new StorageLoadResult<>(loaded, warnings);
    }

    public boolean delete(String experimentId) throws IOException {
        return Files.deleteIfExists(fileFor(experimentId));
    }

    private Path fileFor(String experimentId) {
        return experimentsDir.resolve(AtomicFileStore.sanitizeFileStem(experimentId) + ".json");
    }

    private static Map<String, Object> serializeRepetition(PolicyRepetitionMetrics r) {
        Map<String, Object> rm = new LinkedHashMap<>();
        rm.put("repetitionIndex", r.repetitionIndex());
        rm.put("repetitionSeed", r.repetitionSeed());
        rm.put("totalRequests", r.totalRequests());
        rm.put("completedRequests", r.completedRequests());
        rm.put("waitingRequests", r.waitingRequests());
        rm.put("averageWaitingSeconds", r.averageWaitingSeconds());
        rm.put("medianWaitingSeconds", r.medianWaitingSeconds());
        rm.put("p95WaitingSeconds", r.p95WaitingSeconds());
        rm.put("maxWaitingSeconds", r.maxWaitingSeconds());
        rm.put("averageTurnaroundSeconds", r.averageTurnaroundSeconds());
        rm.put("throughputPerHour", r.throughputPerHour());
        rm.put("resourceUtilizationRatio", r.resourceUtilizationRatio());
        rm.put("availableCapacityUtilizationRatio", r.availableCapacityUtilizationRatio());
        rm.put("urgentResponseTimeSeconds", r.urgentResponseTimeSeconds());
        rm.put("urgentRequestCount", r.urgentRequestCount());
        rm.put("assignedUrgentCount", r.assignedUrgentCount());
        rm.put("starvationCount", r.starvationCount());
        rm.put("jainsFairnessIndex", r.jainsFairnessIndex());
        rm.put("simulationSpanSeconds", r.simulationSpanSeconds());
        rm.put("totalBypasses", r.totalBypasses());
        rm.put("totalDebtAccrued", r.totalDebtAccrued());
        rm.put("averageFairnessDebt", r.averageFairnessDebt());
        rm.put("maxFairnessDebt", r.maxFairnessDebt());
        rm.put("compatibilityFailureCount", r.compatibilityFailureCount());
        return rm;
    }

    private static Map<String, Object> serializeAggregate(PolicyAggregateMetrics a) {
        Map<String, Object> am = new LinkedHashMap<>();
        am.put("averageWaitingSeconds", serializeStat(a.averageWaitingSeconds()));
        am.put("medianWaitingSeconds", serializeStat(a.medianWaitingSeconds()));
        am.put("p95WaitingSeconds", serializeStat(a.p95WaitingSeconds()));
        am.put("maxWaitingSeconds", serializeStat(a.maxWaitingSeconds()));
        am.put("averageTurnaroundSeconds", serializeStat(a.averageTurnaroundSeconds()));
        am.put("throughputPerHour", serializeStat(a.throughputPerHour()));
        am.put("resourceUtilizationRatio", serializeStat(a.resourceUtilizationRatio()));
        am.put("availableCapacityUtilizationRatio", serializeStat(a.availableCapacityUtilizationRatio()));
        am.put("urgentResponseTimeSeconds", serializeStat(a.urgentResponseTimeSeconds()));
        am.put("starvationCount", serializeStat(a.starvationCount()));
        am.put("jainsFairnessIndex", serializeStat(a.jainsFairnessIndex()));
        am.put("totalBypasses", serializeStat(a.totalBypasses()));
        am.put("totalDebtAccrued", serializeStat(a.totalDebtAccrued()));
        return am;
    }

    private static Map<String, Object> serializeStat(MetricAggregateStats s) {
        if (s == null) {
            return null;
        }
        Map<String, Object> sm = new LinkedHashMap<>();
        sm.put("mean", s.mean());
        sm.put("min", s.min());
        sm.put("max", s.max());
        sm.put("stdDev", s.stdDev());
        sm.put("sampleCount", s.sampleCount());
        return sm;
    }

    @SuppressWarnings("unchecked")
    public static ExperimentReport parseReport(Map<String, Object> obj) {
        String id = JsonCodec.requireString(obj, "experimentId");
        String name = JsonCodec.requireString(obj, "experimentName");
        Instant executedAt = Instant.parse(JsonCodec.requireString(obj, "executedAt"));
        String summary = JsonCodec.optionalString(obj, "workloadSummary");
        String percentileMethod = JsonCodec.optionalString(obj, "percentileMethodology");
        String jainsDef = JsonCodec.optionalString(obj, "jainsFairnessDefinition");

        List<String> observations = JsonCodec.requireList(obj, "observations").stream()
                .map(String::valueOf)
                .toList();

        Map<String, Object> cm = JsonCodec.optionalObject(obj, "config");
        if (cm == null) {
            throw new IllegalArgumentException("Missing config object");
        }
        List<String> policyIds = JsonCodec.requireList(cm, "policyIds").stream()
                .map(String::valueOf)
                .toList();

        String rawMode = JsonCodec.optionalString(cm, "mode");
        ExperimentMode mode = rawMode == null ? ExperimentMode.DETERMINISTIC : ExperimentMode.valueOf(rawMode);
        Double optUrgent = optionalDouble(cm, "urgentThreshold");
        Long optStarv = optionalLong(cm, "starvationThresholdSeconds");
        Double optArrVar = optionalDouble(cm, "arrivalVariationRatio");
        Double optDurVar = optionalDouble(cm, "durationVariationRatio");

        ExperimentConfig config = new ExperimentConfig(
                JsonCodec.requireString(cm, "experimentId"),
                JsonCodec.requireString(cm, "experimentName"),
                JsonCodec.requireString(cm, "domainId"),
                JsonCodec.requireString(cm, "domainName"),
                JsonCodec.requireString(cm, "scenarioId"),
                JsonCodec.requireString(cm, "scenarioName"),
                policyIds,
                JsonCodec.requireString(cm, "resourceSelectionPolicyId"),
                JsonCodec.requireString(cm, "weightProfileId"),
                JsonCodec.requireString(cm, "weightProfileLabel"),
                JsonCodec.requireDouble(cm, "urgencyWeight"),
                JsonCodec.requireDouble(cm, "agingWeight"),
                JsonCodec.requireDouble(cm, "fairnessDebtWeight"),
                JsonCodec.requireLong(cm, "agingSaturationSeconds"),
                JsonCodec.requireInt(cm, "maxDebt"),
                JsonCodec.requireInt(cm, "repetitions"),
                JsonCodec.requireLong(cm, "randomSeed"),
                mode,
                optUrgent != null ? optUrgent : ExperimentConfig.DEFAULT_URGENT_THRESHOLD,
                optStarv != null ? optStarv : ExperimentConfig.DEFAULT_STARVATION_THRESHOLD_SECONDS,
                optArrVar != null ? optArrVar : 0.0,
                optDurVar != null ? optDurVar : 0.0);

        List<PolicyExperimentMetrics> metrics = new ArrayList<>();
        for (Object item : JsonCodec.requireList(obj, "policyResults")) {
            Map<String, Object> mm = (Map<String, Object>) item;

            Map<String, Integer> debtDist = parseIntMap(JsonCodec.optionalObject(mm, "fairnessDebtDistribution"));
            Map<String, Integer> waitDist = parseIntMap(JsonCodec.optionalObject(mm, "waitingTimeDistribution"));
            Map<String, Long> catDist = parseLongMap(JsonCodec.optionalObject(mm, "allocationDistributionByCategory"));

            List<ResourceAnalytics> resAnalytics = new ArrayList<>();
            for (Object rItem : JsonCodec.requireList(mm, "resourceAnalytics")) {
                Map<String, Object> rm = (Map<String, Object>) rItem;
                resAnalytics.add(new ResourceAnalytics(
                        JsonCodec.requireString(rm, "resourceId"),
                        JsonCodec.requireString(rm, "displayName"),
                        JsonCodec.requireLong(rm, "busyMillis"),
                        JsonCodec.requireLong(rm, "idleMillis"),
                        optionalDouble(rm, "utilizationRatio"),
                        JsonCodec.requireLong(rm, "allocationCount")));
            }

            List<PolicyRepetitionMetrics> repMetrics = new ArrayList<>();
            Object rawReps = mm.get("repetitionResults");
            if (rawReps instanceof List<?> rawRepList) {
                for (Object repItem : rawRepList) {
                    repMetrics.add(parseRepetition((Map<String, Object>) repItem));
                }
            }
            PolicyAggregateMetrics aggregateMetrics = parseAggregate(JsonCodec.optionalObject(mm, "aggregateMetrics"));

            metrics.add(new PolicyExperimentMetrics(
                    JsonCodec.requireString(mm, "policyId"),
                    JsonCodec.requireString(mm, "policyName"),
                    JsonCodec.requireString(mm, "weightSummary"),
                    JsonCodec.requireInt(mm, "totalRequests"),
                    JsonCodec.requireInt(mm, "completedRequests"),
                    JsonCodec.requireInt(mm, "waitingRequests"),
                    optionalDouble(mm, "averageWaitingSeconds"),
                    optionalDouble(mm, "medianWaitingSeconds"),
                    optionalDouble(mm, "p95WaitingSeconds"),
                    optionalDouble(mm, "maxWaitingSeconds"),
                    optionalDouble(mm, "averageTurnaroundSeconds"),
                    optionalDouble(mm, "throughputPerHour"),
                    optionalDouble(mm, "resourceUtilizationRatio"),
                    optionalDouble(mm, "availableCapacityUtilizationRatio"),
                    optionalDouble(mm, "urgentResponseTimeSeconds"),
                    optionalInt(mm, "urgentRequestCount", 0),
                    optionalInt(mm, "assignedUrgentCount", 0),
                    optionalInt(mm, "starvationCount", 0),
                    optionalDouble(mm, "jainsFairnessIndex"),
                    JsonCodec.requireLong(mm, "simulationSpanSeconds"),
                    JsonCodec.requireLong(mm, "totalBypasses"),
                    JsonCodec.requireLong(mm, "totalDebtAccrued"),
                    JsonCodec.requireDouble(mm, "averageFairnessDebt"),
                    JsonCodec.requireInt(mm, "maxFairnessDebt"),
                    debtDist,
                    waitDist,
                    catDist,
                    resAnalytics,
                    JsonCodec.requireInt(mm, "compatibilityFailureCount"),
                    repMetrics,
                    aggregateMetrics));
        }

        return new ExperimentReport(
                id, name, executedAt, config, summary, metrics, observations, percentileMethod, jainsDef);
    }

    private static PolicyRepetitionMetrics parseRepetition(Map<String, Object> rm) {
        return new PolicyRepetitionMetrics(
                JsonCodec.requireInt(rm, "repetitionIndex"),
                JsonCodec.requireLong(rm, "repetitionSeed"),
                JsonCodec.requireInt(rm, "totalRequests"),
                JsonCodec.requireInt(rm, "completedRequests"),
                JsonCodec.requireInt(rm, "waitingRequests"),
                optionalDouble(rm, "averageWaitingSeconds"),
                optionalDouble(rm, "medianWaitingSeconds"),
                optionalDouble(rm, "p95WaitingSeconds"),
                optionalDouble(rm, "maxWaitingSeconds"),
                optionalDouble(rm, "averageTurnaroundSeconds"),
                optionalDouble(rm, "throughputPerHour"),
                optionalDouble(rm, "resourceUtilizationRatio"),
                optionalDouble(rm, "availableCapacityUtilizationRatio"),
                optionalDouble(rm, "urgentResponseTimeSeconds"),
                optionalInt(rm, "urgentRequestCount", 0),
                optionalInt(rm, "assignedUrgentCount", 0),
                optionalInt(rm, "starvationCount", 0),
                optionalDouble(rm, "jainsFairnessIndex"),
                JsonCodec.requireLong(rm, "simulationSpanSeconds"),
                JsonCodec.requireLong(rm, "totalBypasses"),
                JsonCodec.requireLong(rm, "totalDebtAccrued"),
                JsonCodec.requireDouble(rm, "averageFairnessDebt"),
                JsonCodec.requireInt(rm, "maxFairnessDebt"),
                JsonCodec.requireInt(rm, "compatibilityFailureCount"));
    }

    private static PolicyAggregateMetrics parseAggregate(Map<String, Object> am) {
        if (am == null) {
            return null;
        }
        return new PolicyAggregateMetrics(
                parseStat(JsonCodec.optionalObject(am, "averageWaitingSeconds")),
                parseStat(JsonCodec.optionalObject(am, "medianWaitingSeconds")),
                parseStat(JsonCodec.optionalObject(am, "p95WaitingSeconds")),
                parseStat(JsonCodec.optionalObject(am, "maxWaitingSeconds")),
                parseStat(JsonCodec.optionalObject(am, "averageTurnaroundSeconds")),
                parseStat(JsonCodec.optionalObject(am, "throughputPerHour")),
                parseStat(JsonCodec.optionalObject(am, "resourceUtilizationRatio")),
                parseStat(JsonCodec.optionalObject(am, "availableCapacityUtilizationRatio")),
                parseStat(JsonCodec.optionalObject(am, "urgentResponseTimeSeconds")),
                parseStat(JsonCodec.optionalObject(am, "starvationCount")),
                parseStat(JsonCodec.optionalObject(am, "jainsFairnessIndex")),
                parseStat(JsonCodec.optionalObject(am, "totalBypasses")),
                parseStat(JsonCodec.optionalObject(am, "totalDebtAccrued")));
    }

    private static MetricAggregateStats parseStat(Map<String, Object> sm) {
        if (sm == null) {
            return null;
        }
        return new MetricAggregateStats(
                JsonCodec.requireDouble(sm, "mean"),
                JsonCodec.requireDouble(sm, "min"),
                JsonCodec.requireDouble(sm, "max"),
                JsonCodec.requireDouble(sm, "stdDev"),
                JsonCodec.requireInt(sm, "sampleCount"));
    }

    private static Double optionalDouble(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) {
            return null;
        }
        if (!(v instanceof Number n)) {
            throw new IllegalArgumentException("Expected numeric or null for '" + key + "'");
        }
        return n.doubleValue();
    }

    private static Long optionalLong(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) {
            return null;
        }
        if (!(v instanceof Number n)) {
            throw new IllegalArgumentException("Expected numeric or null for '" + key + "'");
        }
        return n.longValue();
    }

    private static int optionalInt(Map<String, Object> map, String key, int fallback) {
        Object v = map.get(key);
        if (v == null) {
            return fallback;
        }
        if (!(v instanceof Number n)) {
            throw new IllegalArgumentException("Expected numeric or null for '" + key + "'");
        }
        return n.intValue();
    }

    private static Map<String, Integer> parseIntMap(Map<String, Object> raw) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (raw == null) {
            return out;
        }
        for (Map.Entry<String, Object> e : raw.entrySet()) {
            out.put(e.getKey(), ((Number) e.getValue()).intValue());
        }
        return out;
    }

    private static Map<String, Long> parseLongMap(Map<String, Object> raw) {
        Map<String, Long> out = new LinkedHashMap<>();
        if (raw == null) {
            return out;
        }
        for (Map.Entry<String, Object> e : raw.entrySet()) {
            out.put(e.getKey(), ((Number) e.getValue()).longValue());
        }
        return out;
    }
}
