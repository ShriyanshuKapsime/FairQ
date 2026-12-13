package com.fairqueue.simulation.sweep;

/**
 * One concrete validated point in the multi-dimensional parameter space.
 */
public record ParameterCombination(
        int combinationIndex,
        String label,
        double urgencyWeight,
        double agingWeight,
        double fairnessDebtWeight,
        double arrivalLoadMultiplier,
        int resourceCount,
        double durationMultiplier,
        int offlineResourceCount) {
}
