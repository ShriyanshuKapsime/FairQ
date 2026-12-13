package com.fairqueue.api.dto;

import com.fairqueue.app.concepts.ConceptCatalog;
import com.fairqueue.app.concepts.WebComponentDescriptor;
import com.fairqueue.core.ahp.AhpWeightCalculator;
import com.fairqueue.core.ahp.ConsistencyAnalyzer;
import com.fairqueue.core.integration.DomainRequestSpec;
import com.fairqueue.core.integration.DomainResourceSpec;
import com.fairqueue.core.integration.DomainUrgencyResult;
import com.fairqueue.core.model.BypassedDebtUpdate;
import com.fairqueue.core.model.QueueEventType;
import com.fairqueue.core.model.RequestStatus;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.simulation.CustomScenario;
import com.fairqueue.simulation.ExperimentConfig;
import com.fairqueue.simulation.ExperimentMode;
import com.fairqueue.simulation.MetricAggregateStats;
import com.fairqueue.simulation.ResourceAnalytics;
import com.fairqueue.simulation.ScenarioRequestEntry;
import com.fairqueue.simulation.ScenarioResourceEntry;
import com.fairqueue.simulation.persistence.AppSettingsRecord;
import com.fairqueue.simulation.persistence.DomainConfigRecord;
import com.fairqueue.simulation.persistence.WeightProfileOrigin;
import com.fairqueue.simulation.sweep.ParameterCombination;
import com.fairqueue.simulation.sweep.ParameterSweepConfig;
import com.fairqueue.simulation.sweep.ParameterSweepType;
import com.fairqueue.simulation.sweep.WeightCriterion;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Strongly typed REST API request and response DTOs for FairQueue v1 endpoints.
 */
public final class ApiDtos {

    private ApiDtos() {
    }

    public record HealthDto(
            String status,
            String service,
            String javaVersion,
            Instant timestamp) {
    }

    public record PolicyOptionDto(String id, String name, String displayName) {
    }

    public record DomainSummaryDto(
            String domainId,
            String domainName,
            String description,
            String disclaimerNote,
            boolean hasOverride,
            List<String> requestCategories) {
    }

    public record WeightProfileSummaryDto(
            String profileId,
            String version,
            String label,
            double urgencyWeight,
            double agingWeight,
            double fairnessDebtWeight,
            boolean illustrativeDefault) {
    }

    public record StoredWeightProfileDto(
            String profileId,
            String version,
            String label,
            WeightProfileOrigin origin,
            double urgencyWeight,
            double agingWeight,
            double fairnessDebtWeight,
            boolean illustrativeDefault,
            Instant createdAt,
            String calculationMethod,
            Double[][] sourceMatrix,
            ConsistencyAnalyzer.ConsistencyReport consistencyReport) {
    }

    public record QueueRequestDto(
            String requestId,
            String label,
            String serviceCategory,
            Set<String> requiredCapabilities,
            double normalizedUrgency,
            RequestStatus status,
            Instant arrivalTimestamp,
            Instant assignedTimestamp,
            Instant serviceStartTimestamp,
            Instant terminalTimestamp,
            String assignedResourceId,
            int fairnessDebt,
            double waitingSeconds,
            double agingPreview) {
    }

    public record ServiceResourceDto(
            String resourceId,
            String displayName,
            Set<String> capabilities,
            ResourceStatus status,
            String currentRequestId,
            long completedCount,
            long totalBusyMillis) {
    }

    public record OperationalMetricsDto(
            int totalRequests,
            int waitingRequests,
            int assignedRequests,
            int servingRequests,
            int completedRequests,
            int cancelledRequests,
            int expiredRequests,
            int totalResources,
            int availableResources,
            int busyResources,
            int offlineResources,
            Double averageWaitingSeconds,
            Double maxWaitingSeconds,
            Double resourceUtilizationRatio,
            Double availableCapacityUtilizationRatio) {
    }

    public record QueueSnapshotDto(
            Instant capturedAt,
            Instant engineStartedAt,
            String profileId,
            String schedulingPolicyName,
            String resourceSelectionPolicyName,
            List<QueueRequestDto> requests,
            List<ServiceResourceDto> resources,
            int decisionCount,
            int timelineEventCount) {
    }

    public record ApplicationStatusDto(
            DomainSummaryDto activeDomain,
            PolicyOptionDto activePolicy,
            PolicyOptionDto activeResourceStrategy,
            WeightProfileSummaryDto activeWeightProfile,
            long agingSaturationSeconds,
            int maxDebt,
            int debtIncrementStep,
            QueueSnapshotDto snapshot,
            OperationalMetricsDto metrics,
            String suggestedNextRequestId,
            String suggestedNextResourceId,
            List<String> recoveryWarnings,
            List<String> activityLog) {
    }

    public record ApplicationConfigurationDto(
            List<PolicyOptionDto> schedulingPolicies,
            List<PolicyOptionDto> resourceStrategies,
            List<DomainSummaryDto> domains,
            AppSettingsRecord appSettings,
            List<String> recoveryWarnings) {
    }

    public record UpdatePoliciesRequest(
            String schedulingPolicyId,
            String resourceSelectionPolicyId) {
    }

    public record RegisterRequestBody(
            @NotBlank(message = "requestId must not be blank") String requestId,
            @NotBlank(message = "serviceCategory must not be blank") String serviceCategory,
            String label,
            Set<String> requiredCapabilities,
            String rawCapabilities,
            @DecimalMin(value = "0.0", message = "normalizedUrgency must be >= 0.0")
            @DecimalMax(value = "1.0", message = "normalizedUrgency must be <= 1.0")
            double normalizedUrgency) {
    }

    public record RegisterResourceBody(
            @NotBlank(message = "resourceId must not be blank") String resourceId,
            @NotBlank(message = "displayName must not be blank") String displayName,
            Set<String> capabilities,
            String rawCapabilities) {
    }

    public record ResourceStatusUpdateBody(@NotNull(message = "status must not be null") ResourceStatus status) {
    }

    public record ResourceAvailabilityDto(
            int total,
            int available,
            int busy,
            int offline,
            List<String> availableResourceIds) {
    }

    public record CandidateScoreBreakdownDto(
            String requestId,
            int rank,
            double urgencyValue,
            double agingValue,
            double fairnessDebtValue,
            double urgencyWeight,
            double agingWeight,
            double fairnessWeight,
            double finalScore,
            int rawDebtAtDecision,
            boolean selected,
            List<String> compatibleResourceIds) {
    }

    public record AllocationDecisionRecordDto(
            long opportunityNumber,
            Instant timestamp,
            String schedulingPolicyName,
            String resourceSelectionPolicyName,
            String selectedRequestId,
            String selectedResourceId,
            List<String> eligibleRequestIds,
            List<String> ineligibleRequestIds,
            List<String> availableResourceIds,
            List<String> compatibleResourceIds,
            List<String> bypassedEligibleRequestIds,
            List<BypassedDebtUpdate> bypassedDebtUpdates,
            Map<String, String> ineligibleReasons,
            List<CandidateScoreBreakdownDto> candidateBreakdowns,
            String reason) {
    }

    public record AllocationResultDto(
            String outcome,
            boolean allocated,
            Instant timestamp,
            String explanation,
            int waitingRequestCount,
            int availableResourceCount,
            int busyResourceCount,
            int offlineResourceCount,
            List<String> ineligibleWaitingRequestIds,
            AllocationDecisionRecordDto decisionRecord) {
    }

    public record QueueTimelineEventDto(
            long sequenceNumber,
            Instant timestamp,
            String requestId,
            QueueEventType eventType,
            String resourceId,
            Integer debtBefore,
            Integer debtAfter,
            Long opportunityNumber,
            String explanation) {
    }

    public record ActivateDomainBody(
            @NotBlank(message = "domainId must not be blank") String domainId,
            boolean loadSampleScenario) {
    }

    public record DomainSampleItemDto(
            DomainRequestSpec requestSpec,
            DomainUrgencyResult urgencyResult) {
    }

    public record QueueProfileSummaryDto(
            String profileId,
            String version,
            String domainName,
            long agingSaturationSeconds,
            int maxDebt,
            int debtIncrementStep,
            String resourceSelectionPolicyName,
            String tieBreakingPolicy,
            WeightProfileSummaryDto weightProfile,
            boolean illustrativeDefault) {
    }

    public record DomainProfileDetailDto(
            String domainId,
            String domainName,
            String description,
            String disclaimerNote,
            List<String> requestCategories,
            Map<String, Double> urgencyCategoryScores,
            List<DomainResourceSpec> defaultResources,
            List<DomainSampleItemDto> illustrativeSamples,
            String defaultSchedulingPolicyName,
            QueueProfileSummaryDto builtInQueueProfile,
            QueueProfileSummaryDto effectiveQueueProfile,
            DomainConfigRecord overrideRecord) {
    }

    public record SaveDomainConfigBody(
            @Min(value = 1, message = "agingSaturationSeconds must be >= 1") long agingSaturationSeconds,
            @Min(value = 1, message = "maxDebt must be >= 1") int maxDebt,
            @Min(value = 1, message = "debtIncrementStep must be >= 1") int debtIncrementStep,
            @NotBlank(message = "defaultSchedulingPolicyId must not be blank") String defaultSchedulingPolicyId,
            @NotBlank(message = "defaultResourcePolicyId must not be blank") String defaultResourcePolicyId,
            @NotBlank(message = "weightProfileId must not be blank") String weightProfileId) {
    }

    public record AhpCalculateBody(
            @DecimalMin(value = "0.05") double urgencyVsAging,
            @DecimalMin(value = "0.05") double urgencyVsFairnessDebt,
            @DecimalMin(value = "0.05") double agingVsFairnessDebt,
            AhpWeightCalculator.CalculationMethod method) {
    }

    public record AhpCalculationResponseDto(
            double urgencyWeight,
            double agingWeight,
            double fairnessDebtWeight,
            double weightSum,
            AhpWeightCalculator.CalculationMethod method,
            double[][] matrix,
            List<String> criteriaNames,
            ConsistencyAnalyzer.ConsistencyReport consistencyReport) {
    }

    public record SaveAhpProfileBody(
            String label,
            @DecimalMin(value = "0.05") double urgencyVsAging,
            @DecimalMin(value = "0.05") double urgencyVsFairnessDebt,
            @DecimalMin(value = "0.05") double agingVsFairnessDebt,
            AhpWeightCalculator.CalculationMethod method,
            boolean acknowledgeInconsistency) {
    }

    public record SaveCustomProfileBody(
            String label,
            double urgencyWeight,
            double agingWeight,
            double fairnessDebtWeight) {
    }

    public record ProfileNameBody(@NotBlank(message = "label must not be blank") String label) {
    }

    public record ApplyProfileBody(boolean activateAfasPolicy) {
    }

    public record ApplyAhpBody(
            @DecimalMin(value = "0.05") double urgencyVsAging,
            @DecimalMin(value = "0.05") double urgencyVsFairnessDebt,
            @DecimalMin(value = "0.05") double agingVsFairnessDebt,
            AhpWeightCalculator.CalculationMethod method,
            boolean acknowledgeInconsistency,
            boolean activateAfasPolicy) {
    }

    public record SimulationWorkloadSummaryDto(
            String workloadId,
            String title,
            String description,
            int resourceCount,
            int requestCount) {
    }

    public record PolicyComparisonRequestBody(
            @NotBlank(message = "workloadId must not be blank") String workloadId,
            List<String> policyIds,
            boolean includeActiveAfas,
            String extraWeightProfileId) {
    }

    public record PolicyComparisonMetricsDto(
            String targetName,
            String policyName,
            String weightSummary,
            int totalRequests,
            int requestsCompleted,
            int requestsWaiting,
            Double averageWaitingSeconds,
            Double maxWaitingSeconds,
            Double urgentResponseTimeSeconds,
            Double jainsFairnessIndex,
            Double resourceUtilizationRatio,
            double totalSimulationSpanSeconds,
            long totalBypasses,
            long totalDebtAccrued,
            int maxFairnessDebtObserved,
            int requestsWithDebtCount,
            Map<String, Long> allocationDistributionByCategory,
            Map<String, Long> allocationDistributionByResource) {
    }

    public record PolicyComparisonResponseDto(
            SimulationWorkloadSummaryDto workload,
            List<PolicyComparisonMetricsDto> results) {
    }

    public record ScenarioUrgencyPreviewBody(
            @NotBlank String domainId,
            @NotBlank String priorityTier) {
    }

    public record ScenarioDraftBody(
            String scenarioId,
            @NotBlank(message = "name must not be blank") String name,
            String description,
            @NotBlank(message = "domainId must not be blank") String domainId,
            List<ScenarioResourceEntry> resources,
            List<ScenarioRequestEntry> requests) {
    }

    public record ScenarioValidationResponseDto(
            boolean valid,
            List<String> errors,
            Map<String, String> evaluatedRequestUrgencies) {
    }

    public record ScenarioDuplicateBody(String name) {
    }

    public record ExperimentRunRequestBody(
            String experimentName,
            @NotBlank(message = "domainId must not be blank") String domainId,
            String scenarioSource,
            String scenarioId,
            @NotEmpty(message = "Select at least one scheduling policy") List<String> policyIds,
            @NotBlank(message = "resourceSelectionPolicyId must not be blank") String resourceSelectionPolicyId,
            @NotBlank(message = "weightProfileId must not be blank") String weightProfileId,
            @Min(1) long agingSaturationSeconds,
            @Min(1) int maxDebt,
            ExperimentMode mode,
            @Min(1) @Max(200) int repetitions,
            long randomSeed,
            @DecimalMin("0.0") @DecimalMax("1.0") double urgentThreshold,
            @Min(1) long starvationThresholdSeconds,
            @DecimalMin("0.0") @DecimalMax("0.90") double arrivalVariationRatio,
            @DecimalMin("0.0") @DecimalMax("0.90") double durationVariationRatio) {
    }

    public record PolicyRepetitionMetricsDto(
            int repetitionIndex,
            long repetitionSeed,
            int totalRequests,
            int completedRequests,
            int waitingRequests,
            Double averageWaitingSeconds,
            Double medianWaitingSeconds,
            Double p95WaitingSeconds,
            Double maxWaitingSeconds,
            Double averageTurnaroundSeconds,
            Double throughputPerHour,
            Double resourceUtilizationRatio,
            Double availableCapacityUtilizationRatio,
            Double urgentResponseTimeSeconds,
            int urgentRequestCount,
            int assignedUrgentCount,
            int starvationCount,
            Double jainsFairnessIndex,
            double simulationSpanSeconds,
            long totalBypasses,
            long totalDebtAccrued,
            double averageFairnessDebt,
            int maxFairnessDebt,
            int compatibilityFailureCount) {
    }

    public record PolicyAggregateMetricsDto(
            MetricAggregateStats averageWaitingSeconds,
            MetricAggregateStats medianWaitingSeconds,
            MetricAggregateStats p95WaitingSeconds,
            MetricAggregateStats maxWaitingSeconds,
            MetricAggregateStats averageTurnaroundSeconds,
            MetricAggregateStats throughputPerHour,
            MetricAggregateStats resourceUtilizationRatio,
            MetricAggregateStats availableCapacityUtilizationRatio,
            MetricAggregateStats urgentResponseTimeSeconds,
            MetricAggregateStats starvationCount,
            MetricAggregateStats jainsFairnessIndex,
            MetricAggregateStats totalBypasses,
            MetricAggregateStats totalDebtAccrued) {
    }

    public record PolicyExperimentMetricsDto(
            String policyId,
            String policyName,
            String weightSummary,
            int totalRequests,
            int completedRequests,
            int waitingRequests,
            Double averageWaitingSeconds,
            Double medianWaitingSeconds,
            Double p95WaitingSeconds,
            Double maxWaitingSeconds,
            Double averageTurnaroundSeconds,
            Double throughputPerHour,
            Double resourceUtilizationRatio,
            Double availableCapacityUtilizationRatio,
            Double urgentResponseTimeSeconds,
            int urgentRequestCount,
            int assignedUrgentCount,
            int starvationCount,
            Double jainsFairnessIndex,
            double simulationSpanSeconds,
            long totalBypasses,
            long totalDebtAccrued,
            double averageFairnessDebt,
            int maxFairnessDebt,
            Map<String, Integer> fairnessDebtDistribution,
            Map<String, Integer> waitingTimeDistribution,
            Map<String, Long> allocationDistributionByCategory,
            List<ResourceAnalytics> resourceAnalytics,
            int compatibilityFailureCount,
            List<PolicyRepetitionMetricsDto> repetitionResults,
            PolicyAggregateMetricsDto aggregateMetrics) {
    }

    public record ExperimentReportDto(
            String experimentId,
            String experimentName,
            Instant executedAt,
            ExperimentConfig config,
            String workloadSummary,
            List<PolicyExperimentMetricsDto> policyResults,
            List<String> observations,
            String percentileMethodology,
            String jainsFairnessDefinition) {
    }

    public record SaveExperimentFromJobBody(String jobId, ExperimentReportDto report) {
    }

    public record SweepRequestBody(
            String sweepName,
            @NotBlank(message = "domainId must not be blank") String domainId,
            String scenarioSource,
            String scenarioId,
            @NotNull ParameterSweepType sweepType,
            WeightCriterion primaryWeightCriterion,
            List<Double> singleWeightValues,
            double weightGridStep,
            List<Double> arrivalLoadMultipliers,
            List<Integer> resourceCapacities,
            List<Double> durationMultipliers,
            int offlineResourceCount,
            @NotEmpty List<String> policyIds,
            @NotBlank String resourceSelectionPolicyId,
            @NotBlank String baseWeightProfileId,
            long agingSaturationSeconds,
            int maxDebt,
            ExperimentMode mode,
            int repetitions,
            long randomSeed,
            double urgentThreshold,
            long starvationThresholdSeconds,
            double arrivalVariationRatio,
            double durationVariationRatio,
            int maxCombinations,
            boolean includeThroughputInPareto) {
    }

    public record SweepValidationResponseDto(
            boolean valid,
            List<String> errors,
            List<String> warnings,
            List<ParameterCombination> combinations,
            int totalPolicyExecutions) {
    }

    public record CombinationResultDto(
            ParameterCombination combination,
            ExperimentReportDto experimentReport) {
    }

    public record ParetoCandidateDto(
            int combinationIndex,
            String combinationLabel,
            String policyId,
            String policyName,
            Double averageWaitingSeconds,
            Double p95WaitingSeconds,
            int starvationCount,
            Double jainsFairnessIndex,
            Double throughputPerHour,
            Double availableUtilizationRatio,
            boolean paretoEfficient,
            String dominanceSummary) {
    }

    public record ParameterSweepReportDto(
            String sweepId,
            String sweepName,
            Instant executedAt,
            ParameterSweepConfig config,
            boolean partialDueToCancellation,
            List<CombinationResultDto> combinationResults,
            List<ParetoCandidateDto> paretoCandidates,
            List<String> insights) {
    }

    public record HeatmapRequestBody(
            String sweepId,
            String jobId,
            @NotBlank String policyId,
            @NotBlank String metric) {
    }

    public record HeatmapResponseDto(
            String title,
            String xAxisLabel,
            String yAxisLabel,
            List<String> xLabels,
            List<String> yLabels,
            Double[][] values,
            Integer[][] combinationIndices,
            double minVal,
            double maxVal,
            boolean higherIsBetter) {
    }

    public record SaveSweepFromJobBody(@NotBlank String jobId) {
    }

    public record JobSubmissionDto(String jobId, String kind, String status) {
    }

    public record JobStatusDto(
            String jobId,
            String kind,
            String status,
            double fractionComplete,
            String statusMessage,
            String errorMessage,
            ExperimentReportDto experimentResult,
            ParameterSweepReportDto sweepResult) {
    }

    public record SyllabusModuleDto(String id, String title) {
    }

    public record ConceptsSyllabusResponseDto(
            List<SyllabusModuleDto> modules,
            List<WebComponentDescriptor> components) {
    }

    public record SourceExcerptDto(
            String componentId,
            String title,
            String sourceRelativePath,
            String anchorSignature,
            String excerpt) {
    }

    public record AfasSandboxBody(
            double u,
            double a,
            double f,
            double wU,
            double wA,
            double wF) {
    }

    public record AfasSandboxResponseDto(
            double score,
            double urgencyTerm,
            double agingTerm,
            double fairnessTerm,
            String formula) {
    }

    public record ConceptsTopicsResponseDto(List<ConceptCatalog.ConceptTopic> topics) {
    }
}
