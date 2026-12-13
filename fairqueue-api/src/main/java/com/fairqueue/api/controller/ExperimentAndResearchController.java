package com.fairqueue.api.controller;

import com.fairqueue.api.dto.ApiDtos.ExperimentReportDto;
import com.fairqueue.api.dto.ApiDtos.ExperimentRunRequestBody;
import com.fairqueue.api.dto.ApiDtos.HeatmapRequestBody;
import com.fairqueue.api.dto.ApiDtos.HeatmapResponseDto;
import com.fairqueue.api.dto.ApiDtos.JobStatusDto;
import com.fairqueue.api.dto.ApiDtos.JobSubmissionDto;
import com.fairqueue.api.dto.ApiDtos.ParameterSweepReportDto;
import com.fairqueue.api.dto.ApiDtos.SaveSweepFromJobBody;
import com.fairqueue.api.dto.ApiDtos.SweepRequestBody;
import com.fairqueue.api.dto.ApiDtos.SweepValidationResponseDto;
import com.fairqueue.api.dto.DtoMapper;
import com.fairqueue.api.error.ResourceNotFoundException;
import com.fairqueue.api.service.AsyncJobService;
import com.fairqueue.api.service.ResearchMetric;
import com.fairqueue.app.service.FairQueueApplicationService;
import com.fairqueue.app.service.PolicyCatalog;
import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.config.ResourceSelectionPolicy;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.simulation.CustomScenario;
import com.fairqueue.simulation.ExperimentConfig;
import com.fairqueue.simulation.ExperimentMode;
import com.fairqueue.simulation.ExperimentReport;
import com.fairqueue.simulation.ExperimentRunner;
import com.fairqueue.simulation.SimulationWorkload;
import com.fairqueue.simulation.sweep.HeatmapMatrixData;
import com.fairqueue.simulation.sweep.ParameterSweepCombinationResult;
import com.fairqueue.simulation.sweep.ParameterSweepConfig;
import com.fairqueue.simulation.sweep.ParameterSweepReport;
import com.fairqueue.simulation.sweep.SweepValidationResult;
import com.fairqueue.simulation.sweep.WeightCriterion;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * REST endpoints for asynchronous controlled experiments, saved experiment reports,
 * multi-dimensional parameter sweeps, Java 2D heatmap generation, job polling/cancellation,
 * and binary CSV/PDF exports.
 */
@RestController
@RequestMapping("/api/v1")
public class ExperimentAndResearchController {

    public record ExperimentsListResponse(List<ExperimentReportDto> experiments) {
    }

    public record SweepsListResponse(List<ParameterSweepReportDto> sweeps) {
    }

    public record TransientExperimentRef(String jobId, Integer combinationIndex) {
    }

    public record SaveExperimentRequest(String jobId, Integer combinationIndex) {
    }

    private final FairQueueApplicationService appService;
    private final AsyncJobService jobService;

    public ExperimentAndResearchController(
            FairQueueApplicationService appService,
            AsyncJobService jobService) {
        this.appService = appService;
        this.jobService = jobService;
    }

    // ---- Experiments ----

    @PostMapping("/experiments/jobs")
    public ResponseEntity<JobSubmissionDto> submitExperiment(@Valid @RequestBody ExperimentRunRequestBody body) {
        DomainProfile domain = requireDomain(body.domainId());
        WorkloadResolution resolved = resolveWorkload(domain, body.scenarioSource(), body.scenarioId());
        List<ExperimentRunner.PolicyEntry> policyEntries = resolvePolicyEntries(body.policyIds());
        ResourceSelectionPolicy resourcePolicy = resolveResourcePolicy(body.resourceSelectionPolicyId());
        WeightProfile weightProfile = resolveWeightProfile(body.weightProfileId());

        String expId = "exp-" + UUID.randomUUID().toString().substring(0, 8);
        String expName = (body.experimentName() == null || body.experimentName().isBlank())
                ? domain.getDomainName() + " Experiment"
                : body.experimentName().trim();

        ExperimentConfig config = new ExperimentConfig(
                expId,
                expName,
                domain.getDomainId(),
                domain.getDomainName(),
                resolved.scenarioId(),
                resolved.scenarioName(),
                body.policyIds(),
                body.resourceSelectionPolicyId(),
                weightProfile.getProfileId(),
                weightProfile.getLabel(),
                weightProfile.getUrgencyWeight(),
                weightProfile.getAgingWeight(),
                weightProfile.getFairnessDebtWeight(),
                body.agingSaturationSeconds(),
                body.maxDebt(),
                body.repetitions(),
                body.randomSeed(),
                body.mode() == null ? ExperimentMode.DETERMINISTIC : body.mode(),
                body.urgentThreshold(),
                body.starvationThresholdSeconds(),
                body.arrivalVariationRatio(),
                body.durationVariationRatio());

        AsyncJobService.JobState job = jobService.submitExperiment(
                config, resolved.workload(), policyEntries, resourcePolicy, weightProfile);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(new JobSubmissionDto(job.getJobId(), job.getKind().name(), job.getStatus().name()));
    }

    @GetMapping("/experiments")
    public ExperimentsListResponse listExperiments() {
        List<ExperimentReportDto> items = appService.getSavedExperiments().stream()
                .map(DtoMapper::toExperimentReportDto)
                .toList();
        return new ExperimentsListResponse(items);
    }

    @GetMapping("/experiments/{id}")
    public ExperimentReportDto getExperiment(@PathVariable("id") String experimentId) {
        ExperimentReport report = appService.findExperimentById(experimentId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown experiment ID: '" + experimentId + "'"));
        return DtoMapper.toExperimentReportDto(report);
    }

    @PostMapping("/experiments")
    public ResponseEntity<ExperimentReportDto> saveExperiment(@RequestBody SaveExperimentRequest body) {
        if (body == null || body.jobId() == null || body.jobId().isBlank()) {
            throw new IllegalArgumentException("jobId is required to save an experiment report.");
        }
        ExperimentReport report = resolveExperimentFromJob(body.jobId(), body.combinationIndex());
        appService.saveExperimentReport(report);
        return ResponseEntity.status(HttpStatus.CREATED).body(DtoMapper.toExperimentReportDto(report));
    }

    @DeleteMapping("/experiments/{id}")
    public Map<String, Object> deleteExperiment(@PathVariable("id") String experimentId) {
        appService.findExperimentById(experimentId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown experiment ID: '" + experimentId + "'"));
        appService.deleteExperimentReport(experimentId);
        return Map.of("deleted", true, "experimentId", experimentId);
    }

    @GetMapping("/experiments/{id}/export/csv")
    public ResponseEntity<byte[]> exportExperimentCsv(@PathVariable("id") String experimentId) {
        ExperimentReport report = appService.findExperimentById(experimentId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown experiment ID: '" + experimentId + "'"));
        return csvResponse(
                appService.exportReportCsvBytes(report),
                DtoMapper.sanitizeFilename(report.experimentName(), "experiment-report") + ".csv");
    }

    @GetMapping("/experiments/{id}/export/pdf")
    public ResponseEntity<byte[]> exportExperimentPdf(@PathVariable("id") String experimentId) {
        ExperimentReport report = appService.findExperimentById(experimentId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown experiment ID: '" + experimentId + "'"));
        return pdfResponse(
                appService.exportReportPdfBytes(report),
                DtoMapper.sanitizeFilename(report.experimentName(), "experiment-report") + ".pdf");
    }

    @PostMapping("/experiments/export/csv")
    public ResponseEntity<byte[]> exportTransientExperimentCsv(@RequestBody TransientExperimentRef body) {
        ExperimentReport report = resolveExperimentFromJob(body.jobId(), body.combinationIndex());
        return csvResponse(
                appService.exportReportCsvBytes(report),
                DtoMapper.sanitizeFilename(report.experimentName(), "experiment-report") + ".csv");
    }

    @PostMapping("/experiments/export/pdf")
    public ResponseEntity<byte[]> exportTransientExperimentPdf(@RequestBody TransientExperimentRef body) {
        ExperimentReport report = resolveExperimentFromJob(body.jobId(), body.combinationIndex());
        return pdfResponse(
                appService.exportReportPdfBytes(report),
                DtoMapper.sanitizeFilename(report.experimentName(), "experiment-report") + ".pdf");
    }

    // ---- Async Jobs ----

    @GetMapping("/jobs/{jobId}")
    public JobStatusDto getJobStatus(@PathVariable("jobId") String jobId) {
        AsyncJobService.JobState job = jobService.findJob(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown job ID: '" + jobId + "'"));
        return DtoMapper.toJobStatusDto(job);
    }

    @PostMapping("/jobs/{jobId}/cancel")
    public JobStatusDto cancelJob(@PathVariable("jobId") String jobId) {
        AsyncJobService.JobState job = jobService.findJob(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown job ID: '" + jobId + "'"));
        job.requestCancel();
        return DtoMapper.toJobStatusDto(job);
    }

    // ---- Research Parameter Sweeps ----

    @PostMapping("/research/sweeps/validate")
    public SweepValidationResponseDto validateSweep(@Valid @RequestBody SweepRequestBody body) {
        DomainProfile domain = requireDomain(body.domainId());
        WorkloadResolution resolved = resolveWorkload(domain, body.scenarioSource(), body.scenarioId());
        WeightProfile baseWeight = resolveWeightProfile(body.baseWeightProfileId());
        ParameterSweepConfig config = buildSweepConfig("sweep-preview", domain, resolved, baseWeight, body);
        SweepValidationResult res = appService.validateParameterSweep(
                config, resolved.workload().getResources().size());
        return new SweepValidationResponseDto(
                res.valid(),
                res.errors(),
                res.warnings(),
                res.combinations(),
                res.totalPolicyExecutions());
    }

    @PostMapping("/research/sweeps/jobs")
    public ResponseEntity<JobSubmissionDto> submitSweep(@Valid @RequestBody SweepRequestBody body) {
        DomainProfile domain = requireDomain(body.domainId());
        WorkloadResolution resolved = resolveWorkload(domain, body.scenarioSource(), body.scenarioId());
        WeightProfile baseWeight = resolveWeightProfile(body.baseWeightProfileId());
        List<ExperimentRunner.PolicyEntry> policyEntries = resolvePolicyEntries(body.policyIds());
        ResourceSelectionPolicy resourcePolicy = resolveResourcePolicy(body.resourceSelectionPolicyId());

        String sweepId = "sweep-" + UUID.randomUUID().toString().substring(0, 8);
        ParameterSweepConfig config = buildSweepConfig(sweepId, domain, resolved, baseWeight, body);
        SweepValidationResult validation = appService.validateParameterSweep(
                config, resolved.workload().getResources().size());
        if (!validation.valid()) {
            throw new IllegalArgumentException(String.join("; ", validation.errors()));
        }

        AsyncJobService.JobState job = jobService.submitResearchSweep(
                config,
                resolved.workload(),
                policyEntries,
                resourcePolicy,
                body.includeThroughputInPareto());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(new JobSubmissionDto(job.getJobId(), job.getKind().name(), job.getStatus().name()));
    }

    @PostMapping("/research/sweeps/heatmap")
    public HeatmapResponseDto buildHeatmap(@Valid @RequestBody HeatmapRequestBody body) {
        ParameterSweepReport report = resolveSweepReport(body.sweepId(), body.jobId());
        ResearchMetric metric;
        try {
            metric = ResearchMetric.valueOf(body.metric().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unsupported research metric: '" + body.metric() + "'");
        }
        HeatmapMatrixData matrix = HeatmapMatrixData.build(
                report, body.policyId(), metric.getLabel(), metric::extract);
        return DtoMapper.toHeatmapDto(matrix, metric.isHigherIsBetter());
    }

    @GetMapping("/research/sweeps")
    public SweepsListResponse listSweeps() {
        List<ParameterSweepReportDto> items = appService.getSavedResearchSweeps().stream()
                .map(DtoMapper::toSweepReportDto)
                .toList();
        return new SweepsListResponse(items);
    }

    @GetMapping("/research/sweeps/{id}")
    public ParameterSweepReportDto getSweep(@PathVariable("id") String sweepId) {
        ParameterSweepReport report = appService.findResearchSweepById(sweepId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown sweep ID: '" + sweepId + "'"));
        return DtoMapper.toSweepReportDto(report);
    }

    @PostMapping("/research/sweeps")
    public ResponseEntity<ParameterSweepReportDto> saveSweep(@Valid @RequestBody SaveSweepFromJobBody body) {
        ParameterSweepReport report = resolveSweepReport(null, body.jobId());
        appService.saveResearchSweep(report);
        return ResponseEntity.status(HttpStatus.CREATED).body(DtoMapper.toSweepReportDto(report));
    }

    @DeleteMapping("/research/sweeps/{id}")
    public Map<String, Object> deleteSweep(@PathVariable("id") String sweepId) {
        appService.findResearchSweepById(sweepId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown sweep ID: '" + sweepId + "'"));
        appService.deleteResearchSweep(sweepId);
        return Map.of("deleted", true, "sweepId", sweepId);
    }

    @GetMapping("/research/sweeps/{id}/export/csv")
    public ResponseEntity<byte[]> exportSweepCsv(@PathVariable("id") String sweepId) {
        ParameterSweepReport report = appService.findResearchSweepById(sweepId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown sweep ID: '" + sweepId + "'"));
        return csvResponse(
                appService.exportResearchCsvBytes(report),
                DtoMapper.sanitizeFilename(report.sweepName(), "research-sweep") + ".csv");
    }

    @GetMapping("/research/sweeps/{id}/export/pdf")
    public ResponseEntity<byte[]> exportSweepPdf(@PathVariable("id") String sweepId) {
        ParameterSweepReport report = appService.findResearchSweepById(sweepId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown sweep ID: '" + sweepId + "'"));
        return pdfResponse(
                appService.exportResearchPdfBytes(report),
                DtoMapper.sanitizeFilename(report.sweepName(), "research-sweep") + ".pdf");
    }

    @PostMapping("/research/sweeps/export/csv")
    public ResponseEntity<byte[]> exportTransientSweepCsv(@RequestBody SaveSweepFromJobBody body) {
        ParameterSweepReport report = resolveSweepReport(null, body.jobId());
        return csvResponse(
                appService.exportResearchCsvBytes(report),
                DtoMapper.sanitizeFilename(report.sweepName(), "research-sweep") + ".csv");
    }

    @PostMapping("/research/sweeps/export/pdf")
    public ResponseEntity<byte[]> exportTransientSweepPdf(@RequestBody SaveSweepFromJobBody body) {
        ParameterSweepReport report = resolveSweepReport(null, body.jobId());
        return pdfResponse(
                appService.exportResearchPdfBytes(report),
                DtoMapper.sanitizeFilename(report.sweepName(), "research-sweep") + ".pdf");
    }

    // ---- Helpers ----

    private record WorkloadResolution(SimulationWorkload workload, String scenarioId, String scenarioName) {
    }

    private DomainProfile requireDomain(String domainId) {
        return appService.findDomainProfile(domainId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown domain ID: '" + domainId + "'"));
    }

    private WorkloadResolution resolveWorkload(DomainProfile domain, String scenarioSource, String scenarioId) {
        if ("CONTENTION_STRESS".equalsIgnoreCase(scenarioSource)) {
            SimulationWorkload stress = FairQueueApplicationService.createContentionStressWorkload();
            return new WorkloadResolution(stress, stress.getWorkloadId(), stress.getTitle());
        }
        if ("CUSTOM".equalsIgnoreCase(scenarioSource) && scenarioId != null && !scenarioId.isBlank()) {
            CustomScenario custom = appService.findScenarioById(scenarioId)
                    .orElseThrow(() -> new ResourceNotFoundException("Unknown scenario ID: '" + scenarioId + "'"));
            return new WorkloadResolution(custom.toSimulationWorkload(domain), custom.scenarioId(), custom.name());
        }
        return new WorkloadResolution(
                SimulationWorkload.fromDomainProfile(domain),
                "domain-sample-" + domain.getDomainId(),
                domain.getDomainName() + " Illustrative Sample");
    }

    private List<ExperimentRunner.PolicyEntry> resolvePolicyEntries(List<String> policyIds) {
        return policyIds.stream()
                .map(id -> {
                    PolicyCatalog.SchedulingPolicyOption opt = PolicyCatalog.SchedulingPolicyOption
                            .fromPolicyName(id)
                            .orElseThrow(() -> new IllegalArgumentException("Unknown scheduling policy: '" + id + "'"));
                    return new ExperimentRunner.PolicyEntry(opt.name(), opt::createPolicy);
                })
                .toList();
    }

    private ResourceSelectionPolicy resolveResourcePolicy(String id) {
        return PolicyCatalog.ResourcePolicyOption.fromPolicyName(id)
                .orElseThrow(() -> new IllegalArgumentException("Unknown resource policy: '" + id + "'"))
                .createPolicy();
    }

    private WeightProfile resolveWeightProfile(String weightProfileId) {
        return appService.findStoredWeightProfile(weightProfileId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Unknown weight profile ID: '" + weightProfileId + "'"))
                .profile();
    }

    private ParameterSweepConfig buildSweepConfig(
            String sweepId,
            DomainProfile domain,
            WorkloadResolution resolved,
            WeightProfile baseWeight,
            SweepRequestBody body) {
        String sweepName = (body.sweepName() == null || body.sweepName().isBlank())
                ? domain.getDomainName() + " " + body.sweepType().name() + " Sweep"
                : body.sweepName().trim();
        return new ParameterSweepConfig(
                sweepId,
                sweepName,
                domain.getDomainId(),
                domain.getDomainName(),
                resolved.scenarioId(),
                resolved.scenarioName(),
                body.sweepType(),
                body.primaryWeightCriterion() == null ? WeightCriterion.URGENCY : body.primaryWeightCriterion(),
                body.singleWeightValues(),
                body.weightGridStep() <= 0 ? 0.20 : body.weightGridStep(),
                body.arrivalLoadMultipliers(),
                body.resourceCapacities(),
                body.durationMultipliers(),
                body.offlineResourceCount(),
                body.policyIds(),
                body.resourceSelectionPolicyId(),
                baseWeight.getProfileId(),
                baseWeight.getLabel(),
                baseWeight.getUrgencyWeight(),
                baseWeight.getAgingWeight(),
                baseWeight.getFairnessDebtWeight(),
                body.agingSaturationSeconds() <= 0 ? 300L : body.agingSaturationSeconds(),
                body.maxDebt() <= 0 ? 5 : body.maxDebt(),
                body.mode() == null ? ExperimentMode.DETERMINISTIC : body.mode(),
                body.repetitions() <= 0 ? 1 : body.repetitions(),
                body.randomSeed() <= 0 ? 42L : body.randomSeed(),
                body.urgentThreshold() <= 0 ? 0.75 : body.urgentThreshold(),
                body.starvationThresholdSeconds() <= 0 ? 300L : body.starvationThresholdSeconds(),
                body.arrivalVariationRatio(),
                body.durationVariationRatio(),
                body.maxCombinations() <= 0 ? ParameterSweepConfig.DEFAULT_MAX_COMBINATIONS : body.maxCombinations());
    }

    private ExperimentReport resolveExperimentFromJob(String jobId, Integer combinationIndex) {
        AsyncJobService.JobState job = jobService.findJob(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown job ID: '" + jobId + "'"));
        if (job.getKind() == AsyncJobService.JobKind.EXPERIMENT) {
            if (job.getExperimentResult() == null) {
                throw new IllegalStateException("Experiment job '" + jobId + "' has no completed result yet.");
            }
            return job.getExperimentResult();
        }
        ParameterSweepReport sweep = job.getSweepResult();
        if (sweep == null || sweep.combinationResults().isEmpty()) {
            throw new IllegalStateException("Research sweep job '" + jobId + "' has no combination results.");
        }
        int idx = combinationIndex == null ? 0 : combinationIndex;
        return sweep.combinationResults().stream()
                .filter(c -> c.combination().combinationIndex() == idx)
                .findFirst()
                .map(ParameterSweepCombinationResult::experimentReport)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Combination index " + idx + " not found in sweep job '" + jobId + "'"));
    }

    private ParameterSweepReport resolveSweepReport(String sweepId, String jobId) {
        if (sweepId != null && !sweepId.isBlank()) {
            return appService.findResearchSweepById(sweepId)
                    .orElseThrow(() -> new ResourceNotFoundException("Unknown sweep ID: '" + sweepId + "'"));
        }
        if (jobId != null && !jobId.isBlank()) {
            AsyncJobService.JobState job = jobService.findJob(jobId)
                    .orElseThrow(() -> new ResourceNotFoundException("Unknown job ID: '" + jobId + "'"));
            if (job.getSweepResult() == null) {
                throw new IllegalStateException("Sweep job '" + jobId + "' has no results available.");
            }
            return job.getSweepResult();
        }
        throw new IllegalArgumentException("Either sweepId or jobId must be provided.");
    }

    private static ResponseEntity<byte[]> csvResponse(byte[] bytes, String filename) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(bytes);
    }

    private static ResponseEntity<byte[]> pdfResponse(byte[] bytes, String filename) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }
}
