package com.fairqueue.simulation.sweep;

import com.fairqueue.simulation.ExperimentMode;

import java.util.List;
import java.util.Objects;

/**
 * Immutable specification for a reproducible single- or multi-dimensional parameter sweep.
 */
public record ParameterSweepConfig(
        String sweepId,
        String sweepName,
        String domainId,
        String domainName,
        String scenarioId,
        String scenarioName,
        ParameterSweepType sweepType,
        WeightCriterion primaryWeightCriterion,
        List<Double> singleWeightValues,
        double weightGridStep,
        List<Double> arrivalLoadMultipliers,
        List<Integer> resourceCapacities,
        List<Double> durationMultipliers,
        int offlineResourceCount,
        List<String> policyIds,
        String resourceSelectionPolicyId,
        String baseWeightProfileId,
        String baseWeightProfileLabel,
        double baseWu,
        double baseWa,
        double baseWf,
        long agingSaturationSeconds,
        int maxDebt,
        ExperimentMode mode,
        int repetitions,
        long randomSeed,
        double urgentThreshold,
        long starvationThresholdSeconds,
        double arrivalVariationRatio,
        double durationVariationRatio,
        int maxCombinations) {

    public static final int DEFAULT_MAX_COMBINATIONS = 120;
    public static final int ABSOLUTE_MAX_COMBINATIONS = 500;

    public ParameterSweepConfig {
        if (sweepId == null || sweepId.isBlank()) {
            throw new InvalidSweepConfigurationException("sweepId must not be blank");
        }
        if (sweepName == null || sweepName.isBlank()) {
            throw new InvalidSweepConfigurationException("sweepName must not be blank");
        }
        Objects.requireNonNull(sweepType, "sweepType must not be null");
        primaryWeightCriterion = primaryWeightCriterion == null ? WeightCriterion.URGENCY : primaryWeightCriterion;
        singleWeightValues = singleWeightValues == null ? List.of(baseWu) : List.copyOf(singleWeightValues);
        arrivalLoadMultipliers = arrivalLoadMultipliers == null ? List.of(1.0) : List.copyOf(arrivalLoadMultipliers);
        resourceCapacities = resourceCapacities == null ? List.of(1) : List.copyOf(resourceCapacities);
        durationMultipliers = durationMultipliers == null ? List.of(1.0) : List.copyOf(durationMultipliers);
        Objects.requireNonNull(policyIds, "policyIds must not be null");
        policyIds = List.copyOf(policyIds);
        if (policyIds.isEmpty()) {
            throw new InvalidSweepConfigurationException("At least one scheduling policy must be selected");
        }
        mode = mode == null ? ExperimentMode.DETERMINISTIC : mode;
        if (agingSaturationSeconds <= 0) {
            throw new InvalidSweepConfigurationException("agingSaturationSeconds must be > 0");
        }
        if (maxDebt < 1) {
            throw new InvalidSweepConfigurationException("maxDebt must be >= 1");
        }
        if (repetitions < 1) {
            throw new InvalidSweepConfigurationException("repetitions must be >= 1");
        }
        if (offlineResourceCount < 0) {
            throw new InvalidSweepConfigurationException("offlineResourceCount must be >= 0");
        }
        if (maxCombinations < 1 || maxCombinations > ABSOLUTE_MAX_COMBINATIONS) {
            throw new InvalidSweepConfigurationException(
                    "maxCombinations must be between 1 and " + ABSOLUTE_MAX_COMBINATIONS);
        }
    }
}
