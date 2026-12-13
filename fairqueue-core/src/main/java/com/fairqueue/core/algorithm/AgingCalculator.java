package com.fairqueue.core.algorithm;

import com.fairqueue.core.config.AgingPolicyConfig;
import com.fairqueue.core.model.QueueRequest;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Computes normalized waiting-time aging {@code A(i) in [0.0, 1.0]} from actual elapsed waiting time.
 *
 * <p>Formula: {@code A(i) = min(1.0, waitingTime(i) / agingSaturationTime)}.
 */
public final class AgingCalculator {

    /**
     * Computes normalized waiting-time aging for {@code request} at {@code evaluationTime}.
     */
    public double calculateAging(
            QueueRequest request,
            Instant evaluationTime,
            AgingPolicyConfig config) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(evaluationTime, "evaluationTime must not be null");
        Objects.requireNonNull(config, "config must not be null");

        Duration waiting = request.getWaitingDuration(evaluationTime);
        double waitingSeconds = toSeconds(waiting);
        if (waitingSeconds <= 0.0) {
            return 0.0;
        }
        double saturationSeconds = toSeconds(config.getAgingSaturationTime());
        return Math.min(1.0, waitingSeconds / saturationSeconds);
    }

    private static double toSeconds(Duration duration) {
        return duration.getSeconds() + (duration.getNano() / 1_000_000_000.0);
    }
}
