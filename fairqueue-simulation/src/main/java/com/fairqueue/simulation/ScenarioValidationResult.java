package com.fairqueue.simulation;

import java.util.List;

/**
 * Result of validating a {@link CustomScenario} against domain rules and compatibility constraints.
 */
public record ScenarioValidationResult(
        boolean valid,
        List<String> errors) {

    public ScenarioValidationResult {
        errors = List.copyOf(errors);
    }

    public static ScenarioValidationResult ok() {
        return new ScenarioValidationResult(true, List.of());
    }

    public static ScenarioValidationResult invalid(List<String> errors) {
        return new ScenarioValidationResult(false, errors);
    }
}
