package com.fairqueue.simulation;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Complete, persistable record of a controlled experiment, including threshold definitions,
 * percentile/fairness methodologies, individual repetitions, and aggregate policy results.
 */
public record ExperimentReport(
        String experimentId,
        String experimentName,
        Instant executedAt,
        ExperimentConfig config,
        String workloadSummary,
        List<PolicyExperimentMetrics> policyResults,
        List<String> observations,
        String percentileMethodology,
        String jainsFairnessDefinition) {

    public static final String STANDARD_PERCENTILE_METHODOLOGY =
            "Nearest-rank: rank = ceil(0.95 * N), zero-based index rank - 1 on all waiting durations (seconds)";

    public static final String STANDARD_JAINS_DEFINITION =
            "x_i = 1 / (1 + waitingSeconds_i) across all requests (including waiting at end); J = (sum x_i)^2 / (N * sum x_i^2)";

    public ExperimentReport(
            String experimentId,
            String experimentName,
            Instant executedAt,
            ExperimentConfig config,
            String workloadSummary,
            List<PolicyExperimentMetrics> policyResults,
            List<String> observations) {
        this(
                experimentId,
                experimentName,
                executedAt,
                config,
                workloadSummary,
                policyResults,
                observations,
                STANDARD_PERCENTILE_METHODOLOGY,
                STANDARD_JAINS_DEFINITION);
    }

    public ExperimentReport {
        if (experimentId == null || experimentId.isBlank()) {
            throw new IllegalArgumentException("experimentId must not be blank");
        }
        if (experimentName == null || experimentName.isBlank()) {
            throw new IllegalArgumentException("experimentName must not be blank");
        }
        executedAt = executedAt == null ? Instant.now() : executedAt;
        Objects.requireNonNull(config, "config must not be null");
        workloadSummary = workloadSummary == null ? "" : workloadSummary;
        Objects.requireNonNull(policyResults, "policyResults must not be null");
        policyResults = List.copyOf(policyResults);
        observations = observations == null ? List.of() : List.copyOf(observations);
        percentileMethodology = (percentileMethodology == null || percentileMethodology.isBlank())
                ? STANDARD_PERCENTILE_METHODOLOGY
                : percentileMethodology;
        jainsFairnessDefinition = (jainsFairnessDefinition == null || jainsFairnessDefinition.isBlank())
                ? STANDARD_JAINS_DEFINITION
                : jainsFairnessDefinition;
    }
}
