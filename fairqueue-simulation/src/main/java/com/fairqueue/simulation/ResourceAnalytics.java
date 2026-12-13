package com.fairqueue.simulation;

import java.util.Optional;

/**
 * Per-resource busy/idle/allocation analytics computed from an experiment run.
 */
public record ResourceAnalytics(
        String resourceId,
        String displayName,
        long busyMillis,
        long idleMillis,
        Double utilizationRatio,
        long allocationCount) {

    public Optional<Double> getUtilizationRatio() {
        return Optional.ofNullable(utilizationRatio);
    }
}
