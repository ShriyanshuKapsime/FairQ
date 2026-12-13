package com.fairqueue.simulation.sweep;

/**
 * Live progress snapshot emitted during multi-combination sweep execution.
 */
public record ParameterSweepProgress(
        int completedCombinations,
        int totalCombinations,
        int completedExecutions,
        int totalExecutions,
        String currentCombinationLabel,
        String statusMessage) {

    public double fractionComplete() {
        return totalExecutions <= 0 ? 0.0 : Math.min(1.0, (double) completedExecutions / totalExecutions);
    }
}
