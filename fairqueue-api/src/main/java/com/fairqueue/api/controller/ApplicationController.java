package com.fairqueue.api.controller;

import com.fairqueue.api.dto.ApiDtos.ApplicationConfigurationDto;
import com.fairqueue.api.dto.ApiDtos.ApplicationStatusDto;
import com.fairqueue.api.dto.ApiDtos.DomainSummaryDto;
import com.fairqueue.api.dto.ApiDtos.PolicyOptionDto;
import com.fairqueue.api.dto.ApiDtos.UpdatePoliciesRequest;
import com.fairqueue.api.dto.DtoMapper;
import com.fairqueue.app.service.FairQueueApplicationService;
import com.fairqueue.app.service.PolicyCatalog;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

/**
 * Exposes global application status, configuration catalogs, policy switching,
 * sample loading, and operational queue resets.
 */
@RestController
@RequestMapping("/api/v1/application")
public class ApplicationController {

    private final FairQueueApplicationService appService;

    public ApplicationController(FairQueueApplicationService appService) {
        this.appService = appService;
    }

    @GetMapping("/status")
    public ApplicationStatusDto status() {
        return DtoMapper.toApplicationStatus(appService);
    }

    @GetMapping("/configuration")
    public ApplicationConfigurationDto configuration() {
        List<PolicyOptionDto> schedulingPolicies = Arrays.stream(PolicyCatalog.SchedulingPolicyOption.values())
                .map(opt -> new PolicyOptionDto(opt.name(), opt.createPolicy().getName(), opt.getDisplayName()))
                .toList();

        List<PolicyOptionDto> resourceStrategies = Arrays.stream(PolicyCatalog.ResourcePolicyOption.values())
                .map(opt -> new PolicyOptionDto(opt.name(), opt.createPolicy().getName(), opt.getDisplayName()))
                .toList();

        List<DomainSummaryDto> domains = appService.listDomainProfiles().stream()
                .map(d -> DtoMapper.toDomainSummary(
                        d,
                        appService.getDomainConfigOverride(d.getDomainId()).isPresent()))
                .toList();

        return new ApplicationConfigurationDto(
                schedulingPolicies,
                resourceStrategies,
                domains,
                appService.getAppSettings(),
                appService.getRecoveryWarnings());
    }

    @PutMapping("/policies")
    public ApplicationStatusDto updatePolicies(@RequestBody(required = false) UpdatePoliciesRequest body) {
        if (body != null) {
            if (body.schedulingPolicyId() != null && !body.schedulingPolicyId().isBlank()) {
                PolicyCatalog.SchedulingPolicyOption sched = PolicyCatalog.SchedulingPolicyOption
                        .fromPolicyName(body.schedulingPolicyId())
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Unknown scheduling policy: '" + body.schedulingPolicyId() + "'"));
                appService.setSchedulingPolicy(sched);
            }
            if (body.resourceSelectionPolicyId() != null && !body.resourceSelectionPolicyId().isBlank()) {
                PolicyCatalog.ResourcePolicyOption res = PolicyCatalog.ResourcePolicyOption
                        .fromPolicyName(body.resourceSelectionPolicyId())
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Unknown resource selection policy: '" + body.resourceSelectionPolicyId() + "'"));
                appService.setResourceSelectionPolicy(res);
            }
        }
        return DtoMapper.toApplicationStatus(appService);
    }

    @PostMapping("/sample")
    public ApplicationStatusDto loadSample() {
        appService.loadIllustrativeSample();
        return DtoMapper.toApplicationStatus(appService);
    }

    @PostMapping("/reset")
    public ApplicationStatusDto reset() {
        appService.resetSession();
        return DtoMapper.toApplicationStatus(appService);
    }
}
