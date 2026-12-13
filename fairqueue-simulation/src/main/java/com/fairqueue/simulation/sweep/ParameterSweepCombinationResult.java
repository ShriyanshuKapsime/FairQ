package com.fairqueue.simulation.sweep;

import com.fairqueue.simulation.ExperimentReport;

import java.util.Objects;

/**
 * Stores the complete {@link ExperimentReport} (including all policies, repetitions, and aggregates)
 * for a single {@link ParameterCombination}.
 */
public record ParameterSweepCombinationResult(
        ParameterCombination combination,
        ExperimentReport experimentReport) {

    public ParameterSweepCombinationResult {
        Objects.requireNonNull(combination, "combination must not be null");
        Objects.requireNonNull(experimentReport, "experimentReport must not be null");
    }
}
