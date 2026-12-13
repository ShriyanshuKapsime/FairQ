package com.fairqueue.simulation;

import com.fairqueue.core.model.AllocationDecisionRecord;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Immutable simulation outcome metrics produced by running a single policy over a {@link SimulationWorkload}.
 */
public final class PolicyComparisonMetrics {

    private final String targetName;
    private final String policyName;
    private final String weightSummary;
    private final int totalRequests;
    private final int requestsCompleted;
    private final int requestsWaiting;
    private final Duration averageWaitingDuration;
    private final Duration maxWaitingDuration;
    private final Double resourceUtilizationRatio;
    private final Duration totalSimulationSpan;
    private final long totalBypasses;
    private final long totalDebtAccrued;
    private final int maxFairnessDebtObserved;
    private final int requestsWithDebtCount;
    private final Map<String, Long> allocationDistributionByCategory;
    private final Map<String, Long> allocationDistributionByResource;
    private final List<AllocationDecisionRecord> decisionRecords;

    public PolicyComparisonMetrics(
            String targetName,
            String policyName,
            String weightSummary,
            int totalRequests,
            int requestsCompleted,
            int requestsWaiting,
            Duration averageWaitingDuration,
            Duration maxWaitingDuration,
            Double resourceUtilizationRatio,
            Duration totalSimulationSpan,
            long totalBypasses,
            long totalDebtAccrued,
            int maxFairnessDebtObserved,
            int requestsWithDebtCount,
            Map<String, Long> allocationDistributionByCategory,
            Map<String, Long> allocationDistributionByResource,
            List<AllocationDecisionRecord> decisionRecords) {
        this.targetName = targetName;
        this.policyName = policyName;
        this.weightSummary = weightSummary;
        this.totalRequests = totalRequests;
        this.requestsCompleted = requestsCompleted;
        this.requestsWaiting = requestsWaiting;
        this.averageWaitingDuration = averageWaitingDuration;
        this.maxWaitingDuration = maxWaitingDuration;
        this.resourceUtilizationRatio = resourceUtilizationRatio;
        this.totalSimulationSpan = totalSimulationSpan;
        this.totalBypasses = totalBypasses;
        this.totalDebtAccrued = totalDebtAccrued;
        this.maxFairnessDebtObserved = maxFairnessDebtObserved;
        this.requestsWithDebtCount = requestsWithDebtCount;
        this.allocationDistributionByCategory = Collections.unmodifiableMap(
                new LinkedHashMap<>(allocationDistributionByCategory));
        this.allocationDistributionByResource = Collections.unmodifiableMap(
                new LinkedHashMap<>(allocationDistributionByResource));
        this.decisionRecords = List.copyOf(decisionRecords);
    }

    public String getTargetName() {
        return targetName;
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

    public int getRequestsCompleted() {
        return requestsCompleted;
    }

    public int getRequestsWaiting() {
        return requestsWaiting;
    }

    public Optional<Duration> getAverageWaitingDuration() {
        return Optional.ofNullable(averageWaitingDuration);
    }

    public Optional<Duration> getMaxWaitingDuration() {
        return Optional.ofNullable(maxWaitingDuration);
    }

    public Optional<Double> getResourceUtilizationRatio() {
        return Optional.ofNullable(resourceUtilizationRatio);
    }

    public Duration getTotalSimulationSpan() {
        return totalSimulationSpan;
    }

    public long getTotalBypasses() {
        return totalBypasses;
    }

    public long getTotalDebtAccrued() {
        return totalDebtAccrued;
    }

    public int getMaxFairnessDebtObserved() {
        return maxFairnessDebtObserved;
    }

    public int getRequestsWithDebtCount() {
        return requestsWithDebtCount;
    }

    public Map<String, Long> getAllocationDistributionByCategory() {
        return allocationDistributionByCategory;
    }

    public Map<String, Long> getAllocationDistributionByResource() {
        return allocationDistributionByResource;
    }

    public List<AllocationDecisionRecord> getDecisionRecords() {
        return decisionRecords;
    }
}
