package com.fairqueue.simulation.sweep;

import com.fairqueue.simulation.PolicyExperimentMetrics;

import java.util.ArrayList;
import java.util.List;

/**
 * Identifies Pareto-efficient solutions across parameter combinations and scheduling policies.
 *
 * <p>Objectives:
 * <ul>
 *   <li><b>Minimize:</b> Average Waiting Time, 95th Percentile (p95) Waiting Time, Starvation Count.</li>
 *   <li><b>Maximize:</b> Jain's Fairness Index, and (when {@code includeThroughputObjective} is true) Throughput/hr.</li>
 * </ul>
 * Resource utilization is reported for context rather than universally maximized, since extreme
 * utilization frequently signals congestion rather than healthy operation.
 */
public final class ParetoAnalyzer {

    private static final double EPS = 1e-9;

    public List<ParetoCandidate> analyze(
            List<ParameterSweepCombinationResult> combinations,
            boolean includeThroughputObjective) {
        List<RawCandidate> raw = new ArrayList<>();
        for (ParameterSweepCombinationResult cr : combinations) {
            for (PolicyExperimentMetrics m : cr.experimentReport().policyResults()) {
                raw.add(new RawCandidate(
                        cr.combination().combinationIndex(),
                        cr.combination().label(),
                        m.getPolicyId(),
                        m.getPolicyName(),
                        m.getAverageWaitingSeconds().orElse(null),
                        m.getP95WaitingSeconds().orElse(null),
                        m.getStarvationCount(),
                        m.getJainsFairnessIndex().orElse(null),
                        m.getThroughputPerHour().orElse(null),
                        m.getAvailableCapacityUtilizationRatio()
                                .or(() -> m.getResourceUtilizationRatio())
                                .orElse(null)));
            }
        }

        List<ParetoCandidate> out = new ArrayList<>(raw.size());
        for (int i = 0; i < raw.size(); i++) {
            RawCandidate target = raw.get(i);
            if (!hasAllObjectives(target, includeThroughputObjective)) {
                out.add(toRecord(target, false, "Excluded from Pareto frontier: unavailable objective metric."));
                continue;
            }
            RawCandidate dominator = null;
            for (int j = 0; j < raw.size(); j++) {
                if (i == j) {
                    continue;
                }
                RawCandidate other = raw.get(j);
                if (hasAllObjectives(other, includeThroughputObjective)
                        && dominates(other, target, includeThroughputObjective)) {
                    dominator = other;
                    break;
                }
            }
            if (dominator == null) {
                out.add(toRecord(target, true, "Pareto-efficient (non-dominated across active objectives)."));
            } else {
                out.add(toRecord(target, false, String.format("Dominated by %s [#%d: %s]",
                        dominator.policyId, dominator.combinationIndex, dominator.combinationLabel)));
            }
        }
        return out;
    }

    public static boolean dominates(RawCandidate a, RawCandidate b, boolean includeThroughput) {
        boolean aNoWorse = a.avgWait <= b.avgWait + EPS
                && a.p95Wait <= b.p95Wait + EPS
                && a.starvation <= b.starvation
                && a.jains >= b.jains - EPS
                && (!includeThroughput || a.throughput >= b.throughput - EPS);
        if (!aNoWorse) {
            return false;
        }
        return a.avgWait < b.avgWait - EPS
                || a.p95Wait < b.p95Wait - EPS
                || a.starvation < b.starvation
                || a.jains > b.jains + EPS
                || (includeThroughput && a.throughput > b.throughput + EPS);
    }

    private static boolean hasAllObjectives(RawCandidate c, boolean includeThroughput) {
        return c.avgWait != null
                && c.p95Wait != null
                && c.jains != null
                && (!includeThroughput || c.throughput != null);
    }

    private static ParetoCandidate toRecord(RawCandidate r, boolean efficient, String note) {
        return new ParetoCandidate(
                r.combinationIndex, r.combinationLabel, r.policyId, r.policyName,
                r.avgWait, r.p95Wait, r.starvation, r.jains, r.throughput, r.availUtil,
                efficient, note);
    }

    public record RawCandidate(
            int combinationIndex,
            String combinationLabel,
            String policyId,
            String policyName,
            Double avgWait,
            Double p95Wait,
            int starvation,
            Double jains,
            Double throughput,
            Double availUtil) {
    }
}
