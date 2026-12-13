package com.fairqueue.simulation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Comprehensive operational, fairness, and resource metrics recorded for one policy in an experiment.
 *
 * <p>When {@code repetitions > 1}, top-level continuous metrics represent the repetition mean,
 * individual repetition outcomes are retained in {@link #getRepetitionResults()}, and
 * min/max/mean/stdDev summaries are available via {@link #getAggregateMetrics()}.
 */
public final class PolicyExperimentMetrics {

    private final String policyId;
    private final String policyName;
    private final String weightSummary;
    private final int totalRequests;
    private final int completedRequests;
    private final int waitingRequests;
    private final Double averageWaitingSeconds;
    private final Double medianWaitingSeconds;
    private final Double p95WaitingSeconds;
    private final Double maxWaitingSeconds;
    private final Double averageTurnaroundSeconds;
    private final Double throughputPerHour;
    private final Double resourceUtilizationRatio;
    private final Double availableCapacityUtilizationRatio;
    private final Double urgentResponseTimeSeconds;
    private final int urgentRequestCount;
    private final int assignedUrgentCount;
    private final int starvationCount;
    private final Double jainsFairnessIndex;
    private final long simulationSpanSeconds;
    private final long totalBypasses;
    private final long totalDebtAccrued;
    private final double averageFairnessDebt;
    private final int maxFairnessDebt;
    private final Map<String, Integer> fairnessDebtDistribution;
    private final Map<String, Integer> waitingTimeDistribution;
    private final Map<String, Long> allocationDistributionByCategory;
    private final List<ResourceAnalytics> resourceAnalytics;
    private final int compatibilityFailureCount;
    private final List<PolicyRepetitionMetrics> repetitionResults;
    private final PolicyAggregateMetrics aggregateMetrics;

    /**
     * Backward-compatible Phase 5.0/5.1 constructor leaving Phase 5.2 extended metrics unavailable ({@code null}).
     */
    public PolicyExperimentMetrics(
            String policyId,
            String policyName,
            String weightSummary,
            int totalRequests,
            int completedRequests,
            int waitingRequests,
            Double averageWaitingSeconds,
            Double maxWaitingSeconds,
            Double averageTurnaroundSeconds,
            Double throughputPerHour,
            Double resourceUtilizationRatio,
            long simulationSpanSeconds,
            long totalBypasses,
            long totalDebtAccrued,
            double averageFairnessDebt,
            int maxFairnessDebt,
            Map<String, Integer> fairnessDebtDistribution,
            Map<String, Integer> waitingTimeDistribution,
            Map<String, Long> allocationDistributionByCategory,
            List<ResourceAnalytics> resourceAnalytics,
            int compatibilityFailureCount) {
        this(
                policyId, policyName, weightSummary, totalRequests, completedRequests, waitingRequests,
                averageWaitingSeconds, null, null, maxWaitingSeconds,
                averageTurnaroundSeconds, throughputPerHour, resourceUtilizationRatio, null,
                null, 0, 0, 0, null,
                simulationSpanSeconds, totalBypasses, totalDebtAccrued, averageFairnessDebt, maxFairnessDebt,
                fairnessDebtDistribution, waitingTimeDistribution, allocationDistributionByCategory,
                resourceAnalytics, compatibilityFailureCount, List.of(), null);
    }

    public PolicyExperimentMetrics(
            String policyId,
            String policyName,
            String weightSummary,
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
            Map<String, Integer> fairnessDebtDistribution,
            Map<String, Integer> waitingTimeDistribution,
            Map<String, Long> allocationDistributionByCategory,
            List<ResourceAnalytics> resourceAnalytics,
            int compatibilityFailureCount,
            List<PolicyRepetitionMetrics> repetitionResults,
            PolicyAggregateMetrics aggregateMetrics) {
        this.policyId = policyId;
        this.policyName = policyName;
        this.weightSummary = weightSummary;
        this.totalRequests = totalRequests;
        this.completedRequests = completedRequests;
        this.waitingRequests = waitingRequests;
        this.averageWaitingSeconds = averageWaitingSeconds;
        this.medianWaitingSeconds = medianWaitingSeconds;
        this.p95WaitingSeconds = p95WaitingSeconds;
        this.maxWaitingSeconds = maxWaitingSeconds;
        this.averageTurnaroundSeconds = averageTurnaroundSeconds;
        this.throughputPerHour = throughputPerHour;
        this.resourceUtilizationRatio = resourceUtilizationRatio;
        this.availableCapacityUtilizationRatio = availableCapacityUtilizationRatio;
        this.urgentResponseTimeSeconds = urgentResponseTimeSeconds;
        this.urgentRequestCount = urgentRequestCount;
        this.assignedUrgentCount = assignedUrgentCount;
        this.starvationCount = starvationCount;
        this.jainsFairnessIndex = jainsFairnessIndex;
        this.simulationSpanSeconds = simulationSpanSeconds;
        this.totalBypasses = totalBypasses;
        this.totalDebtAccrued = totalDebtAccrued;
        this.averageFairnessDebt = averageFairnessDebt;
        this.maxFairnessDebt = maxFairnessDebt;
        this.fairnessDebtDistribution = Collections.unmodifiableMap(new LinkedHashMap<>(fairnessDebtDistribution));
        this.waitingTimeDistribution = Collections.unmodifiableMap(new LinkedHashMap<>(waitingTimeDistribution));
        this.allocationDistributionByCategory = Collections.unmodifiableMap(
                new LinkedHashMap<>(allocationDistributionByCategory));
        this.resourceAnalytics = List.copyOf(resourceAnalytics);
        this.compatibilityFailureCount = compatibilityFailureCount;
        this.repetitionResults = repetitionResults == null ? List.of() : List.copyOf(repetitionResults);
        this.aggregateMetrics = aggregateMetrics;
    }

    public String getPolicyId() {
        return policyId;
    }

    public String getPolicyName() {
        return policyName;
    }

    public String getWeightSummary() {
        return weightSummary;
    }

    public int getTotalRequests() {
        return totalRequests;
    }

    public int getCompletedRequests() {
        return completedRequests;
    }

    public int getWaitingRequests() {
        return waitingRequests;
    }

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

    public int getUrgentRequestCount() {
        return urgentRequestCount;
    }

    public int getAssignedUrgentCount() {
        return assignedUrgentCount;
    }

    public int getStarvationCount() {
        return starvationCount;
    }

    public Optional<Double> getJainsFairnessIndex() {
        return Optional.ofNullable(jainsFairnessIndex);
    }

    public long getSimulationSpanSeconds() {
        return simulationSpanSeconds;
    }

    public long getTotalBypasses() {
        return totalBypasses;
    }

    public long getTotalDebtAccrued() {
        return totalDebtAccrued;
    }

    public double getAverageFairnessDebt() {
        return averageFairnessDebt;
    }

    public int getMaxFairnessDebt() {
        return maxFairnessDebt;
    }

    public Map<String, Integer> getFairnessDebtDistribution() {
        return fairnessDebtDistribution;
    }

    public Map<String, Integer> getWaitingTimeDistribution() {
        return waitingTimeDistribution;
    }

    public Map<String, Long> getAllocationDistributionByCategory() {
        return allocationDistributionByCategory;
    }

    public List<ResourceAnalytics> getResourceAnalytics() {
        return resourceAnalytics;
    }

    public int getCompatibilityFailureCount() {
        return compatibilityFailureCount;
    }

    public List<PolicyRepetitionMetrics> getRepetitionResults() {
        return repetitionResults;
    }

    public Optional<PolicyAggregateMetrics> getAggregateMetrics() {
        return Optional.ofNullable(aggregateMetrics);
    }
}
