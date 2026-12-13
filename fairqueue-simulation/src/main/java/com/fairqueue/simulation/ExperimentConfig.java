package com.fairqueue.simulation;

import java.util.List;
import java.util.Objects;

/**
 * Immutable configuration snapshot capturing all parameters required to reproduce an experiment.
 */
public record ExperimentConfig(
        String experimentId,
        String experimentName,
        String domainId,
        String domainName,
        String scenarioId,
        String scenarioName,
        List<String> policyIds,
        String resourceSelectionPolicyId,
        String weightProfileId,
        String weightProfileLabel,
        double urgencyWeight,
        double agingWeight,
        double fairnessDebtWeight,
        long agingSaturationSeconds,
        int maxDebt,
        int repetitions,
        long randomSeed,
        ExperimentMode mode,
        double urgentThreshold,
        long starvationThresholdSeconds,
        double arrivalVariationRatio,
        double durationVariationRatio) {

    public static final double DEFAULT_URGENT_THRESHOLD = 0.75;
    public static final long DEFAULT_STARVATION_THRESHOLD_SECONDS = 300L;
    public static final double DEFAULT_ARRIVAL_VARIATION_RATIO = 0.25;
    public static final double DEFAULT_DURATION_VARIATION_RATIO = 0.25;

    /**
     * Backward-compatible constructor defaulting Phase 5.2 fields to deterministic mode and standard thresholds.
     */
    public ExperimentConfig(
            String experimentId,
            String experimentName,
            String domainId,
            String domainName,
            String scenarioId,
            String scenarioName,
            List<String> policyIds,
            String resourceSelectionPolicyId,
            String weightProfileId,
            String weightProfileLabel,
            double urgencyWeight,
            double agingWeight,
            double fairnessDebtWeight,
            long agingSaturationSeconds,
            int maxDebt,
            int repetitions,
            long randomSeed) {
        this(
                experimentId,
                experimentName,
                domainId,
                domainName,
                scenarioId,
                scenarioName,
                policyIds,
                resourceSelectionPolicyId,
                weightProfileId,
                weightProfileLabel,
                urgencyWeight,
                agingWeight,
                fairnessDebtWeight,
                agingSaturationSeconds,
                maxDebt,
                repetitions,
                randomSeed,
                ExperimentMode.DETERMINISTIC,
                DEFAULT_URGENT_THRESHOLD,
                DEFAULT_STARVATION_THRESHOLD_SECONDS,
                0.0,
                0.0);
    }

    public ExperimentConfig {
        if (experimentId == null || experimentId.isBlank()) {
            throw new IllegalArgumentException("experimentId must not be blank");
        }
        if (experimentName == null || experimentName.isBlank()) {
            throw new IllegalArgumentException("experimentName must not be blank");
        }
        Objects.requireNonNull(policyIds, "policyIds must not be null");
        policyIds = List.copyOf(policyIds);
        if (policyIds.isEmpty()) {
            throw new IllegalArgumentException("At least one policyId must be selected");
        }
        if (agingSaturationSeconds <= 0) {
            throw new IllegalArgumentException("agingSaturationSeconds must be > 0");
        }
        if (maxDebt < 1) {
            throw new IllegalArgumentException("maxDebt must be >= 1");
        }
        if (repetitions < 1) {
            throw new IllegalArgumentException("repetitions must be >= 1");
        }
        mode = mode == null ? ExperimentMode.DETERMINISTIC : mode;
        if (Double.isNaN(urgentThreshold) || Double.isInfinite(urgentThreshold)
                || urgentThreshold < 0.0 || urgentThreshold > 1.0) {
            throw new IllegalArgumentException("urgentThreshold must be within [0.0, 1.0], got: " + urgentThreshold);
        }
        if (starvationThresholdSeconds <= 0) {
            throw new IllegalArgumentException(
                    "starvationThresholdSeconds must be > 0, got: " + starvationThresholdSeconds);
        }
        if (Double.isNaN(arrivalVariationRatio) || Double.isInfinite(arrivalVariationRatio)
                || arrivalVariationRatio < 0.0 || arrivalVariationRatio > 0.90) {
            throw new IllegalArgumentException(
                    "arrivalVariationRatio must be in [0.0, 0.90], got: " + arrivalVariationRatio);
        }
        if (Double.isNaN(durationVariationRatio) || Double.isInfinite(durationVariationRatio)
                || durationVariationRatio < 0.0 || durationVariationRatio > 0.90) {
            throw new IllegalArgumentException(
                    "durationVariationRatio must be in [0.0, 0.90], got: " + durationVariationRatio);
        }
    }
}
