package com.fairqueue.simulation.persistence;

import com.fairqueue.simulation.ExperimentMode;
import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.sweep.ParameterCombination;
import com.fairqueue.simulation.sweep.ParameterSweepCombinationResult;
import com.fairqueue.simulation.sweep.ParameterSweepConfig;
import com.fairqueue.simulation.sweep.ParameterSweepReport;
import com.fairqueue.simulation.sweep.ParameterSweepType;
import com.fairqueue.simulation.sweep.ParetoCandidate;
import com.fairqueue.simulation.sweep.WeightCriterion;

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
 * Local atomic JSON persistence for {@link ParameterSweepReport} research archives under
 * {@code data/research/}.
 */
public final class ParameterSweepStorage {

    private final Path researchDir;

    public ParameterSweepStorage(Path dataRoot) {
        this.researchDir = Objects.requireNonNull(dataRoot, "dataRoot must not be null").resolve("research");
    }

    public void save(ParameterSweepReport report) throws IOException {
        Objects.requireNonNull(report, "report must not be null");
        ParameterSweepConfig cfg = report.config();

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schema", "fairqueue-research-sweep-v1");
        root.put("sweepId", report.sweepId());
        root.put("sweepName", report.sweepName());
        root.put("executedAt", report.executedAt().toString());
        root.put("partialDueToCancellation", report.partialDueToCancellation());
        root.put("insights", report.insights());

        Map<String, Object> cm = new LinkedHashMap<>();
        cm.put("sweepId", cfg.sweepId());
        cm.put("sweepName", cfg.sweepName());
        cm.put("domainId", cfg.domainId());
        cm.put("domainName", cfg.domainName());
        cm.put("scenarioId", cfg.scenarioId());
        cm.put("scenarioName", cfg.scenarioName());
        cm.put("sweepType", cfg.sweepType().name());
        cm.put("primaryWeightCriterion", cfg.primaryWeightCriterion().name());
        cm.put("singleWeightValues", cfg.singleWeightValues());
        cm.put("weightGridStep", cfg.weightGridStep());
        cm.put("arrivalLoadMultipliers", cfg.arrivalLoadMultipliers());
        cm.put("resourceCapacities", cfg.resourceCapacities());
        cm.put("durationMultipliers", cfg.durationMultipliers());
        cm.put("offlineResourceCount", cfg.offlineResourceCount());
        cm.put("policyIds", cfg.policyIds());
        cm.put("resourceSelectionPolicyId", cfg.resourceSelectionPolicyId());
        cm.put("baseWeightProfileId", cfg.baseWeightProfileId());
        cm.put("baseWeightProfileLabel", cfg.baseWeightProfileLabel());
        cm.put("baseWu", cfg.baseWu());
        cm.put("baseWa", cfg.baseWa());
        cm.put("baseWf", cfg.baseWf());
        cm.put("agingSaturationSeconds", cfg.agingSaturationSeconds());
        cm.put("maxDebt", cfg.maxDebt());
        cm.put("mode", cfg.mode().name());
        cm.put("repetitions", cfg.repetitions());
        cm.put("randomSeed", cfg.randomSeed());
        cm.put("urgentThreshold", cfg.urgentThreshold());
        cm.put("starvationThresholdSeconds", cfg.starvationThresholdSeconds());
        cm.put("arrivalVariationRatio", cfg.arrivalVariationRatio());
        cm.put("durationVariationRatio", cfg.durationVariationRatio());
        cm.put("maxCombinations", cfg.maxCombinations());
        root.put("config", cm);

        List<Map<String, Object>> combosList = new ArrayList<>();
        for (ParameterSweepCombinationResult cr : report.combinationResults()) {
            ParameterCombination c = cr.combination();
            Map<String, Object> comboMap = new LinkedHashMap<>();
            comboMap.put("combinationIndex", c.combinationIndex());
            comboMap.put("label", c.label());
            comboMap.put("urgencyWeight", c.urgencyWeight());
            comboMap.put("agingWeight", c.agingWeight());
            comboMap.put("fairnessDebtWeight", c.fairnessDebtWeight());
            comboMap.put("arrivalLoadMultiplier", c.arrivalLoadMultiplier());
            comboMap.put("resourceCount", c.resourceCount());
            comboMap.put("durationMultiplier", c.durationMultiplier());
            comboMap.put("offlineResourceCount", c.offlineResourceCount());

            Map<String, Object> wrapper = new LinkedHashMap<>();
            wrapper.put("combination", comboMap);
            wrapper.put("experimentReport", ExperimentStorage.toJsonMap(cr.experimentReport()));
            combosList.add(wrapper);
        }
        root.put("combinationResults", combosList);

        List<Map<String, Object>> paretoList = new ArrayList<>();
        for (ParetoCandidate pc : report.paretoCandidates()) {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("combinationIndex", pc.combinationIndex());
            pm.put("combinationLabel", pc.combinationLabel());
            pm.put("policyId", pc.policyId());
            pm.put("policyName", pc.policyName());
            pm.put("averageWaitingSeconds", pc.averageWaitingSeconds());
            pm.put("p95WaitingSeconds", pc.p95WaitingSeconds());
            pm.put("starvationCount", pc.starvationCount());
            pm.put("jainsFairnessIndex", pc.jainsFairnessIndex());
            pm.put("throughputPerHour", pc.throughputPerHour());
            pm.put("availableUtilizationRatio", pc.availableUtilizationRatio());
            pm.put("paretoEfficient", pc.paretoEfficient());
            pm.put("dominanceSummary", pc.dominanceSummary());
            paretoList.add(pm);
        }
        root.put("paretoCandidates", paretoList);

        AtomicFileStore.writeAtomicUtf8(fileFor(report.sweepId()), JsonCodec.stringify(root));
    }

    public StorageLoadResult<ParameterSweepReport> loadAll() {
        if (!Files.exists(researchDir)) {
            return new StorageLoadResult<>(List.of(), List.of());
        }
        List<ParameterSweepReport> loaded = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        try (Stream<Path> files = Files.list(researchDir)) {
            List<Path> sorted = files
                    .filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList();
            for (Path file : sorted) {
                try {
                    String json = Files.readString(file, StandardCharsets.UTF_8);
                    loaded.add(parseSweepReport(JsonCodec.parseObject(json)));
                } catch (Exception ex) {
                    warnings.add("Skipped corrupted research sweep '" + file.getFileName() + "': " + ex.getMessage());
                }
            }
        } catch (IOException ex) {
            warnings.add("Failed to scan research sweeps directory: " + ex.getMessage());
        }
        return new StorageLoadResult<>(loaded, warnings);
    }

    public boolean delete(String sweepId) throws IOException {
        return Files.deleteIfExists(fileFor(sweepId));
    }

    private Path fileFor(String sweepId) {
        return researchDir.resolve(AtomicFileStore.sanitizeFileStem(sweepId) + ".json");
    }

    @SuppressWarnings("unchecked")
    private static ParameterSweepReport parseSweepReport(Map<String, Object> obj) {
        String sweepId = JsonCodec.requireString(obj, "sweepId");
        String sweepName = JsonCodec.requireString(obj, "sweepName");
        Instant executedAt = Instant.parse(JsonCodec.requireString(obj, "executedAt"));
        boolean partial = JsonCodec.requireBoolean(obj, "partialDueToCancellation");
        List<String> insights = JsonCodec.requireList(obj, "insights").stream().map(String::valueOf).toList();

        Map<String, Object> cm = JsonCodec.optionalObject(obj, "config");
        if (cm == null) {
            throw new IllegalArgumentException("Missing research config object");
        }
        ParameterSweepConfig config = new ParameterSweepConfig(
                JsonCodec.requireString(cm, "sweepId"),
                JsonCodec.requireString(cm, "sweepName"),
                JsonCodec.requireString(cm, "domainId"),
                JsonCodec.requireString(cm, "domainName"),
                JsonCodec.requireString(cm, "scenarioId"),
                JsonCodec.requireString(cm, "scenarioName"),
                ParameterSweepType.valueOf(JsonCodec.requireString(cm, "sweepType")),
                WeightCriterion.valueOf(JsonCodec.requireString(cm, "primaryWeightCriterion")),
                parseDoubleList(JsonCodec.requireList(cm, "singleWeightValues")),
                JsonCodec.requireDouble(cm, "weightGridStep"),
                parseDoubleList(JsonCodec.requireList(cm, "arrivalLoadMultipliers")),
                parseIntList(JsonCodec.requireList(cm, "resourceCapacities")),
                parseDoubleList(JsonCodec.requireList(cm, "durationMultipliers")),
                JsonCodec.requireInt(cm, "offlineResourceCount"),
                JsonCodec.requireList(cm, "policyIds").stream().map(String::valueOf).toList(),
                JsonCodec.requireString(cm, "resourceSelectionPolicyId"),
                JsonCodec.requireString(cm, "baseWeightProfileId"),
                JsonCodec.requireString(cm, "baseWeightProfileLabel"),
                JsonCodec.requireDouble(cm, "baseWu"),
                JsonCodec.requireDouble(cm, "baseWa"),
                JsonCodec.requireDouble(cm, "baseWf"),
                JsonCodec.requireLong(cm, "agingSaturationSeconds"),
                JsonCodec.requireInt(cm, "maxDebt"),
                ExperimentMode.valueOf(JsonCodec.requireString(cm, "mode")),
                JsonCodec.requireInt(cm, "repetitions"),
                JsonCodec.requireLong(cm, "randomSeed"),
                JsonCodec.requireDouble(cm, "urgentThreshold"),
                JsonCodec.requireLong(cm, "starvationThresholdSeconds"),
                JsonCodec.requireDouble(cm, "arrivalVariationRatio"),
                JsonCodec.requireDouble(cm, "durationVariationRatio"),
                JsonCodec.requireInt(cm, "maxCombinations"));

        List<ParameterSweepCombinationResult> comboResults = new ArrayList<>();
        for (Object item : JsonCodec.requireList(obj, "combinationResults")) {
            Map<String, Object> wrapper = (Map<String, Object>) item;
            Map<String, Object> cMap = JsonCodec.optionalObject(wrapper, "combination");
            Map<String, Object> erMap = JsonCodec.optionalObject(wrapper, "experimentReport");
            ParameterCombination combo = new ParameterCombination(
                    JsonCodec.requireInt(cMap, "combinationIndex"),
                    JsonCodec.requireString(cMap, "label"),
                    JsonCodec.requireDouble(cMap, "urgencyWeight"),
                    JsonCodec.requireDouble(cMap, "agingWeight"),
                    JsonCodec.requireDouble(cMap, "fairnessDebtWeight"),
                    JsonCodec.requireDouble(cMap, "arrivalLoadMultiplier"),
                    JsonCodec.requireInt(cMap, "resourceCount"),
                    JsonCodec.requireDouble(cMap, "durationMultiplier"),
                    JsonCodec.requireInt(cMap, "offlineResourceCount"));
            ExperimentReport expReport = ExperimentStorage.parseReport(erMap);
            comboResults.add(new ParameterSweepCombinationResult(combo, expReport));
        }

        List<ParetoCandidate> pareto = new ArrayList<>();
        for (Object item : JsonCodec.requireList(obj, "paretoCandidates")) {
            Map<String, Object> pm = (Map<String, Object>) item;
            pareto.add(new ParetoCandidate(
                    JsonCodec.requireInt(pm, "combinationIndex"),
                    JsonCodec.requireString(pm, "combinationLabel"),
                    JsonCodec.requireString(pm, "policyId"),
                    JsonCodec.requireString(pm, "policyName"),
                    optDouble(pm, "averageWaitingSeconds"),
                    optDouble(pm, "p95WaitingSeconds"),
                    JsonCodec.requireInt(pm, "starvationCount"),
                    optDouble(pm, "jainsFairnessIndex"),
                    optDouble(pm, "throughputPerHour"),
                    optDouble(pm, "availableUtilizationRatio"),
                    JsonCodec.requireBoolean(pm, "paretoEfficient"),
                    JsonCodec.requireString(pm, "dominanceSummary")));
        }

        return new ParameterSweepReport(
                sweepId, sweepName, executedAt, config, partial, comboResults, pareto, insights);
    }

    private static List<Double> parseDoubleList(List<Object> raw) {
        return raw.stream().map(v -> ((Number) v).doubleValue()).toList();
    }

    private static List<Integer> parseIntList(List<Object> raw) {
        return raw.stream().map(v -> ((Number) v).intValue()).toList();
    }

    private static Double optDouble(Map<String, Object> map, String key) {
        Object v = map.get(key);
        return (v instanceof Number n) ? n.doubleValue() : null;
    }
}
