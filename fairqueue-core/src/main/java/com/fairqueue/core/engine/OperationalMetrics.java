package com.fairqueue.core.engine;

import java.time.Duration;
import java.util.Optional;

/**
 * Immutable operational metrics derived strictly from actual {@code QueueSnapshot} state.
 */
public final class OperationalMetrics {

    private final int totalRequests;
    private final int waitingRequests;
    private final int assignedRequests;
    private final int servingRequests;
    private final int completedRequests;
    private final int cancelledRequests;
    private final int expiredRequests;
    private final int totalResources;
    private final int availableResources;
    private final int busyResources;
    private final int offlineResources;
    private final Duration averageWaitingDuration;
    private final Duration maxWaitingDuration;
    private final Double resourceUtilizationRatio;
    private final Double availableCapacityUtilizationRatio;

    public OperationalMetrics(
            int totalRequests,
            int waitingRequests,
            int assignedRequests,
            int servingRequests,
            int completedRequests,
            int cancelledRequests,
            int expiredRequests,
            int totalResources,
            int availableResources,
            int busyResources,
            int offlineResources,
            Duration averageWaitingDuration,
            Duration maxWaitingDuration,
            Double resourceUtilizationRatio) {
        this(
                totalRequests,
                waitingRequests,
                assignedRequests,
                servingRequests,
                completedRequests,
                cancelledRequests,
                expiredRequests,
                totalResources,
                availableResources,
                busyResources,
                offlineResources,
                averageWaitingDuration,
                maxWaitingDuration,
                resourceUtilizationRatio,
                resourceUtilizationRatio);
    }

    public OperationalMetrics(
            int totalRequests,
            int waitingRequests,
            int assignedRequests,
            int servingRequests,
            int completedRequests,
            int cancelledRequests,
            int expiredRequests,
            int totalResources,
            int availableResources,
            int busyResources,
            int offlineResources,
            Duration averageWaitingDuration,
            Duration maxWaitingDuration,
            Double resourceUtilizationRatio,
            Double availableCapacityUtilizationRatio) {
        this.totalRequests = totalRequests;
        this.waitingRequests = waitingRequests;
        this.assignedRequests = assignedRequests;
        this.servingRequests = servingRequests;
        this.completedRequests = completedRequests;
        this.cancelledRequests = cancelledRequests;
        this.expiredRequests = expiredRequests;
        this.totalResources = totalResources;
        this.availableResources = availableResources;
        this.busyResources = busyResources;
        this.offlineResources = offlineResources;
        this.averageWaitingDuration = averageWaitingDuration;
        this.maxWaitingDuration = maxWaitingDuration;
        this.resourceUtilizationRatio = resourceUtilizationRatio;
        this.availableCapacityUtilizationRatio = availableCapacityUtilizationRatio;
    }

    public int getTotalRequests() {
        return totalRequests;
    }

    public int getWaitingRequests() {
        return waitingRequests;
    }

    public int getAssignedRequests() {
        return assignedRequests;
    }

    public int getServingRequests() {
        return servingRequests;
    }

    public int getCompletedRequests() {
        return completedRequests;
    }

    public int getCancelledRequests() {
        return cancelledRequests;
    }

    public int getExpiredRequests() {
        return expiredRequests;
    }

    public int getTotalResources() {
        return totalResources;
    }

    public int getAvailableResources() {
        return availableResources;
    }

    public int getBusyResources() {
        return busyResources;
    }

    public int getOfflineResources() {
        return offlineResources;
    }

    public Optional<Duration> getAverageWaitingDuration() {
        return Optional.ofNullable(averageWaitingDuration);
    }

    public Optional<Duration> getMaxWaitingDuration() {
        return Optional.ofNullable(maxWaitingDuration);
    }

    /**
     * Returns total-fleet utilization ratio in {@code [0.0, 1.0]} (busy time divided by elapsed
     * window multiplied by total registered resources including offline units), {@code 0.0} when
     * valid idle time elapsed, or {@link Optional#empty()} when observation window or resources are empty.
     */
    public Optional<Double> getResourceUtilizationRatio() {
        return Optional.ofNullable(resourceUtilizationRatio);
    }

    /**
     * Returns available-capacity utilization ratio in {@code [0.0, 1.0]} (busy time divided by
     * elapsed window multiplied by non-offline resources only), or {@link Optional#empty()} when no
     * non-offline resources or elapsed observation window exist.
     */
    public Optional<Double> getAvailableCapacityUtilizationRatio() {
        return Optional.ofNullable(availableCapacityUtilizationRatio);
    }
}
