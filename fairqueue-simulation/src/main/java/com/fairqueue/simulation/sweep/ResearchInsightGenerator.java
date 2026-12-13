package com.fairqueue.simulation.sweep;

import com.fairqueue.simulation.PolicyExperimentMetrics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Deterministic, rule-based research insight generator computing factual statements directly
 * from completed {@link ParameterSweepCombinationResult} and {@link ParetoCandidate} metrics.
 */
public final class ResearchInsightGenerator {

    public List<String> generateInsights(
            ParameterSweepConfig config,
            List<ParameterSweepCombinationResult> results,
            List<ParetoCandidate> paretoCandidates) {
        if (results == null || results.isEmpty()) {
            return List.of("Inconclusive: no parameter combinations completed.");
        }
        List<String> insights = new ArrayList<>();

        switch (config.sweepType()) {
            case ARRIVAL_LOAD, COMBINED -> addArrivalLoadInsight(results, insights);
            case RESOURCE_CAPACITY -> addResourceCapacityInsight(results, insights);
            case SERVICE_DURATION -> addDurationInsight(results, insights);
            case WEIGHT_SINGLE_VARIABLE, WEIGHT_GRID -> addWeightSensitivityInsight(results, insights);
        }

        if (config.sweepType() == ParameterSweepType.COMBINED) {
            addResourceCapacityInsight(results, insights);
            addWeightSensitivityInsight(results, insights);
        }

        addPolicyTradeoffInsight(results, insights);
        addParetoInsight(paretoCandidates, insights);

        if (insights.isEmpty()) {
            insights.add("Inconclusive: insufficient completed observations or invariant outcomes across tested configurations.");
        }
        return List.copyOf(insights);
    }

    private static void addArrivalLoadInsight(
            List<ParameterSweepCombinationResult> results,
            List<String> insights) {
        ParameterSweepCombinationResult minLoad = results.stream()
                .min(Comparator.comparingDouble(r -> r.combination().arrivalLoadMultiplier()))
                .orElse(null);
        ParameterSweepCombinationResult maxLoad = results.stream()
                .max(Comparator.comparingDouble(r -> r.combination().arrivalLoadMultiplier()))
                .orElse(null);
        if (minLoad == null || maxLoad == null
                || Math.abs(maxLoad.combination().arrivalLoadMultiplier() - minLoad.combination().arrivalLoadMultiplier()) < 1e-6) {
            return;
        }
        PolicyExperimentMetrics lowAfas = findAfasOrFirst(minLoad);
        PolicyExperimentMetrics highAfas = findAfasOrFirst(maxLoad);
        if (lowAfas == null || highAfas == null
                || lowAfas.getP95WaitingSeconds().isEmpty()
                || highAfas.getP95WaitingSeconds().isEmpty()) {
            return;
        }
        double p95Low = lowAfas.getP95WaitingSeconds().orElseThrow();
        double p95High = highAfas.getP95WaitingSeconds().orElseThrow();
        String pctStr = p95Low > 1e-6
                ? String.format("%+.1f%%", ((p95High - p95Low) / p95Low) * 100.0)
                : String.format("%+.1fs delta", p95High - p95Low);
        insights.add(String.format(
                "Arrival-load scaling (%s): increasing load from %.2fx to %.2fx shifted p95 waiting time from %.1fs to %.1fs (%s) and starvation count from %d to %d.",
                highAfas.getPolicyId(),
                minLoad.combination().arrivalLoadMultiplier(),
                maxLoad.combination().arrivalLoadMultiplier(),
                p95Low, p95High, pctStr,
                lowAfas.getStarvationCount(), highAfas.getStarvationCount()));
    }

    private static void addResourceCapacityInsight(
            List<ParameterSweepCombinationResult> results,
            List<String> insights) {
        ParameterSweepCombinationResult minCap = results.stream()
                .min(Comparator.comparingInt(r -> r.combination().resourceCount()))
                .orElse(null);
        ParameterSweepCombinationResult maxCap = results.stream()
                .max(Comparator.comparingInt(r -> r.combination().resourceCount()))
                .orElse(null);
        if (minCap == null || maxCap == null
                || minCap.combination().resourceCount() == maxCap.combination().resourceCount()) {
            return;
        }
        PolicyExperimentMetrics lowM = findAfasOrFirst(minCap);
        PolicyExperimentMetrics highM = findAfasOrFirst(maxCap);
        if (lowM == null || highM == null) {
            return;
        }
        Optional<Double> tLow = lowM.getThroughputPerHour();
        Optional<Double> tHigh = highM.getThroughputPerHour();
        if (tLow.isPresent() && tHigh.isPresent() && tLow.get() > 1e-6) {
            double pct = ((tHigh.get() - tLow.get()) / tLow.get()) * 100.0;
            insights.add(String.format(
                    "Resource capacity scaling (%s): increasing resources from %d to %d shifted throughput from %.1f/hr to %.1f/hr (%+.1f%%) and avg wait from %s to %s.",
                    highM.getPolicyId(),
                    minCap.combination().resourceCount(),
                    maxCap.combination().resourceCount(),
                    tLow.get(), tHigh.get(), pct,
                    lowM.getAverageWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A"),
                    highM.getAverageWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A")));
        }
    }

    private static void addDurationInsight(
            List<ParameterSweepCombinationResult> results,
            List<String> insights) {
        ParameterSweepCombinationResult minDur = results.stream()
                .min(Comparator.comparingDouble(r -> r.combination().durationMultiplier()))
                .orElse(null);
        ParameterSweepCombinationResult maxDur = results.stream()
                .max(Comparator.comparingDouble(r -> r.combination().durationMultiplier()))
                .orElse(null);
        if (minDur == null || maxDur == null
                || Math.abs(maxDur.combination().durationMultiplier() - minDur.combination().durationMultiplier()) < 1e-6) {
            return;
        }
        PolicyExperimentMetrics lowM = findAfasOrFirst(minDur);
        PolicyExperimentMetrics highM = findAfasOrFirst(maxDur);
        if (lowM != null && highM != null
                && lowM.getAverageWaitingSeconds().isPresent()
                && highM.getAverageWaitingSeconds().isPresent()) {
            double wLow = lowM.getAverageWaitingSeconds().orElseThrow();
            double wHigh = highM.getAverageWaitingSeconds().orElseThrow();
            insights.add(String.format(
                    "Service-duration scaling (%s): increasing service durations from %.2fx to %.2fx shifted average waiting time from %.1fs to %.1fs.",
                    highM.getPolicyId(),
                    minDur.combination().durationMultiplier(),
                    maxDur.combination().durationMultiplier(),
                    wLow, wHigh));
        }
    }

    private static void addWeightSensitivityInsight(
            List<ParameterSweepCombinationResult> results,
            List<String> insights) {
        ParameterSweepCombinationResult minFair = results.stream()
                .min(Comparator.comparingDouble(r -> r.combination().fairnessDebtWeight()))
                .orElse(null);
        ParameterSweepCombinationResult maxFair = results.stream()
                .max(Comparator.comparingDouble(r -> r.combination().fairnessDebtWeight()))
                .orElse(null);
        if (minFair == null || maxFair == null
                || Math.abs(maxFair.combination().fairnessDebtWeight() - minFair.combination().fairnessDebtWeight()) < 1e-6) {
            return;
        }
        PolicyExperimentMetrics lowFM = findAfasOrFirst(minFair);
        PolicyExperimentMetrics highFM = findAfasOrFirst(maxFair);
        if (lowFM != null && highFM != null) {
            insights.add(String.format(
                    "Weight sensitivity (%s): shifting fairness weight wF from %.2f to %.2f changed starvation count from %d to %d and average wait from %s to %s (Jain's J: %s -> %s).",
                    highFM.getPolicyId(),
                    minFair.combination().fairnessDebtWeight(),
                    maxFair.combination().fairnessDebtWeight(),
                    lowFM.getStarvationCount(), highFM.getStarvationCount(),
                    lowFM.getAverageWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A"),
                    highFM.getAverageWaitingSeconds().map(v -> String.format("%.1fs", v)).orElse("N/A"),
                    lowFM.getJainsFairnessIndex().map(v -> String.format("%.4f", v)).orElse("N/A"),
                    highFM.getJainsFairnessIndex().map(v -> String.format("%.4f", v)).orElse("N/A")));
        }
    }

    private static void addPolicyTradeoffInsight(
            List<ParameterSweepCombinationResult> results,
            List<String> insights) {
        List<ParetoCandidate> all = new ArrayList<>();
        for (ParameterSweepCombinationResult r : results) {
            for (PolicyExperimentMetrics m : r.experimentReport().policyResults()) {
                all.add(new ParetoCandidate(
                        r.combination().combinationIndex(),
                        r.combination().label(),
                        m.getPolicyId(),
                        m.getPolicyName(),
                        m.getAverageWaitingSeconds().orElse(null),
                        m.getP95WaitingSeconds().orElse(null),
                        m.getStarvationCount(),
                        m.getJainsFairnessIndex().orElse(null),
                        m.getThroughputPerHour().orElse(null),
                        m.getAvailableCapacityUtilizationRatio().orElse(null),
                        false,
                        ""));
            }
        }
        Optional<ParetoCandidate> bestWait = all.stream()
                .filter(c -> c.getAverageWaitingSeconds().isPresent())
                .min(Comparator.comparingDouble(c -> c.getAverageWaitingSeconds().orElseThrow()));
        Optional<ParetoCandidate> bestJain = all.stream()
                .filter(c -> c.getJainsFairnessIndex().isPresent())
                .max(Comparator.comparingDouble(c -> c.getJainsFairnessIndex().orElseThrow()));

        if (bestWait.isPresent() && bestJain.isPresent()) {
            ParetoCandidate w = bestWait.get();
            ParetoCandidate j = bestJain.get();
            if (!w.policyId().equals(j.policyId()) || w.combinationIndex() != j.combinationIndex()) {
                insights.add(String.format(
                        "Fairness-latency trade-off: %s [#%d] minimized avg wait (%.1fs, J=%.4f), whereas %s [#%d] maximized Jain's equality index (J=%.4f, avg wait=%.1fs).",
                        w.policyId(), w.combinationIndex(), w.averageWaitingSeconds(),
                        w.jainsFairnessIndex() != null ? w.jainsFairnessIndex() : 0.0,
                        j.policyId(), j.combinationIndex(), j.jainsFairnessIndex(),
                        j.averageWaitingSeconds() != null ? j.averageWaitingSeconds() : 0.0));
            }
        }
    }

    private static void addParetoInsight(List<ParetoCandidate> paretoCandidates, List<String> insights) {
        if (paretoCandidates == null || paretoCandidates.isEmpty()) {
            return;
        }
        long efficientCount = paretoCandidates.stream().filter(ParetoCandidate::paretoEfficient).count();
        insights.add(String.format(
                "Pareto analysis identified %d non-dominated configuration/policy result(s) out of %d evaluated point(s).",
                efficientCount, paretoCandidates.size()));
    }

    private static PolicyExperimentMetrics findAfasOrFirst(ParameterSweepCombinationResult r) {
        return r.experimentReport().policyResults().stream()
                .filter(m -> m.getPolicyId().equals("FAIRQUEUE_AFAS") || m.getPolicyName().contains("AFAS"))
                .findFirst()
                .orElse(r.experimentReport().policyResults().isEmpty()
                        ? null
                        : r.experimentReport().policyResults().getFirst());
    }
}
