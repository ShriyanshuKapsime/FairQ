package com.fairqueue.simulation;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/**
 * Deterministic seeded workload variation generator for {@link ExperimentMode#SEEDED_STOCHASTIC}.
 *
 * <p>Variation bounds and guarantees:
 * <ul>
 *   <li>Uses {@link Random} initialized from a SplitMix64 mixing of {@code (baseSeed, repetitionIndex)}.</li>
 *   <li>Arrival offsets vary uniformly within {@code +/- arrivalVariationRatio} (in {@code [0.0, 0.90]}),
 *       or within {@code [0, round(15 * arrivalVariationRatio)]} seconds when baseline arrival is {@code 0},
 *       always clamped to {@code >= 0}.</li>
 *   <li>Service durations vary uniformly within multiplier {@code [1 - durationVariationRatio, 1 + durationVariationRatio]},
 *       always clamped to {@code >= 1} second.</li>
 *   <li>Preserves request IDs, labels, categories, normalized urgency, required capabilities,
 *       resources, offline resource IDs, and base {@code QueueProfile} unchanged.</li>
 * </ul>
 */
public final class StochasticWorkloadGenerator {

    public SimulationWorkload generate(
            SimulationWorkload baseWorkload,
            long baseSeed,
            int repetitionIndex,
            double arrivalVariationRatio,
            double durationVariationRatio) {
        Objects.requireNonNull(baseWorkload, "baseWorkload must not be null");
        if (repetitionIndex < 1) {
            throw new IllegalArgumentException("repetitionIndex must be >= 1");
        }
        validateRatio(arrivalVariationRatio, "arrivalVariationRatio");
        validateRatio(durationVariationRatio, "durationVariationRatio");

        long repetitionSeed = deriveRepetitionSeed(baseSeed, repetitionIndex);
        Random random = new Random(repetitionSeed);

        List<SimulationRequestSpec> variedRequests = new ArrayList<>(baseWorkload.getRequests().size());
        for (SimulationRequestSpec spec : baseWorkload.getRequests()) {
            long baseArrival = spec.arrivalOffsetSeconds();
            long nextArrival = baseArrival;
            if (arrivalVariationRatio > 0.0) {
                if (baseArrival == 0L) {
                    long maxInitialShift = Math.round(15.0 * arrivalVariationRatio);
                    nextArrival = maxInitialShift > 0 ? random.nextLong(maxInitialShift + 1) : 0L;
                } else {
                    double factor = 1.0 + ((random.nextDouble() * 2.0) - 1.0) * arrivalVariationRatio;
                    nextArrival = Math.max(0L, Math.round(baseArrival * factor));
                }
            }

            long baseDuration = spec.serviceDurationSeconds();
            long nextDuration = baseDuration;
            if (durationVariationRatio > 0.0) {
                double factor = 1.0 + ((random.nextDouble() * 2.0) - 1.0) * durationVariationRatio;
                nextDuration = Math.max(1L, Math.round(baseDuration * factor));
            }

            variedRequests.add(new SimulationRequestSpec(
                    spec.requestId(),
                    spec.label(),
                    spec.serviceCategory(),
                    spec.requiredCapabilities(),
                    spec.normalizedUrgency(),
                    nextArrival,
                    nextDuration));
        }

        return new SimulationWorkload(
                baseWorkload.getWorkloadId() + "-rep-" + repetitionIndex,
                baseWorkload.getTitle(),
                baseWorkload.getDescription(),
                baseWorkload.getBaseProfile(),
                baseWorkload.getResources(),
                variedRequests,
                baseWorkload.getOfflineResourceIds());
    }

    /**
     * Derives an independent 64-bit deterministic seed for {@code repetitionIndex} via SplitMix64 mixing.
     */
    public static long deriveRepetitionSeed(long baseSeed, int repetitionIndex) {
        long z = baseSeed + (0x9E3779B97F4A7C15L * repetitionIndex);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static void validateRatio(double value, String name) {
        if (Double.isNaN(value) || Double.isInfinite(value) || value < 0.0 || value > 0.90) {
            throw new IllegalArgumentException(name + " must be in [0.0, 0.90], got: " + value);
        }
    }
}
