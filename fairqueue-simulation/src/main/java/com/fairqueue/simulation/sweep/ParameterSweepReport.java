package com.fairqueue.simulation.sweep;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Complete, persistable result of a parameter-sweep research experiment, including all
 * combination reports, Pareto frontier analysis, and factual research insights.
 */
public record ParameterSweepReport(
        String sweepId,
        String sweepName,
        Instant executedAt,
        ParameterSweepConfig config,
        boolean partialDueToCancellation,
        List<ParameterSweepCombinationResult> combinationResults,
        List<ParetoCandidate> paretoCandidates,
        List<String> insights) {

    public ParameterSweepReport {
        if (sweepId == null || sweepId.isBlank()) {
            throw new IllegalArgumentException("sweepId must not be blank");
        }
        if (sweepName == null || sweepName.isBlank()) {
            throw new IllegalArgumentException("sweepName must not be blank");
        }
        executedAt = executedAt == null ? Instant.now() : executedAt;
        Objects.requireNonNull(config, "config must not be null");
        combinationResults = combinationResults == null ? List.of() : List.copyOf(combinationResults);
        paretoCandidates = paretoCandidates == null ? List.of() : List.copyOf(paretoCandidates);
        insights = insights == null ? List.of() : List.copyOf(insights);
    }
}
