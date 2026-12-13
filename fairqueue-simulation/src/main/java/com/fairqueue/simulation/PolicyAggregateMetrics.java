package com.fairqueue.simulation;

import java.util.Optional;

/**
 * Aggregated repetition statistics ({@code mean}, {@code min}, {@code max}, {@code stdDev})
 * for a policy across all repetitions of an experiment.
 */
public record PolicyAggregateMetrics(
        MetricAggregateStats averageWaitingSeconds,
        MetricAggregateStats medianWaitingSeconds,
        MetricAggregateStats p95WaitingSeconds,
        MetricAggregateStats maxWaitingSeconds,
        MetricAggregateStats averageTurnaroundSeconds,
        MetricAggregateStats throughputPerHour,
        MetricAggregateStats resourceUtilizationRatio,
        MetricAggregateStats availableCapacityUtilizationRatio,
        MetricAggregateStats urgentResponseTimeSeconds,
        MetricAggregateStats starvationCount,
        MetricAggregateStats jainsFairnessIndex,
        MetricAggregateStats totalBypasses,
        MetricAggregateStats totalDebtAccrued) {

    public Optional<MetricAggregateStats> getAverageWaitingSeconds() {
        return Optional.ofNullable(averageWaitingSeconds);
    }

    public Optional<MetricAggregateStats> getMedianWaitingSeconds() {
        return Optional.ofNullable(medianWaitingSeconds);
    }

    public Optional<MetricAggregateStats> getP95WaitingSeconds() {
        return Optional.ofNullable(p95WaitingSeconds);
    }

    public Optional<MetricAggregateStats> getMaxWaitingSeconds() {
        return Optional.ofNullable(maxWaitingSeconds);
    }

    public Optional<MetricAggregateStats> getAverageTurnaroundSeconds() {
        return Optional.ofNullable(averageTurnaroundSeconds);
    }

    public Optional<MetricAggregateStats> getThroughputPerHour() {
        return Optional.ofNullable(throughputPerHour);
    }

    public Optional<MetricAggregateStats> getResourceUtilizationRatio() {
        return Optional.ofNullable(resourceUtilizationRatio);
    }

    public Optional<MetricAggregateStats> getAvailableCapacityUtilizationRatio() {
        return Optional.ofNullable(availableCapacityUtilizationRatio);
    }

    public Optional<MetricAggregateStats> getUrgentResponseTimeSeconds() {
        return Optional.ofNullable(urgentResponseTimeSeconds);
    }

    public Optional<MetricAggregateStats> getStarvationCount() {
        return Optional.ofNullable(starvationCount);
    }

    public Optional<MetricAggregateStats> getJainsFairnessIndex() {
        return Optional.ofNullable(jainsFairnessIndex);
    }

    public Optional<MetricAggregateStats> getTotalBypasses() {
        return Optional.ofNullable(totalBypasses);
    }

    public Optional<MetricAggregateStats> getTotalDebtAccrued() {
        return Optional.ofNullable(totalDebtAccrued);
    }
}
