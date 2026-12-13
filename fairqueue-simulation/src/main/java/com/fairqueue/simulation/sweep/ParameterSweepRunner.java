package com.fairqueue.simulation.sweep;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.config.ResourceSelectionPolicy;
import com.fairqueue.simulation.ExperimentConfig;
import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.ExperimentRunner;
import com.fairqueue.simulation.SimulationWorkload;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Orchestrates multi-dimensional parameter sweeps by validating combinations, transforming workloads
 * deterministically via {@link WorkloadTransformer}, and delegating every combination execution to
 * the existing Phase 5.2 {@link ExperimentRunner}.
 */
public final class ParameterSweepRunner {

    private final ParameterSweepValidator validator = new ParameterSweepValidator();
    private final WorkloadTransformer transformer = new WorkloadTransformer();
    private final ExperimentRunner experimentRunner = new ExperimentRunner();
    private final ParetoAnalyzer paretoAnalyzer = new ParetoAnalyzer();
    private final ResearchInsightGenerator insightGenerator = new ResearchInsightGenerator();

    public ParameterSweepReport execute(
            ParameterSweepConfig config,
            SimulationWorkload baseWorkload,
            List<ExperimentRunner.PolicyEntry> policies,
            ResourceSelectionPolicy resourceSelectionPolicy,
            boolean includeThroughputInPareto,
            AtomicBoolean cancelFlag,
            Consumer<ParameterSweepProgress> progressConsumer) {
        Objects.requireNonNull(config, "config must not be null");
        Objects.requireNonNull(baseWorkload, "baseWorkload must not be null");
        Objects.requireNonNull(policies, "policies must not be null");
        Objects.requireNonNull(resourceSelectionPolicy, "resourceSelectionPolicy must not be null");

        SweepValidationResult validation = validator.validateAndExpand(config, baseWorkload.getResources().size());
        if (!validation.valid()) {
            throw new InvalidSweepConfigurationException(String.join(" ", validation.errors()));
        }

        List<ParameterCombination> combinations = validation.combinations();
        int totalCombos = combinations.size();
        int executionsPerCombo = policies.size() * config.repetitions();
        int totalExecutions = totalCombos * executionsPerCombo;
        AtomicBoolean cancelled = cancelFlag != null ? cancelFlag : new AtomicBoolean(false);

        List<ParameterSweepCombinationResult> completedResults = new ArrayList<>(totalCombos);

        for (int idx = 0; idx < totalCombos; idx++) {
            if (cancelled.get()) {
                throw buildCancellation(config, completedResults, includeThroughputInPareto, idx);
            }
            ParameterCombination combo = combinations.get(idx);
            int baseExecCompleted = idx * executionsPerCombo;
            if (progressConsumer != null) {
                progressConsumer.accept(new ParameterSweepProgress(
                        idx,
                        totalCombos,
                        baseExecCompleted,
                        totalExecutions,
                        combo.label(),
                        "Executing combination " + (idx + 1) + "/" + totalCombos + ": " + combo.label()));
            }

            SimulationWorkload transformedWorkload = transformer.transform(baseWorkload, combo);
            WeightProfile comboWeights = transformer.buildWeightProfile(combo, config.baseWeightProfileLabel());
            ExperimentConfig comboExpConfig = new ExperimentConfig(
                    config.sweepId() + "-c" + combo.combinationIndex(),
                    config.sweepName() + " [" + combo.label() + "]",
                    config.domainId(),
                    config.domainName(),
                    config.scenarioId(),
                    config.scenarioName(),
                    config.policyIds(),
                    config.resourceSelectionPolicyId(),
                    comboWeights.getProfileId(),
                    comboWeights.getLabel(),
                    combo.urgencyWeight(),
                    combo.agingWeight(),
                    combo.fairnessDebtWeight(),
                    config.agingSaturationSeconds(),
                    config.maxDebt(),
                    config.repetitions(),
                    config.randomSeed(),
                    config.mode(),
                    config.urgentThreshold(),
                    config.starvationThresholdSeconds(),
                    config.arrivalVariationRatio(),
                    config.durationVariationRatio());

            final int comboIdxForProgress = idx;
            ExperimentReport report;
            try {
                report = experimentRunner.execute(
                        comboExpConfig,
                        transformedWorkload,
                        policies,
                        resourceSelectionPolicy,
                        comboWeights,
                        cancelled,
                        (fraction, msg) -> {
                            if (progressConsumer != null) {
                                int innerDone = (int) Math.round(fraction * executionsPerCombo);
                                progressConsumer.accept(new ParameterSweepProgress(
                                        comboIdxForProgress,
                                        totalCombos,
                                        Math.min(totalExecutions, baseExecCompleted + innerDone),
                                        totalExecutions,
                                        combo.label(),
                                        msg));
                            }
                        });
            } catch (CancellationException ex) {
                throw buildCancellation(config, completedResults, includeThroughputInPareto, idx);
            }

            completedResults.add(new ParameterSweepCombinationResult(combo, report));
        }

        List<ParetoCandidate> pareto = paretoAnalyzer.analyze(completedResults, includeThroughputInPareto);
        List<String> insights = insightGenerator.generateInsights(config, completedResults, pareto);

        if (progressConsumer != null) {
            progressConsumer.accept(new ParameterSweepProgress(
                    totalCombos,
                    totalCombos,
                    totalExecutions,
                    totalExecutions,
                    "Completed",
                    "Completed all " + totalCombos + " parameter combinations."));
        }

        return new ParameterSweepReport(
                config.sweepId(),
                config.sweepName(),
                Instant.now(),
                config,
                false,
                completedResults,
                pareto,
                insights);
    }

    private SweepCancelledException buildCancellation(
            ParameterSweepConfig config,
            List<ParameterSweepCombinationResult> completedResults,
            boolean includeThroughputInPareto,
            int stoppedAtIndex) {
        List<ParetoCandidate> pareto = completedResults.isEmpty()
                ? List.of()
                : paretoAnalyzer.analyze(completedResults, includeThroughputInPareto);
        List<String> insights = completedResults.isEmpty()
                ? List.of("Sweep cancelled before any combination completed.")
                : insightGenerator.generateInsights(config, completedResults, pareto);
        ParameterSweepReport partial = new ParameterSweepReport(
                config.sweepId(),
                config.sweepName() + " (Partial - Cancelled)",
                Instant.now(),
                config,
                true,
                completedResults,
                pareto,
                insights);
        return new SweepCancelledException(
                "Parameter sweep cancelled at combination #" + (stoppedAtIndex + 1)
                        + " (" + completedResults.size() + " completed).",
                partial);
    }
}
