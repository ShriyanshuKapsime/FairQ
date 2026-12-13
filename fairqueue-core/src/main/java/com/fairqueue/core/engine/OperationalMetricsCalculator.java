package com.fairqueue.core.engine;

import com.fairqueue.core.algorithm.AgingCalculator;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.RequestStatus;
import com.fairqueue.core.model.ServiceResource;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Pure metrics calculator deriving {@link OperationalMetrics} and live aging previews strictly
 * from immutable {@link QueueSnapshot} state.
 */
public final class OperationalMetricsCalculator {

    private final AgingCalculator agingCalculator = new AgingCalculator();

    public OperationalMetrics calculate(QueueSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot must not be null");
        Instant now = snapshot.getCapturedAt();

        Duration totalWait = Duration.ZERO;
        Duration maxWait = null;
        int waitCount = 0;

        for (QueueRequest request : snapshot.getRequests()) {
            Duration wait = request.getWaitingDuration(now);
            totalWait = totalWait.plus(wait);
            if (maxWait == null || wait.compareTo(maxWait) > 0) {
                maxWait = wait;
            }
            waitCount++;
        }

        Duration avgWait = waitCount == 0 ? null : totalWait.dividedBy(waitCount);

        Double totalFleetUtilization = calculateUtilization(snapshot, now, true);
        Double availableCapacityUtilization = calculateUtilization(snapshot, now, false);

        return new OperationalMetrics(
                snapshot.getTotalRequestCount(),
                snapshot.getWaitingCount(),
                snapshot.getAssignedCount(),
                snapshot.getServingCount(),
                snapshot.getCompletedCount(),
                snapshot.getCancelledCount(),
                snapshot.getExpiredCount(),
                snapshot.getTotalResourceCount(),
                snapshot.getAvailableResourceCount(),
                snapshot.getBusyResourceCount(),
                snapshot.getOfflineResourceCount(),
                avgWait,
                maxWait,
                totalFleetUtilization,
                availableCapacityUtilization
        );
    }

    /**
     * Computes live normalized aging {@code A(i)} for a request using the core {@link AgingCalculator}.
     * Only waiting requests accumulate active waiting aging; non-waiting requests evaluate to their
     * frozen waiting duration at assignment/terminal time.
     */
    public double calculateAgingPreview(QueueRequest request, Instant evaluationTime, QueueProfile profile) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(evaluationTime, "evaluationTime must not be null");
        Objects.requireNonNull(profile, "profile must not be null");
        return agingCalculator.calculateAging(request, evaluationTime, profile.getAgingPolicyConfig());
    }

    /**
     * Computes resource utilization ratio in {@code [0.0, 1.0]}.
     *
     * <ul>
     *   <li>{@code includeOfflineInDenominator = true} yields <b>total-fleet utilization</b>:
     *       {@code totalBusyMillis / (elapsedWindowMillis * totalResourceCount)}.</li>
     *   <li>{@code includeOfflineInDenominator = false} yields <b>available-capacity utilization</b>:
     *       {@code totalBusyMillis / (elapsedWindowMillis * (availableResources + busyResources))}
     *       so offline resources do not inflate the active capacity denominator.</li>
     * </ul>
     *
     * <p>Returns {@code 0.0} when a valid positive observation window and applicable resources exist
     * with zero busy time. Returns {@code null} (unavailable) only when elapsed window {@code <= 0}
     * or applicable resource count is {@code 0}.
     */
    private Double calculateUtilization(QueueSnapshot snapshot, Instant now, boolean includeOfflineInDenominator) {
        int applicableResources = includeOfflineInDenominator
                ? snapshot.getTotalResourceCount()
                : (snapshot.getAvailableResourceCount() + snapshot.getBusyResourceCount());
        if (applicableResources <= 0) {
            return null;
        }
        long elapsedWindowMillis = Math.max(0L, Duration.between(snapshot.getEngineStartedAt(), now).toMillis());
        if (elapsedWindowMillis <= 0L) {
            return null;
        }
        long totalBusyMillis = 0L;
        for (ServiceResource resource : snapshot.getResources()) {
            totalBusyMillis += resource.getTotalBusyMillis();
        }
        // Include active in-flight SERVING durations up to snapshot capture time.
        for (QueueRequest request : snapshot.getRequests()) {
            if (request.getStatus() == RequestStatus.SERVING && request.getServiceStartTimestamp().isPresent()) {
                long inFlight = Math.max(0L, Duration.between(request.getServiceStartTimestamp().get(), now).toMillis());
                totalBusyMillis += inFlight;
            }
        }
        long totalCapacityMillis = elapsedWindowMillis * applicableResources;
        if (totalCapacityMillis <= 0L) {
            return null;
        }
        return Math.min(1.0, (double) totalBusyMillis / totalCapacityMillis);
    }
}
