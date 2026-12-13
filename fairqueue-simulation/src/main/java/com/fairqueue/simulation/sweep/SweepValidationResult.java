package com.fairqueue.simulation.sweep;

import java.util.List;

/**
 * Pre-execution validation and expansion summary for a {@link ParameterSweepConfig}.
 */
public record SweepValidationResult(
        boolean valid,
        List<String> errors,
        List<String> warnings,
        List<ParameterCombination> combinations,
        int totalPolicyExecutions) {
}
