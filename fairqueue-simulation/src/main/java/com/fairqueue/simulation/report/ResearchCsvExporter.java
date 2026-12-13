package com.fairqueue.simulation.report;

import com.fairqueue.simulation.MetricAggregateStats;
import com.fairqueue.simulation.PolicyExperimentMetrics;
import com.fairqueue.simulation.PolicyRepetitionMetrics;
import com.fairqueue.simulation.persistence.AtomicFileStore;
import com.fairqueue.simulation.sweep.ParameterCombination;
import com.fairqueue.simulation.sweep.ParameterSweepCombinationResult;
import com.fairqueue.simulation.sweep.ParameterSweepConfig;
import com.fairqueue.simulation.sweep.ParameterSweepReport;
import com.fairqueue.simulation.sweep.ParetoCandidate;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * Generates reproducible CSV exports from {@link ParameterSweepReport} covering configuration,
 * combination-level policy metrics, aggregate statistics, repetition rows, Pareto analysis, and insights.
 */
public final class ResearchCsvExporter {

    public String toCsv(ParameterSweepReport report) {
        Objects.requireNonNull(report, "report must not be null");
        ParameterSweepConfig cfg = report.config();
        StringBuilder sb = new StringBuilder();

        sb.append("# FairQueue Research Parameter Sweep Report\n");
        appendMeta(sb, "sweepId", report.sweepId());
        appendMeta(sb, "sweepName", report.sweepName());
        appendMeta(sb, "executedAt", report.executedAt().toString());
        appendMeta(sb, "sweepType", cfg.sweepType().name());
        appendMeta(sb, "mode", cfg.mode().name());
        appendMeta(sb, "domainId", cfg.domainId());
        appendMeta(sb, "scenarioName", cfg.scenarioName());
        appendMeta(sb, "policies", String.join(";", cfg.policyIds()));
        appendMeta(sb, "repetitions", String.valueOf(cfg.repetitions()));
        appendMeta(sb, "randomSeed", String.valueOf(cfg.randomSeed()));
        appendMeta(sb, "urgentThreshold", String.format("%.4f", cfg.urgentThreshold()));
        appendMeta(sb, "starvationThresholdSeconds", String.valueOf(cfg.starvationThresholdSeconds()));
        appendMeta(sb, "partialDueToCancellation", String.valueOf(report.partialDueToCancellation()));
        sb.append('\n');

        // 1. Combination-level policy metrics & aggregate summaries
        sb.append("CombinationIndex,CombinationLabel,wU,wA,wF,ArrivalLoadMultiplier,ResourceCapacity,DurationMultiplier,"
                + "PolicyId,PolicyName,Completed,TotalRequests,AvgWaitSec,AvgWaitStdDev,MedianWaitSec,P95WaitSec,MaxWaitSec,"
                + "UrgentResponseSec,StarvationCount,JainsFairnessIndex,JainStdDev,ThroughputPerHour,AvailUtil,FleetUtil,"
                + "TotalBypasses,TotalDebtAccrued\n");

        for (ParameterSweepCombinationResult cr : report.combinationResults()) {
            ParameterCombination c = cr.combination();
            for (PolicyExperimentMetrics m : cr.experimentReport().policyResults()) {
                Optional<Double> avgSd = m.getAggregateMetrics()
                        .flatMap(a -> a.getAverageWaitingSeconds().map(MetricAggregateStats::stdDev));
                Optional<Double> jainSd = m.getAggregateMetrics()
                        .flatMap(a -> a.getJainsFairnessIndex().map(MetricAggregateStats::stdDev));
                sb.append(c.combinationIndex()).append(',')
                        .append(csv(c.label())).append(',')
                        .append(String.format("%.4f", c.urgencyWeight())).append(',')
                        .append(String.format("%.4f", c.agingWeight())).append(',')
                        .append(String.format("%.4f", c.fairnessDebtWeight())).append(',')
                        .append(String.format("%.4f", c.arrivalLoadMultiplier())).append(',')
                        .append(c.resourceCount()).append(',')
                        .append(String.format("%.4f", c.durationMultiplier())).append(',')
                        .append(csv(m.getPolicyId())).append(',')
                        .append(csv(m.getPolicyName())).append(',')
                        .append(m.getCompletedRequests()).append(',')
                        .append(m.getTotalRequests()).append(',')
                        .append(fmtOpt(m.getAverageWaitingSeconds())).append(',')
                        .append(fmtOpt(avgSd)).append(',')
                        .append(fmtOpt(m.getMedianWaitingSeconds())).append(',')
                        .append(fmtOpt(m.getP95WaitingSeconds())).append(',')
                        .append(fmtOpt(m.getMaxWaitingSeconds())).append(',')
                        .append(fmtOpt(m.getUrgentResponseTimeSeconds())).append(',')
                        .append(m.getStarvationCount()).append(',')
                        .append(fmtOpt(m.getJainsFairnessIndex())).append(',')
                        .append(fmtOpt(jainSd)).append(',')
                        .append(fmtOpt(m.getThroughputPerHour())).append(',')
                        .append(fmtOpt(m.getAvailableCapacityUtilizationRatio())).append(',')
                        .append(fmtOpt(m.getResourceUtilizationRatio())).append(',')
                        .append(m.getTotalBypasses()).append(',')
                        .append(m.getTotalDebtAccrued()).append('\n');
            }
        }

        // 2. Per-repetition metrics
        sb.append('\n');
        sb.append("CombinationIndex,PolicyId,RepetitionIndex,RepetitionSeed,AvgWaitSec,MedianWaitSec,P95WaitSec,MaxWaitSec,"
                + "UrgentRespSec,StarvationCount,JainsFairnessIndex,TotalBypasses\n");
        for (ParameterSweepCombinationResult cr : report.combinationResults()) {
            int cIdx = cr.combination().combinationIndex();
            for (PolicyExperimentMetrics m : cr.experimentReport().policyResults()) {
                for (PolicyRepetitionMetrics r : m.getRepetitionResults()) {
                    sb.append(cIdx).append(',')
                            .append(csv(m.getPolicyId())).append(',')
                            .append(r.repetitionIndex()).append(',')
                            .append(r.repetitionSeed()).append(',')
                            .append(fmtOpt(r.getAverageWaitingSeconds())).append(',')
                            .append(fmtOpt(r.getMedianWaitingSeconds())).append(',')
                            .append(fmtOpt(r.getP95WaitingSeconds())).append(',')
                            .append(fmtOpt(r.getMaxWaitingSeconds())).append(',')
                            .append(fmtOpt(r.getUrgentResponseTimeSeconds())).append(',')
                            .append(r.starvationCount()).append(',')
                            .append(fmtOpt(r.getJainsFairnessIndex())).append(',')
                            .append(r.totalBypasses()).append('\n');
                }
            }
        }

        // 3. Pareto analysis
        sb.append('\n');
        sb.append("CombinationIndex,CombinationLabel,PolicyId,AvgWaitSec,P95WaitSec,StarvationCount,JainsFairnessIndex,ThroughputPerHour,ParetoEfficient,DominanceSummary\n");
        for (ParetoCandidate pc : report.paretoCandidates()) {
            sb.append(pc.combinationIndex()).append(',')
                    .append(csv(pc.combinationLabel())).append(',')
                    .append(csv(pc.policyId())).append(',')
                    .append(fmtOpt(pc.getAverageWaitingSeconds())).append(',')
                    .append(fmtOpt(pc.getP95WaitingSeconds())).append(',')
                    .append(pc.starvationCount()).append(',')
                    .append(fmtOpt(pc.getJainsFairnessIndex())).append(',')
                    .append(fmtOpt(pc.getThroughputPerHour())).append(',')
                    .append(pc.paretoEfficient()).append(',')
                    .append(csv(pc.dominanceSummary())).append('\n');
        }

        // 4. Rule-based insights
        sb.append('\n');
        sb.append("InsightIndex,InsightText\n");
        for (int i = 0; i < report.insights().size(); i++) {
            sb.append(i + 1).append(',').append(csv(report.insights().get(i))).append('\n');
        }
        return sb.toString();
    }

    public void exportToFile(ParameterSweepReport report, Path targetFile) throws IOException {
        AtomicFileStore.writeAtomicUtf8(targetFile, toCsv(report));
    }

    private static void appendMeta(StringBuilder sb, String key, String value) {
        sb.append("# ").append(key).append('=').append(csv(value)).append('\n');
    }

    private static String fmtOpt(Optional<Double> value) {
        return value.map(v -> String.format("%.4f", v)).orElse("UNAVAILABLE");
    }

    private static String csv(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.contains(",") || value.contains("\"") || value.contains("\n");
        String escaped = value.replace("\"", "\"\"");
        return needsQuotes ? "\"" + escaped + "\"" : escaped;
    }
}
