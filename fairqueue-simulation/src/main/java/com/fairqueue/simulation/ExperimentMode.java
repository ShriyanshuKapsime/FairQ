package com.fairqueue.simulation;

/**
 * Execution mode for controlled experiments.
 */
public enum ExperimentMode {
    /**
     * Runs policies against the exact configured workload without random perturbation.
     * Any repeated runs serve solely as deterministic reproducibility checks.
     */
    DETERMINISTIC,

    /**
     * Generates deterministic seeded workload variations per repetition using {@code randomSeed}
     * and repetition index, cloning each repetition's workload identically across all policies.
     */
    SEEDED_STOCHASTIC
}
