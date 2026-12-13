package com.fairqueue.simulation;

import java.util.Optional;

/**
 * Individual repetition measurement recorded for one scheduling policy in one repetition.
 */
public record PolicyRepetitionMetrics(
        int repetitionIndex,
        long repetitionSeed,
        int totalRequests,
        int completedRequests,
        int waitingRequests,
        Double averageWaitingSeconds,
        Double medianWaitingSeconds,
        Double p95WaitingSeconds,
        Double maxWaitingSeconds,
        Double averageTurnaroundSeconds,
        Double throughputPerHour,
        Double resourceUtilizationRatio,
        Double availableCapacityUtilizationRatio,
        Double urgentResponseTimeSeconds,
        int urgentRequestCount,
        int assignedUrgentCount,
        int starvationCount,
        Double jainsFairnessIndex,
        long simulationSpanSeconds,
        long totalBypasses,
        long totalDebtAccrued,
        double averageFairnessDebt,
        int maxFairnessDebt,
        int compatibilityFailureCount) {

    public Optional<Double> getAverageWaitingSeconds() {
        return Optional.ofNullable(averageWaitingSeconds);
    }

    public Optional<Double> getMedianWaitingSeconds() {
        return Optional.ofNullable(medianWaitingSeconds);
    }

    public Optional<Double> getP95WaitingSeconds() {
        return Optional.ofNullable(p95WaitingSeconds);
    }

    public Optional<Double> getMaxWaitingSeconds() {
        return Optional.ofNullable(maxWaitingSeconds);
    }

    public Optional<Double> getAverageTurnaroundSeconds() {
        return Optional.ofNullable(averageTurnaroundSeconds);
    }

    public Optional<Double> getThroughputPerHour() {
        return Optional.ofNullable(throughputPerHour);
    }

    public Optional<Double> getResourceUtilizationRatio() {
        return Optional.ofNullable(resourceUtilizationRatio);
    }

    public Optional<Double> getAvailableCapacityUtilizationRatio() {
        return Optional.ofNullable(availableCapacityUtilizationRatio);
    }

    public Optional<Double> getUrgentResponseTimeSeconds() {
        return Optional.ofNullable(urgentResponseTimeSeconds);
    }

    public Optional<Double> getJainsFairnessIndex() {
        return Optional.ofNullable(jainsFairnessIndex);
    }
}
