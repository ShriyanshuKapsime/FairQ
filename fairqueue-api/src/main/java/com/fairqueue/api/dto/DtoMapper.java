package com.fairqueue.api.dto;

import com.fairqueue.api.dto.ApiDtos.*;
import com.fairqueue.api.service.AsyncJobService;
import com.fairqueue.app.service.FairQueueApplicationService;
import com.fairqueue.app.service.PolicyCatalog;
import com.fairqueue.core.ahp.ConsistencyAnalyzer;
import com.fairqueue.core.ahp.PairwiseComparisonMatrix;
import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.engine.OperationalMetrics;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.integration.DomainRequestSpec;
import com.fairqueue.core.model.AllocationDecisionRecord;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.CandidateScoreBreakdown;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.QueueTimelineEvent;
import com.fairqueue.core.model.ServiceResource;
import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.PolicyAggregateMetrics;
import com.fairqueue.simulation.PolicyComparisonMetrics;
import com.fairqueue.simulation.PolicyExperimentMetrics;
import com.fairqueue.simulation.PolicyRepetitionMetrics;
import com.fairqueue.simulation.persistence.DomainConfigRecord;
import com.fairqueue.simulation.persistence.StoredWeightProfile;
import com.fairqueue.simulation.sweep.HeatmapMatrixData;
import com.fairqueue.simulation.sweep.ParameterSweepCombinationResult;
import com.fairqueue.simulation.sweep.ParameterSweepReport;
import com.fairqueue.simulation.sweep.ParetoCandidate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Pure presentation-DTO mapping utilities translating immutable Java core/simulation records
 * into REST JSON contracts without duplicating scheduling calculations.
 */
public final class DtoMapper {

    private DtoMapper() {
    }

    public static ApplicationStatusDto toApplicationStatus(FairQueueApplicationService service) {
        QueueSnapshot snapshot = service.getSnapshot();
        OperationalMetrics metrics = service.calculateMetrics(snapshot);
        QueueProfile profile = service.getProfile();
        DomainProfile activeDomain = service.getActiveDomainProfile().orElse(null);

        DomainSummaryDto domainDto = activeDomain == null
                ? new DomainSummaryDto(
                profile.getProfileId(),
                profile.getDomainName(),
                "Generic illustrative queue baseline",
                "Illustrative baseline profile",
                false,
                List.of())
                : toDomainSummary(activeDomain, service.getDomainConfigOverride(activeDomain.getDomainId()).isPresent());

        String schedId = PolicyCatalog.SchedulingPolicyOption
                .fromPolicyName(snapshot.getSchedulingPolicyName())
                .map(Enum::name)
                .orElse(snapshot.getSchedulingPolicyName());
        String resId = PolicyCatalog.ResourcePolicyOption
                .fromPolicyName(snapshot.getResourceSelectionPolicyName())
                .map(Enum::name)
                .orElse(snapshot.getResourceSelectionPolicyName());

        return new ApplicationStatusDto(
                domainDto,
                new PolicyOptionDto(schedId, snapshot.getSchedulingPolicyName(), snapshot.getSchedulingPolicyName()),
                new PolicyOptionDto(resId, snapshot.getResourceSelectionPolicyName(), snapshot.getResourceSelectionPolicyName()),
                toWeightSummary(profile.getWeightProfile()),
                profile.getAgingPolicyConfig().getAgingSaturationTime().toSeconds(),
                profile.getFairnessPolicyConfig().getMaxDebt(),
                profile.getFairnessPolicyConfig().getIncrementStep(),
                toSnapshotDto(snapshot, service),
                toMetricsDto(metrics),
                service.peekSuggestedRequestId(),
                service.peekSuggestedResourceId(),
                service.getRecoveryWarnings(),
                service.getActivityLog());
    }

    public static DomainSummaryDto toDomainSummary(DomainProfile profile, boolean hasOverride) {
        return new DomainSummaryDto(
                profile.getDomainId(),
                profile.getDomainName(),
                profile.getDescription(),
                profile.getDisclaimerNote(),
                hasOverride,
                profile.getRequestCategories());
    }

    public static WeightProfileSummaryDto toWeightSummary(WeightProfile wp) {
        return new WeightProfileSummaryDto(
                wp.getProfileId(),
                wp.getVersion(),
                wp.getLabel(),
                wp.getUrgencyWeight(),
                wp.getAgingWeight(),
                wp.getFairnessDebtWeight(),
                wp.isIllustrativeDefault());
    }

    public static StoredWeightProfileDto toStoredWeightProfile(StoredWeightProfile stored) {
        WeightProfile wp = stored.profile();
        Double[][] matrixBoxed = null;
        if (wp.getSourceMatrix().isPresent()) {
            double[][] raw = wp.getSourceMatrix().get().toArray();
            matrixBoxed = new Double[raw.length][];
            for (int i = 0; i < raw.length; i++) {
                matrixBoxed[i] = new Double[raw[i].length];
                for (int j = 0; j < raw[i].length; j++) {
                    matrixBoxed[i][j] = raw[i][j];
                }
            }
        }
        return new StoredWeightProfileDto(
                wp.getProfileId(),
                wp.getVersion(),
                wp.getLabel(),
                stored.origin(),
                wp.getUrgencyWeight(),
                wp.getAgingWeight(),
                wp.getFairnessDebtWeight(),
                wp.isIllustrativeDefault(),
                wp.getCreatedAt(),
                wp.getCalculationMethod().map(Enum::name).orElse(null),
                matrixBoxed,
                wp.getConsistencyReport().orElse(null));
    }

    public static AhpCalculationResponseDto toAhpCalculationResponse(WeightProfile computed) {
        PairwiseComparisonMatrix matrix = computed.getSourceMatrix().orElseThrow();
        ConsistencyAnalyzer.ConsistencyReport report = computed.getConsistencyReport().orElseThrow();
        return new AhpCalculationResponseDto(
                computed.getUrgencyWeight(),
                computed.getAgingWeight(),
                computed.getFairnessDebtWeight(),
                computed.getUrgencyWeight() + computed.getAgingWeight() + computed.getFairnessDebtWeight(),
                computed.getCalculationMethod().orElseThrow(),
                matrix.toArray(),
                matrix.getCriteriaNames(),
                report);
    }

    public static QueueRequestDto toRequestDto(
            QueueRequest r,
            Instant capturedAt,
            double agingPreview) {
        double waitSec = toFractionalSeconds(r.getWaitingDuration(capturedAt));
        return new QueueRequestDto(
                r.getRequestId(),
                r.getLabel(),
                r.getServiceCategory(),
                r.getRequiredCapabilities(),
                r.getNormalizedUrgency(),
                r.getStatus(),
                r.getArrivalTimestamp(),
                r.getAssignedTimestamp().orElse(null),
                r.getServiceStartTimestamp().orElse(null),
                r.getTerminalTimestamp().orElse(null),
                r.getAssignedResourceId().orElse(null),
                r.getFairnessDebt(),
                waitSec,
                agingPreview);
    }

    public static ServiceResourceDto toResourceDto(ServiceResource res) {
        return new ServiceResourceDto(
                res.getResourceId(),
                res.getDisplayName(),
                res.getCapabilities(),
                res.getStatus(),
                res.getCurrentRequestId().orElse(null),
                res.getCompletedCount(),
                res.getTotalBusyMillis());
    }

    public static OperationalMetricsDto toMetricsDto(OperationalMetrics m) {
        return new OperationalMetricsDto(
                m.getTotalRequests(),
                m.getWaitingRequests(),
                m.getAssignedRequests(),
                m.getServingRequests(),
                m.getCompletedRequests(),
                m.getCancelledRequests(),
                m.getExpiredRequests(),
                m.getTotalResources(),
                m.getAvailableResources(),
                m.getBusyResources(),
                m.getOfflineResources(),
                m.getAverageWaitingDuration().map(DtoMapper::toFractionalSeconds).orElse(null),
                m.getMaxWaitingDuration().map(DtoMapper::toFractionalSeconds).orElse(null),
                m.getResourceUtilizationRatio().orElse(null),
                m.getAvailableCapacityUtilizationRatio().orElse(null));
    }

    public static QueueSnapshotDto toSnapshotDto(QueueSnapshot snapshot, FairQueueApplicationService service) {
        List<QueueRequestDto> reqs = snapshot.getRequests().stream()
                .map(r -> toRequestDto(r, snapshot.getCapturedAt(), service.calculateAgingPreview(r, snapshot)))
                .toList();
        List<ServiceResourceDto> res = snapshot.getResources().stream()
                .map(DtoMapper::toResourceDto)
                .toList();
        return new QueueSnapshotDto(
                snapshot.getCapturedAt(),
                snapshot.getEngineStartedAt(),
                snapshot.getProfileId(),
                snapshot.getSchedulingPolicyName(),
                snapshot.getResourceSelectionPolicyName(),
                reqs,
                res,
                snapshot.getDecisionHistory().size(),
                snapshot.getTimelineEvents().size());
    }

    public static AllocationResultDto toAllocationResultDto(AllocationResult res) {
        return new AllocationResultDto(
                res.getOutcome().name(),
                res.isAllocated(),
                res.getTimestamp(),
                res.getExplanation(),
                res.getWaitingRequestCount(),
                res.getAvailableResourceCount(),
                res.getBusyResourceCount(),
                res.getOfflineResourceCount(),
                res.getIneligibleWaitingRequestIds(),
                res.getDecisionRecord().map(DtoMapper::toDecisionRecordDto).orElse(null));
    }

    public static AllocationDecisionRecordDto toDecisionRecordDto(AllocationDecisionRecord rec) {
        List<CandidateScoreBreakdownDto> breakdowns = rec.getCandidateBreakdowns().stream()
                .map(DtoMapper::toBreakdownDto)
                .toList();
        return new AllocationDecisionRecordDto(
                rec.getOpportunityNumber(),
                rec.getTimestamp(),
                rec.getSchedulingPolicyName(),
                rec.getResourceSelectionPolicyName(),
                rec.getSelectedRequestId(),
                rec.getSelectedResourceId(),
                rec.getEligibleRequestIds(),
                rec.getIneligibleRequestIds(),
                rec.getAvailableResourceIds(),
                rec.getCompatibleResourceIds(),
                rec.getBypassedEligibleRequestIds(),
                rec.getBypassedDebtUpdates(),
                rec.getIneligibleReasons(),
                breakdowns,
                rec.getReason());
    }

    public static CandidateScoreBreakdownDto toBreakdownDto(CandidateScoreBreakdown b) {
        return new CandidateScoreBreakdownDto(
                b.getRequestId(),
                b.getRank(),
                b.getUrgencyValue(),
                b.getAgingValue(),
                b.getFairnessDebtValue(),
                b.getUrgencyWeight(),
                b.getAgingWeight(),
                b.getFairnessWeight(),
                b.getFinalScore(),
                b.getRawDebtAtDecision(),
                b.isSelected(),
                b.getCompatibleResourceIds());
    }

    public static QueueTimelineEventDto toTimelineEventDto(QueueTimelineEvent ev) {
        return new QueueTimelineEventDto(
                ev.getSequenceNumber(),
                ev.getTimestamp(),
                ev.getRequestId(),
                ev.getEventType(),
                ev.getResourceId().orElse(null),
                ev.getDebtBefore().orElse(null),
                ev.getDebtAfter().orElse(null),
                ev.getOpportunityNumber().orElse(null),
                ev.getExplanation());
    }

    public static DomainProfileDetailDto toDomainProfileDetail(
            DomainProfile profile,
            QueueProfile effectiveProfile,
            String effectiveDefaultSchedulingPolicyName,
            DomainConfigRecord overrideRecord) {
        List<DomainSampleItemDto> samples = profile.getIllustrativeSampleRequests().stream()
                .map(spec -> new DomainSampleItemDto(spec, profile.getAdapter().evaluateUrgency(spec)))
                .toList();
        return new DomainProfileDetailDto(
                profile.getDomainId(),
                profile.getDomainName(),
                profile.getDescription(),
                profile.getDisclaimerNote(),
                profile.getRequestCategories(),
                profile.getUrgencyCategoryScores(),
                profile.getDefaultResources(),
                samples,
                effectiveDefaultSchedulingPolicyName,
                toQueueProfileSummary(profile.getQueueProfile()),
                toQueueProfileSummary(effectiveProfile),
                overrideRecord);
    }

    private static QueueProfileSummaryDto toQueueProfileSummary(QueueProfile qp) {
        return new QueueProfileSummaryDto(
                qp.getProfileId(),
                qp.getVersion(),
                qp.getDomainName(),
                qp.getAgingPolicyConfig().getAgingSaturationTime().toSeconds(),
                qp.getFairnessPolicyConfig().getMaxDebt(),
                qp.getFairnessPolicyConfig().getIncrementStep(),
                qp.getResourceSelectionPolicy().getName(),
                qp.getTieBreakingPolicy().name(),
                toWeightSummary(qp.getWeightProfile()),
                qp.isIllustrativeDefault());
    }

    public static PolicyComparisonMetricsDto toPolicyComparisonMetricsDto(
            PolicyComparisonMetrics m,
            Double urgentResponseTimeSeconds,
            Double jainsFairnessIndex) {
        return new PolicyComparisonMetricsDto(
                m.getTargetName(),
                m.getPolicyName(),
                m.getWeightSummary(),
                m.getTotalRequests(),
                m.getRequestsCompleted(),
                m.getRequestsWaiting(),
                m.getAverageWaitingDuration().map(DtoMapper::toFractionalSeconds).orElse(null),
                m.getMaxWaitingDuration().map(DtoMapper::toFractionalSeconds).orElse(null),
                urgentResponseTimeSeconds,
                jainsFairnessIndex,
                m.getResourceUtilizationRatio().orElse(null),
                toFractionalSeconds(m.getTotalSimulationSpan()),
                m.getTotalBypasses(),
                m.getTotalDebtAccrued(),
                m.getMaxFairnessDebtObserved(),
                m.getRequestsWithDebtCount(),
                m.getAllocationDistributionByCategory(),
                m.getAllocationDistributionByResource());
    }

    public static ExperimentReportDto toExperimentReportDto(ExperimentReport report) {
        return new ExperimentReportDto(
                report.experimentId(),
                report.experimentName(),
                report.executedAt(),
                report.config(),
                report.workloadSummary(),
                report.policyResults().stream().map(DtoMapper::toPolicyExperimentMetricsDto).toList(),
                report.observations(),
                report.percentileMethodology(),
                report.jainsFairnessDefinition());
    }

    public static PolicyExperimentMetricsDto toPolicyExperimentMetricsDto(PolicyExperimentMetrics m) {
        return new PolicyExperimentMetricsDto(
                m.getPolicyId(),
                m.getPolicyName(),
                m.getWeightSummary(),
                m.getTotalRequests(),
                m.getCompletedRequests(),
                m.getWaitingRequests(),
                m.getAverageWaitingSeconds().orElse(null),
                m.getMedianWaitingSeconds().orElse(null),
                m.getP95WaitingSeconds().orElse(null),
                m.getMaxWaitingSeconds().orElse(null),
                m.getAverageTurnaroundSeconds().orElse(null),
                m.getThroughputPerHour().orElse(null),
                m.getResourceUtilizationRatio().orElse(null),
                m.getAvailableCapacityUtilizationRatio().orElse(null),
                m.getUrgentResponseTimeSeconds().orElse(null),
                m.getUrgentRequestCount(),
                m.getAssignedUrgentCount(),
                m.getStarvationCount(),
                m.getJainsFairnessIndex().orElse(null),
                m.getSimulationSpanSeconds(),
                m.getTotalBypasses(),
                m.getTotalDebtAccrued(),
                m.getAverageFairnessDebt(),
                m.getMaxFairnessDebt(),
                m.getFairnessDebtDistribution(),
                m.getWaitingTimeDistribution(),
                m.getAllocationDistributionByCategory(),
                m.getResourceAnalytics(),
                m.getCompatibilityFailureCount(),
                m.getRepetitionResults().stream().map(DtoMapper::toRepetitionDto).toList(),
                m.getAggregateMetrics().map(DtoMapper::toAggregateDto).orElse(null));
    }

    private static PolicyRepetitionMetricsDto toRepetitionDto(PolicyRepetitionMetrics r) {
        return new PolicyRepetitionMetricsDto(
                r.repetitionIndex(),
                r.repetitionSeed(),
                r.totalRequests(),
                r.completedRequests(),
                r.waitingRequests(),
                r.getAverageWaitingSeconds().orElse(null),
                r.getMedianWaitingSeconds().orElse(null),
                r.getP95WaitingSeconds().orElse(null),
                r.getMaxWaitingSeconds().orElse(null),
                r.getAverageTurnaroundSeconds().orElse(null),
                r.getThroughputPerHour().orElse(null),
                r.getResourceUtilizationRatio().orElse(null),
                r.getAvailableCapacityUtilizationRatio().orElse(null),
                r.getUrgentResponseTimeSeconds().orElse(null),
                r.urgentRequestCount(),
                r.assignedUrgentCount(),
                r.starvationCount(),
                r.getJainsFairnessIndex().orElse(null),
                r.simulationSpanSeconds(),
                r.totalBypasses(),
                r.totalDebtAccrued(),
                r.averageFairnessDebt(),
                r.maxFairnessDebt(),
                r.compatibilityFailureCount());
    }

    private static PolicyAggregateMetricsDto toAggregateDto(PolicyAggregateMetrics a) {
        return new PolicyAggregateMetricsDto(
                a.getAverageWaitingSeconds().orElse(null),
                a.getMedianWaitingSeconds().orElse(null),
                a.getP95WaitingSeconds().orElse(null),
                a.getMaxWaitingSeconds().orElse(null),
                a.getAverageTurnaroundSeconds().orElse(null),
                a.getThroughputPerHour().orElse(null),
                a.getResourceUtilizationRatio().orElse(null),
                a.getAvailableCapacityUtilizationRatio().orElse(null),
                a.getUrgentResponseTimeSeconds().orElse(null),
                a.getStarvationCount().orElse(null),
                a.getJainsFairnessIndex().orElse(null),
                a.getTotalBypasses().orElse(null),
                a.getTotalDebtAccrued().orElse(null));
    }

    public static ParameterSweepReportDto toSweepReportDto(ParameterSweepReport report) {
        return new ParameterSweepReportDto(
                report.sweepId(),
                report.sweepName(),
                report.executedAt(),
                report.config(),
                report.partialDueToCancellation(),
                report.combinationResults().stream().map(DtoMapper::toCombinationResultDto).toList(),
                report.paretoCandidates().stream().map(DtoMapper::toParetoCandidateDto).toList(),
                report.insights());
    }

    private static CombinationResultDto toCombinationResultDto(ParameterSweepCombinationResult cr) {
        return new CombinationResultDto(cr.combination(), toExperimentReportDto(cr.experimentReport()));
    }

    private static ParetoCandidateDto toParetoCandidateDto(ParetoCandidate p) {
        return new ParetoCandidateDto(
                p.combinationIndex(),
                p.combinationLabel(),
                p.policyId(),
                p.policyName(),
                p.getAverageWaitingSeconds().orElse(null),
                p.getP95WaitingSeconds().orElse(null),
                p.starvationCount(),
                p.getJainsFairnessIndex().orElse(null),
                p.getThroughputPerHour().orElse(null),
                p.getAvailableUtilizationRatio().orElse(null),
                p.paretoEfficient(),
                p.dominanceSummary());
    }

    public static HeatmapResponseDto toHeatmapDto(HeatmapMatrixData data, boolean higherIsBetter) {
        return new HeatmapResponseDto(
                data.title(),
                data.xAxisLabel(),
                data.yAxisLabel(),
                data.xLabels(),
                data.yLabels(),
                data.values(),
                data.combinationIndices(),
                data.minVal(),
                data.maxVal(),
                higherIsBetter);
    }

    public static JobStatusDto toJobStatusDto(AsyncJobService.JobState job) {
        return new JobStatusDto(
                job.getJobId(),
                job.getKind().name(),
                job.getStatus().name(),
                job.getFractionComplete(),
                job.getStatusMessage(),
                job.getErrorMessage(),
                job.getExperimentResult() != null ? toExperimentReportDto(job.getExperimentResult()) : null,
                job.getSweepResult() != null ? toSweepReportDto(job.getSweepResult()) : null);
    }

    public static String sanitizeFilename(String raw, String fallback) {
        String s = raw == null ? fallback : raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-");
        return s.isBlank() ? fallback : s;
    }

    public static double toFractionalSeconds(Duration d) {
        return d == null ? 0.0 : d.toMillis() / 1000.0;
    }
}
