package com.fairqueue.simulation.sweep;

import com.fairqueue.simulation.PolicyExperimentMetrics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Structured 2D heatmap matrix derived strictly from {@link ParameterSweepCombinationResult} data.
 */
public record HeatmapMatrixData(
        String title,
        String xAxisLabel,
        String yAxisLabel,
        List<String> xLabels,
        List<String> yLabels,
        Double[][] values,
        Integer[][] combinationIndices,
        double minVal,
        double maxVal) {

    public static HeatmapMatrixData build(
            ParameterSweepReport report,
            String policyId,
            String metricName,
            Function<PolicyExperimentMetrics, Optional<Double>> extractor) {
        ParameterSweepConfig cfg = report.config();
        List<ParameterSweepCombinationResult> results = report.combinationResults();
        if (cfg.sweepType() == ParameterSweepType.WEIGHT_GRID) {
            return buildWeightGridHeatmap(results, policyId, metricName, extractor);
        }
        if (cfg.sweepType() == ParameterSweepType.COMBINED && hasMultipleLoadsAndCaps(results)) {
            return buildLoadVsCapacityHeatmap(results, policyId, metricName, extractor);
        }
        return buildCombinationVsPolicyHeatmap(results, metricName, extractor);
    }

    private static boolean hasMultipleLoadsAndCaps(List<ParameterSweepCombinationResult> results) {
        long loads = results.stream().map(r -> r.combination().arrivalLoadMultiplier()).distinct().count();
        long caps = results.stream().map(r -> r.combination().resourceCount()).distinct().count();
        return loads > 1 && caps > 1;
    }

    private static HeatmapMatrixData buildWeightGridHeatmap(
            List<ParameterSweepCombinationResult> results,
            String policyId,
            String metricName,
            Function<PolicyExperimentMetrics, Optional<Double>> extractor) {
        Set<Double> uSet = new LinkedHashSet<>();
        Set<Double> fSet = new LinkedHashSet<>();
        Map<String, ParameterSweepCombinationResult> byKey = new LinkedHashMap<>();
        for (ParameterSweepCombinationResult r : results) {
            double u = round2(r.combination().urgencyWeight());
            double f = round2(r.combination().fairnessDebtWeight());
            uSet.add(u);
            fSet.add(f);
            byKey.put(u + "|" + f, r);
        }
        List<Double> uSorted = uSet.stream().sorted().toList();
        List<Double> fSorted = fSet.stream().sorted(Comparator.reverseOrder()).toList();
        List<String> xLabels = uSorted.stream().map(v -> String.format("wU=%.2f", v)).toList();
        List<String> yLabels = fSorted.stream().map(v -> String.format("wF=%.2f", v)).toList();

        Double[][] vals = new Double[fSorted.size()][uSorted.size()];
        Integer[][] combIdx = new Integer[fSorted.size()][uSorted.size()];
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;

        for (int yi = 0; yi < fSorted.size(); yi++) {
            for (int xi = 0; xi < uSorted.size(); xi++) {
                ParameterSweepCombinationResult cr = byKey.get(uSorted.get(xi) + "|" + fSorted.get(yi));
                if (cr != null) {
                    combIdx[yi][xi] = cr.combination().combinationIndex();
                    Optional<Double> mv = findPolicy(cr, policyId).flatMap(extractor);
                    if (mv.isPresent()) {
                        vals[yi][xi] = mv.get();
                        min = Math.min(min, mv.get());
                        max = Math.max(max, mv.get());
                    }
                }
            }
        }
        if (min == Double.POSITIVE_INFINITY) {
            min = 0.0;
            max = 0.0;
        }
        return new HeatmapMatrixData(
                metricName + " (" + policyId + "): Urgency Weight vs Fairness Weight (wA = 1 - wU - wF)",
                "Urgency Weight (wU)",
                "Fairness Weight (wF)",
                xLabels, yLabels, vals, combIdx, min, max);
    }

    private static HeatmapMatrixData buildLoadVsCapacityHeatmap(
            List<ParameterSweepCombinationResult> results,
            String policyId,
            String metricName,
            Function<PolicyExperimentMetrics, Optional<Double>> extractor) {
        List<Double> loads = results.stream().map(r -> r.combination().arrivalLoadMultiplier()).distinct().sorted().toList();
        List<Integer> caps = results.stream().map(r -> r.combination().resourceCount()).distinct().sorted(Comparator.reverseOrder()).toList();

        List<String> xLabels = loads.stream().map(l -> String.format("%.2fx", l)).toList();
        List<String> yLabels = caps.stream().map(c -> c + " res").toList();
        Double[][] vals = new Double[caps.size()][loads.size()];
        Integer[][] combIdx = new Integer[caps.size()][loads.size()];
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;

        for (int yi = 0; yi < caps.size(); yi++) {
            for (int xi = 0; xi < loads.size(); xi++) {
                double targetLoad = loads.get(xi);
                int targetCap = caps.get(yi);
                List<ParameterSweepCombinationResult> matches = results.stream()
                        .filter(r -> Math.abs(r.combination().arrivalLoadMultiplier() - targetLoad) < 1e-6
                                && r.combination().resourceCount() == targetCap)
                        .toList();
                if (!matches.isEmpty()) {
                    combIdx[yi][xi] = matches.getFirst().combination().combinationIndex();
                    List<Double> mvs = new ArrayList<>();
                    for (ParameterSweepCombinationResult cr : matches) {
                        findPolicy(cr, policyId).flatMap(extractor).ifPresent(mvs::add);
                    }
                    if (!mvs.isEmpty()) {
                        double mean = mvs.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
                        vals[yi][xi] = mean;
                        min = Math.min(min, mean);
                        max = Math.max(max, mean);
                    }
                }
            }
        }
        if (min == Double.POSITIVE_INFINITY) {
            min = 0.0;
            max = 0.0;
        }
        return new HeatmapMatrixData(
                metricName + " (" + policyId + "): Arrival Load vs Resource Capacity",
                "Arrival Load Multiplier",
                "Resource Capacity",
                xLabels, yLabels, vals, combIdx, min, max);
    }

    private static HeatmapMatrixData buildCombinationVsPolicyHeatmap(
            List<ParameterSweepCombinationResult> results,
            String metricName,
            Function<PolicyExperimentMetrics, Optional<Double>> extractor) {
        List<String> xLabels = results.stream()
                .map(r -> "#" + r.combination().combinationIndex() + " " + r.combination().label())
                .toList();
        List<String> yLabels = results.isEmpty()
                ? List.of()
                : results.getFirst().experimentReport().policyResults().stream()
                .map(PolicyExperimentMetrics::getPolicyId)
                .toList();

        Double[][] vals = new Double[yLabels.size()][xLabels.size()];
        Integer[][] combIdx = new Integer[yLabels.size()][xLabels.size()];
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;

        for (int yi = 0; yi < yLabels.size(); yi++) {
            String pid = yLabels.get(yi);
            for (int xi = 0; xi < results.size(); xi++) {
                ParameterSweepCombinationResult cr = results.get(xi);
                combIdx[yi][xi] = cr.combination().combinationIndex();
                Optional<Double> mv = findPolicy(cr, pid).flatMap(extractor);
                if (mv.isPresent()) {
                    vals[yi][xi] = mv.get();
                    min = Math.min(min, mv.get());
                    max = Math.max(max, mv.get());
                }
            }
        }
        if (min == Double.POSITIVE_INFINITY) {
            min = 0.0;
            max = 0.0;
        }
        return new HeatmapMatrixData(
                metricName + ": Parameter Combination vs Scheduling Policy",
                "Parameter Combination",
                "Scheduling Policy",
                xLabels, yLabels, vals, combIdx, min, max);
    }

    private static Optional<PolicyExperimentMetrics> findPolicy(
            ParameterSweepCombinationResult cr,
            String policyId) {
        return cr.experimentReport().policyResults().stream()
                .filter(p -> p.getPolicyId().equals(policyId))
                .findFirst();
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
