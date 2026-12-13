package com.fairqueue.api.controller;

import com.fairqueue.api.dto.ApiDtos.PolicyComparisonMetricsDto;
import com.fairqueue.api.dto.ApiDtos.PolicyComparisonRequestBody;
import com.fairqueue.api.dto.ApiDtos.PolicyComparisonResponseDto;
import com.fairqueue.api.dto.ApiDtos.ScenarioDraftBody;
import com.fairqueue.api.dto.ApiDtos.ScenarioDuplicateBody;
import com.fairqueue.api.dto.ApiDtos.ScenarioUrgencyPreviewBody;
import com.fairqueue.api.dto.ApiDtos.ScenarioValidationResponseDto;
import com.fairqueue.api.dto.ApiDtos.SimulationWorkloadSummaryDto;
import com.fairqueue.api.dto.DtoMapper;
import com.fairqueue.api.error.ResourceNotFoundException;
import com.fairqueue.app.service.FairQueueApplicationService;
import com.fairqueue.app.service.PolicyCatalog;
import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.integration.DomainUrgencyResult;
import com.fairqueue.simulation.CustomScenario;
import com.fairqueue.simulation.PolicyComparisonMetrics;
import com.fairqueue.simulation.PolicyComparisonTarget;
import com.fairqueue.simulation.ScenarioValidationResult;
import com.fairqueue.simulation.SimulationWorkload;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST endpoints for identical-workload policy comparison simulations and
 * custom scenario authoring, validation, and persistence.
 */
@RestController
@RequestMapping("/api/v1")
public class SimulationAndScenarioController {

    public record WorkloadsListResponse(List<SimulationWorkloadSummaryDto> workloads) {
    }

    public record ScenariosListResponse(List<CustomScenario> scenarios) {
    }

    private final FairQueueApplicationService appService;

    public SimulationAndScenarioController(FairQueueApplicationService appService) {
        this.appService = appService;
    }

    @GetMapping("/simulations/workloads")
    public WorkloadsListResponse listWorkloads() {
        List<SimulationWorkloadSummaryDto> items = new ArrayList<>();
        SimulationWorkload stress = FairQueueApplicationService.createContentionStressWorkload();
        items.add(toWorkloadSummary(stress));
        for (DomainProfile domain : appService.listDomainProfiles()) {
            items.add(toWorkloadSummary(SimulationWorkload.fromDomainProfile(domain)));
        }
        return new WorkloadsListResponse(items);
    }

    @PostMapping("/simulations/compare")
    public PolicyComparisonResponseDto comparePolicies(@Valid @RequestBody PolicyComparisonRequestBody body) {
        SimulationWorkload workload = resolveWorkload(body.workloadId());
        List<PolicyComparisonTarget> targets = new ArrayList<>();

        List<String> requestedPolicyIds = (body.policyIds() == null || body.policyIds().isEmpty())
                ? List.of("FCFS", "STATIC_PRIORITY", "AGING_ONLY", "AGING_DEBT")
                : body.policyIds();

        for (String policyId : requestedPolicyIds) {
            if ("FAIRQUEUE_AFAS".equalsIgnoreCase(policyId)) {
                continue;
            }
            PolicyCatalog.SchedulingPolicyOption opt = PolicyCatalog.SchedulingPolicyOption
                    .fromPolicyName(policyId)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown scheduling policy: '" + policyId + "'"));
            targets.add(new PolicyComparisonTarget(opt.getDisplayName(), opt.createPolicy()));
        }

        if (body.includeActiveAfas() || requestedPolicyIds.stream().anyMatch("FAIRQUEUE_AFAS"::equalsIgnoreCase)) {
            WeightProfile activeWeights = appService.getProfile().getWeightProfile();
            targets.add(new PolicyComparisonTarget(
                    "FairQueue AFAS (Active: " + activeWeights.getLabel() + ")",
                    new com.fairqueue.core.algorithm.FairQueuePolicy(),
                    activeWeights));
        }

        if (body.extraWeightProfileId() != null && !body.extraWeightProfileId().isBlank()) {
            WeightProfile extra = appService.findStoredWeightProfile(body.extraWeightProfileId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Unknown weight profile ID: '" + body.extraWeightProfileId() + "'"))
                    .profile();
            targets.add(new PolicyComparisonTarget(
                    "FairQueue AFAS (" + extra.getLabel() + ")",
                    new com.fairqueue.core.algorithm.FairQueuePolicy(),
                    extra));
        }

        List<PolicyComparisonMetrics> rawResults = appService.runPolicyComparison(workload, targets);
        List<PolicyComparisonMetricsDto> dtos = new ArrayList<>(rawResults.size());
        com.fairqueue.simulation.ExperimentRunner expRunner = new com.fairqueue.simulation.ExperimentRunner();
        for (int i = 0; i < rawResults.size(); i++) {
            PolicyComparisonMetrics raw = rawResults.get(i);
            PolicyComparisonTarget target = targets.get(i);
            com.fairqueue.core.config.QueueProfile effective = target.resolveProfile(workload.getBaseProfile());
            WeightProfile wp = effective.getWeightProfile();
            com.fairqueue.simulation.ExperimentConfig expCfg = new com.fairqueue.simulation.ExperimentConfig(
                    "cmp-" + i,
                    "Comparison Supplemental",
                    workload.getWorkloadId(),
                    workload.getTitle(),
                    workload.getWorkloadId(),
                    workload.getTitle(),
                    List.of(target.getTargetName()),
                    effective.getResourceSelectionPolicy().getName(),
                    wp.getProfileId(),
                    wp.getLabel(),
                    wp.getUrgencyWeight(),
                    wp.getAgingWeight(),
                    wp.getFairnessDebtWeight(),
                    effective.getAgingPolicyConfig().getAgingSaturationTime().toSeconds(),
                    effective.getFairnessPolicyConfig().getMaxDebt(),
                    1,
                    42L);
            com.fairqueue.simulation.ExperimentReport rep = expRunner.execute(
                    expCfg,
                    workload,
                    List.of(new com.fairqueue.simulation.ExperimentRunner.PolicyEntry(
                            target.getTargetName(),
                            target::getSchedulingPolicy)),
                    effective.getResourceSelectionPolicy(),
                    wp,
                    null,
                    null);
            Double urgentWait = rep.policyResults().isEmpty()
                    ? null
                    : rep.policyResults().getFirst().getUrgentResponseTimeSeconds().orElse(null);
            Double jain = rep.policyResults().isEmpty()
                    ? null
                    : rep.policyResults().getFirst().getJainsFairnessIndex().orElse(null);
            dtos.add(DtoMapper.toPolicyComparisonMetricsDto(raw, urgentWait, jain));
        }

        return new PolicyComparisonResponseDto(toWorkloadSummary(workload), dtos);
    }

    @GetMapping("/scenarios")
    public ScenariosListResponse listScenarios() {
        return new ScenariosListResponse(appService.getSavedScenarios());
    }

    @GetMapping("/scenarios/sample/{domainId}")
    public CustomScenario sampleScenarioDraft(@PathVariable("domainId") String domainId) {
        DomainProfile domain = requireDomain(domainId);
        return CustomScenario.fromDomainSample(
                "draft-" + domain.getDomainId() + "-" + UUID.randomUUID().toString().substring(0, 6),
                domain.getDomainName() + " Sample Scenario",
                domain);
    }

    @PostMapping("/scenarios/urgency-preview")
    public DomainUrgencyResult previewUrgency(@Valid @RequestBody ScenarioUrgencyPreviewBody body) {
        DomainProfile domain = requireDomain(body.domainId());
        return appService.previewDomainUrgency(domain, body.priorityTier());
    }

    @PostMapping("/scenarios/validate")
    public ScenarioValidationResponseDto validateScenario(@Valid @RequestBody ScenarioDraftBody body) {
        DomainProfile domain = requireDomain(body.domainId());
        CustomScenario candidate = toCustomScenario(body, "draft-validate");
        ScenarioValidationResult res = appService.validateScenario(candidate, domain);
        Map<String, String> evaluatedUrgencies = new java.util.LinkedHashMap<>();
        if (body.requests() != null) {
            for (var req : body.requests()) {
                try {
                    DomainUrgencyResult u = appService.previewDomainUrgency(domain, req.priorityTier());
                    evaluatedUrgencies.put(req.requestId(),
                            String.format("%.2f (%s)", u.getNormalizedUrgency(), u.getUrgencyCategory()));
                } catch (Exception ignored) {
                    evaluatedUrgencies.put(req.requestId(), "Invalid tier");
                }
            }
        }
        return new ScenarioValidationResponseDto(
                res.valid(),
                res.errors(),
                evaluatedUrgencies);
    }

    @PostMapping("/scenarios")
    public ResponseEntity<CustomScenario> createScenario(@Valid @RequestBody ScenarioDraftBody body) {
        DomainProfile domain = requireDomain(body.domainId());
        String scenarioId = (body.scenarioId() == null || body.scenarioId().isBlank())
                ? "scenario-" + UUID.randomUUID().toString().substring(0, 8)
                : body.scenarioId().trim();
        CustomScenario scenario = toCustomScenario(body, scenarioId);
        ScenarioValidationResult validation = appService.validateScenario(scenario, domain);
        if (!validation.valid()) {
            throw new IllegalArgumentException(String.join("; ", validation.errors()));
        }
        appService.saveScenario(scenario);
        return ResponseEntity.status(HttpStatus.CREATED).body(scenario);
    }

    @PutMapping("/scenarios/{id}")
    public CustomScenario updateScenario(
            @PathVariable("id") String scenarioId,
            @Valid @RequestBody ScenarioDraftBody body) {
        appService.findScenarioById(scenarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown scenario ID: '" + scenarioId + "'"));
        DomainProfile domain = requireDomain(body.domainId());
        CustomScenario updated = toCustomScenario(body, scenarioId);
        ScenarioValidationResult validation = appService.validateScenario(updated, domain);
        if (!validation.valid()) {
            throw new IllegalArgumentException(String.join("; ", validation.errors()));
        }
        appService.saveScenario(updated);
        return updated;
    }

    @PostMapping("/scenarios/{id}/duplicate")
    public ResponseEntity<CustomScenario> duplicateScenario(
            @PathVariable("id") String scenarioId,
            @RequestBody(required = false) ScenarioDuplicateBody body) {
        CustomScenario source = appService.findScenarioById(scenarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown scenario ID: '" + scenarioId + "'"));
        String copyName = (body != null && body.name() != null && !body.name().isBlank())
                ? body.name().trim()
                : source.name() + " (Copy)";
        String copyId = "scenario-" + UUID.randomUUID().toString().substring(0, 8);
        CustomScenario copy = appService.duplicateScenario(source, copyId, copyName);
        return ResponseEntity.status(HttpStatus.CREATED).body(copy);
    }

    @DeleteMapping("/scenarios/{id}")
    public Map<String, Object> deleteScenario(@PathVariable("id") String scenarioId) {
        appService.findScenarioById(scenarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown scenario ID: '" + scenarioId + "'"));
        appService.deleteScenario(scenarioId);
        return Map.of("deleted", true, "scenarioId", scenarioId);
    }

    private SimulationWorkload resolveWorkload(String workloadId) {
        if ("contention-stress".equalsIgnoreCase(workloadId)) {
            return FairQueueApplicationService.createContentionStressWorkload();
        }
        return appService.findDomainProfile(workloadId)
                .map(SimulationWorkload::fromDomainProfile)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown workload ID: '" + workloadId + "'"));
    }

    private DomainProfile requireDomain(String domainId) {
        return appService.findDomainProfile(domainId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown domain ID: '" + domainId + "'"));
    }

    private static CustomScenario toCustomScenario(ScenarioDraftBody body, String scenarioId) {
        Instant now = Instant.now();
        return new CustomScenario(
                scenarioId,
                body.name().trim(),
                body.description() == null ? "" : body.description().trim(),
                body.domainId(),
                body.resources() == null ? List.of() : body.resources(),
                body.requests() == null ? List.of() : body.requests(),
                now,
                now);
    }

    private static SimulationWorkloadSummaryDto toWorkloadSummary(SimulationWorkload w) {
        return new SimulationWorkloadSummaryDto(
                w.getWorkloadId(),
                w.getTitle(),
                w.getDescription(),
                w.getResources().size(),
                w.getRequests().size());
    }
}
