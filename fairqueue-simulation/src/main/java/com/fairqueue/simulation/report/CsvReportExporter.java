package com.fairqueue.simulation.report;

import com.fairqueue.simulation.ExperimentConfig;
import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.MetricAggregateStats;
import com.fairqueue.simulation.PolicyAggregateMetrics;
import com.fairqueue.simulation.PolicyExperimentMetrics;
import com.fairqueue.simulation.PolicyRepetitionMetrics;
import com.fairqueue.simulation.ResourceAnalytics;
import com.fairqueue.simulation.persistence.AtomicFileStore;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Generates comprehensive, reproducible CSV exports from {@link ExperimentReport} instances
 * without UI dependencies, preserving exact report values, thresholds, distributions,
 * repetition breakdowns, and aggregate statistics.
 */
public final class CsvReportExporter {

    public String toCsv(ExperimentReport report) {
        Objects.requireNonNull(report, "report must not be null");
        ExperimentConfig cfg = report.config();
        StringBuilder sb = new StringBuilder();

        // Configuration metadata, thresholds, and metric definitions
        sb.append("# FairQueue Experiment Report\n");
        appendMeta(sb, "experimentId", report.experimentId());
        appendMeta(sb, "experimentName", report.experimentName());
        appendMeta(sb, "executedAt", report.executedAt().toString());
        appendMeta(sb, "mode", cfg.mode().name());
        appendMeta(sb, "domainId", cfg.domainId());
        appendMeta(sb, "domainName", cfg.domainName());
        appendMeta(sb, "scenarioId", cfg.scenarioId());
        appendMeta(sb, "scenarioName", cfg.scenarioName());
        appendMeta(sb, "policies", String.join(";", cfg.policyIds()));
        appendMeta(sb, "resourceSelectionStrategy", cfg.resourceSelectionPolicyId());
        appendMeta(sb, "weightProfile", cfg.weightProfileLabel());
        appendMeta(sb, "weights", String.format("wU=%.4f;wA=%.4f;wF=%.4f",
                cfg.urgencyWeight(), cfg.agingWeight(), cfg.fairnessDebtWeight()));
        appendMeta(sb, "agingSaturationSeconds", String.valueOf(cfg.agingSaturationSeconds()));
        appendMeta(sb, "maxDebt", String.valueOf(cfg.maxDebt()));
        appendMeta(sb, "repetitions", String.valueOf(cfg.repetitions()));
        appendMeta(sb, "randomSeed", String.valueOf(cfg.randomSeed()));
        appendMeta(sb, "urgentThreshold", String.format("%.4f", cfg.urgentThreshold()));
        appendMeta(sb, "starvationThresholdSeconds", String.valueOf(cfg.starvationThresholdSeconds()));
        appendMeta(sb, "arrivalVariationRatio", String.format("%.4f", cfg.arrivalVariationRatio()));
        appendMeta(sb, "durationVariationRatio", String.format("%.4f", cfg.durationVariationRatio()));
        appendMeta(sb, "percentileMethodology", report.percentileMethodology());
        appendMeta(sb, "jainsFairnessDefinition", report.jainsFairnessDefinition());
        appendMeta(sb, "workloadSummary", report.workloadSummary());
        sb.append('\n');

        // 1. Policy summary metrics table
        sb.append("PolicyId,PolicyName,Weights,TotalRequests,Completed,Waiting,"
                + "AvgWaitSeconds,MedianWaitSeconds,P95WaitSeconds,MaxWaitSeconds,"
                + "AvgTurnaroundSeconds,ThroughputPerHour,TotalFleetUtilization,AvailableCapacityUtilization,"
                + "UrgentResponseSeconds,UrgentRequests,AssignedUrgentRequests,StarvationCount,JainsFairnessIndex,"
                + "SimulationSpanSeconds,TotalBypasses,TotalDebtAccrued,AvgFairnessDebt,MaxFairnessDebt,CompatibilityFailures\n");

        for (PolicyExperimentMetrics m : report.policyResults()) {
            sb.append(csv(m.getPolicyId())).append(',')
                    .append(csv(m.getPolicyName())).append(',')
                    .append(csv(m.getWeightSummary())).append(',')
                    .append(m.getTotalRequests()).append(',')
                    .append(m.getCompletedRequests()).append(',')
                    .append(m.getWaitingRequests()).append(',')
                    .append(formatOptionalDouble(m.getAverageWaitingSeconds())).append(',')
                    .append(formatOptionalDouble(m.getMedianWaitingSeconds())).append(',')
                    .append(formatOptionalDouble(m.getP95WaitingSeconds())).append(',')
                    .append(formatOptionalDouble(m.getMaxWaitingSeconds())).append(',')
                    .append(formatOptionalDouble(m.getAverageTurnaroundSeconds())).append(',')
                    .append(formatOptionalDouble(m.getThroughputPerHour())).append(',')
                    .append(formatOptionalDouble(m.getResourceUtilizationRatio())).append(',')
                    .append(formatOptionalDouble(m.getAvailableCapacityUtilizationRatio())).append(',')
                    .append(formatOptionalDouble(m.getUrgentResponseTimeSeconds())).append(',')
                    .append(m.getUrgentRequestCount()).append(',')
                    .append(m.getAssignedUrgentCount()).append(',')
                    .append(m.getStarvationCount()).append(',')
                    .append(formatOptionalDouble(m.getJainsFairnessIndex())).append(',')
                    .append(m.getSimulationSpanSeconds()).append(',')
                    .append(m.getTotalBypasses()).append(',')
                    .append(m.getTotalDebtAccrued()).append(',')
                    .append(String.format("%.4f", m.getAverageFairnessDebt())).append(',')
                    .append(m.getMaxFairnessDebt()).append(',')
                    .append(m.getCompatibilityFailureCount()).append('\n');
        }

        // 2. Aggregate statistics across repetitions
        sb.append('\n');
        sb.append("PolicyId,Metric,Mean,Min,Max,StdDev,SampleCount\n");
        for (PolicyExperimentMetrics m : report.policyResults()) {
            m.getAggregateMetrics().ifPresent(agg -> {
                appendAggRow(sb, m.getPolicyId(), "averageWaitingSeconds", agg.getAverageWaitingSeconds());
                appendAggRow(sb, m.getPolicyId(), "medianWaitingSeconds", agg.getMedianWaitingSeconds());
                appendAggRow(sb, m.getPolicyId(), "p95WaitingSeconds", agg.getP95WaitingSeconds());
                appendAggRow(sb, m.getPolicyId(), "maxWaitingSeconds", agg.getMaxWaitingSeconds());
                appendAggRow(sb, m.getPolicyId(), "averageTurnaroundSeconds", agg.getAverageTurnaroundSeconds());
                appendAggRow(sb, m.getPolicyId(), "throughputPerHour", agg.getThroughputPerHour());
                appendAggRow(sb, m.getPolicyId(), "totalFleetUtilization", agg.getResourceUtilizationRatio());
                appendAggRow(sb, m.getPolicyId(), "availableCapacityUtilization", agg.getAvailableCapacityUtilizationRatio());
                appendAggRow(sb, m.getPolicyId(), "urgentResponseTimeSeconds", agg.getUrgentResponseTimeSeconds());
                appendAggRow(sb, m.getPolicyId(), "starvationCount", agg.getStarvationCount());
                appendAggRow(sb, m.getPolicyId(), "jainsFairnessIndex", agg.getJainsFairnessIndex());
                appendAggRow(sb, m.getPolicyId(), "totalBypasses", agg.getTotalBypasses());
                appendAggRow(sb, m.getPolicyId(), "totalDebtAccrued", agg.getTotalDebtAccrued());
            });
        }

        // 3. Individual repetition results
        sb.append('\n');
        sb.append("PolicyId,RepetitionIndex,RepetitionSeed,TotalRequests,Completed,Waiting,"
                + "AvgWaitSeconds,MedianWaitSeconds,P95WaitSeconds,MaxWaitSeconds,AvgTurnaroundSeconds,"
                + "ThroughputPerHour,TotalFleetUtilization,AvailableCapacityUtilization,UrgentResponseSeconds,"
                + "StarvationCount,JainsFairnessIndex,TotalBypasses,TotalDebtAccrued,MaxFairnessDebt\n");
        for (PolicyExperimentMetrics m : report.policyResults()) {
            for (PolicyRepetitionMetrics r : m.getRepetitionResults()) {
                sb.append(csv(m.getPolicyId())).append(',')
                        .append(r.repetitionIndex()).append(',')
                        .append(r.repetitionSeed()).append(',')
                        .append(r.totalRequests()).append(',')
                        .append(r.completedRequests()).append(',')
                        .append(r.waitingRequests()).append(',')
                        .append(formatOptionalDouble(r.getAverageWaitingSeconds())).append(',')
                        .append(formatOptionalDouble(r.getMedianWaitingSeconds())).append(',')
                        .append(formatOptionalDouble(r.getP95WaitingSeconds())).append(',')
                        .append(formatOptionalDouble(r.getMaxWaitingSeconds())).append(',')
                        .append(formatOptionalDouble(r.getAverageTurnaroundSeconds())).append(',')
                        .append(formatOptionalDouble(r.getThroughputPerHour())).append(',')
                        .append(formatOptionalDouble(r.getResourceUtilizationRatio())).append(',')
                        .append(formatOptionalDouble(r.getAvailableCapacityUtilizationRatio())).append(',')
                        .append(formatOptionalDouble(r.getUrgentResponseTimeSeconds())).append(',')
                        .append(r.starvationCount()).append(',')
                        .append(formatOptionalDouble(r.getJainsFairnessIndex())).append(',')
                        .append(r.totalBypasses()).append(',')
                        .append(r.totalDebtAccrued()).append(',')
                        .append(r.maxFairnessDebt()).append('\n');
            }
        }

        // 4. Waiting-time, fairness-debt, and category distributions
        sb.append('\n');
        sb.append("PolicyId,DistributionType,BucketOrCategory,Count\n");
        for (PolicyExperimentMetrics m : report.policyResults()) {
            for (Map.Entry<String, Integer> e : m.getWaitingTimeDistribution().entrySet()) {
                sb.append(csv(m.getPolicyId())).append(",WAITING_TIME,")
                        .append(csv(e.getKey())).append(',').append(e.getValue()).append('\n');
            }
            for (Map.Entry<String, Integer> e : m.getFairnessDebtDistribution().entrySet()) {
                sb.append(csv(m.getPolicyId())).append(",FAIRNESS_DEBT,")
                        .append(csv(e.getKey())).append(',').append(e.getValue()).append('\n');
            }
            for (Map.Entry<String, Long> e : m.getAllocationDistributionByCategory().entrySet()) {
                sb.append(csv(m.getPolicyId())).append(",CATEGORY_ALLOCATION,")
                        .append(csv(e.getKey())).append(',').append(e.getValue()).append('\n');
            }
        }

        // 5. Resource analytics
        sb.append('\n');
        sb.append("PolicyId,ResourceId,ResourceName,BusyMillis,IdleMillis,Utilization,Allocations\n");
        for (PolicyExperimentMetrics m : report.policyResults()) {
            for (ResourceAnalytics r : m.getResourceAnalytics()) {
                sb.append(csv(m.getPolicyId())).append(',')
                        .append(csv(r.resourceId())).append(',')
                        .append(csv(r.displayName())).append(',')
                        .append(r.busyMillis()).append(',')
                        .append(r.idleMillis()).append(',')
                        .append(formatOptionalDouble(r.getUtilizationRatio())).append(',')
                        .append(r.allocationCount()).append('\n');
            }
        }

        // 6. Observations
        sb.append('\n');
        sb.append("ObservationIndex,ObservationText\n");
        for (int i = 0; i < report.observations().size(); i++) {
            sb.append(i + 1).append(',').append(csv(report.observations().get(i))).append('\n');
        }
        return sb.toString();
    }

    public void exportToFile(ExperimentReport report, Path targetFile) throws IOException {
        AtomicFileStore.writeAtomicUtf8(targetFile, toCsv(report));
    }

    private static void appendAggRow(
            StringBuilder sb,
            String policyId,
            String metricName,
            Optional<MetricAggregateStats> statOpt) {
        if (statOpt.isEmpty()) {
            return;
        }
        MetricAggregateStats s = statOpt.get();
        sb.append(csv(policyId)).append(',')
                .append(csv(metricName)).append(',')
                .append(String.format("%.4f", s.mean())).append(',')
                .append(String.format("%.4f", s.min())).append(',')
                .append(String.format("%.4f", s.max())).append(',')
                .append(String.format("%.4f", s.stdDev())).append(',')
                .append(s.sampleCount()).append('\n');
    }

    private static void appendMeta(StringBuilder sb, String key, String value) {
        sb.append("# ").append(key).append('=').append(csv(value)).append('\n');
    }

    private static String formatOptionalDouble(Optional<Double> value) {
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
