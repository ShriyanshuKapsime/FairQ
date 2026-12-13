package com.fairqueue.simulation.sweep;

import java.util.Optional;

/**
 * One policy evaluation point evaluated for Pareto trade-off dominance across waiting,
 * starvation, fairness, and throughput objectives.
 */
public record ParetoCandidate(
        int combinationIndex,
        String combinationLabel,
        String policyId,
        String policyName,
        Double averageWaitingSeconds,
        Double p95WaitingSeconds,
        int starvationCount,
        Double jainsFairnessIndex,
        Double throughputPerHour,
        Double availableUtilizationRatio,
        boolean paretoEfficient,
        String dominanceSummary) {

    public Optional<Double> getAverageWaitingSeconds() {
        return Optional.ofNullable(averageWaitingSeconds);
    }

    public Optional<Double> getP95WaitingSeconds() {
        return Optional.ofNullable(p95WaitingSeconds);
    }

    public Optional<Double> getJainsFairnessIndex() {
        return Optional.ofNullable(jainsFairnessIndex);
    }

    public Optional<Double> getThroughputPerHour() {
        return Optional.ofNullable(throughputPerHour);
    }

    public Optional<Double> getAvailableUtilizationRatio() {
        return Optional.ofNullable(availableUtilizationRatio);
    }
}
