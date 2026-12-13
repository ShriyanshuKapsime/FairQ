package com.fairqueue.api.controller;

import com.fairqueue.api.dto.ApiDtos.ActivateDomainBody;
import com.fairqueue.api.dto.ApiDtos.AhpCalculateBody;
import com.fairqueue.api.dto.ApiDtos.AhpCalculationResponseDto;
import com.fairqueue.api.dto.ApiDtos.ApplicationStatusDto;
import com.fairqueue.api.dto.ApiDtos.ApplyAhpBody;
import com.fairqueue.api.dto.ApiDtos.ApplyProfileBody;
import com.fairqueue.api.dto.ApiDtos.DomainProfileDetailDto;
import com.fairqueue.api.dto.ApiDtos.DomainSummaryDto;
import com.fairqueue.api.dto.ApiDtos.ProfileNameBody;
import com.fairqueue.api.dto.ApiDtos.SaveAhpProfileBody;
import com.fairqueue.api.dto.ApiDtos.SaveCustomProfileBody;
import com.fairqueue.api.dto.ApiDtos.SaveDomainConfigBody;
import com.fairqueue.api.dto.ApiDtos.StoredWeightProfileDto;
import com.fairqueue.api.dto.DtoMapper;
import com.fairqueue.api.error.ResourceNotFoundException;
import com.fairqueue.app.service.FairQueueApplicationService;
import com.fairqueue.app.service.PolicyCatalog;
import com.fairqueue.core.ahp.AhpWeightCalculator;
import com.fairqueue.core.ahp.ConsistencyAnalyzer;
import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.simulation.persistence.DomainConfigRecord;
import com.fairqueue.simulation.persistence.StoredWeightProfile;
import com.fairqueue.simulation.persistence.WeightProfileOrigin;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST endpoints for multi-domain exploration, persistent domain configuration overrides,
 * AHP pairwise weight calculation, and weight profile management.
 */
@RestController
@RequestMapping("/api/v1")
public class DomainAndAhpController {

    public record DomainsListResponse(List<DomainSummaryDto> domains) {
    }

    public record WeightProfilesResponse(List<StoredWeightProfileDto> profiles) {
    }

    private final FairQueueApplicationService appService;

    public DomainAndAhpController(FairQueueApplicationService appService) {
        this.appService = appService;
    }

    @GetMapping("/domains")
    public DomainsListResponse listDomains() {
        List<DomainSummaryDto> items = appService.listDomainProfiles().stream()
                .map(d -> DtoMapper.toDomainSummary(
                        d,
                        appService.getDomainConfigOverride(d.getDomainId()).isPresent()))
                .toList();
        return new DomainsListResponse(items);
    }

    @GetMapping("/domains/active")
    public DomainProfileDetailDto activeDomain() {
        DomainProfile active = appService.getActiveDomainProfile()
                .orElseGet(() -> appService.listDomainProfiles().getFirst());
        return toDomainDetail(active);
    }

    @PostMapping("/domains/activate")
    public ApplicationStatusDto activateDomain(@Valid @RequestBody ActivateDomainBody body) {
        DomainProfile domain = requireDomain(body.domainId());
        appService.switchDomain(domain, body.loadSampleScenario());
        return DtoMapper.toApplicationStatus(appService);
    }

    @GetMapping("/domains/{id}/profile")
    public DomainProfileDetailDto getDomainProfile(@PathVariable("id") String domainId) {
        return toDomainDetail(requireDomain(domainId));
    }

    @PutMapping("/domains/{id}/configuration")
    public DomainProfileDetailDto saveDomainConfiguration(
            @PathVariable("id") String domainId,
            @Valid @RequestBody SaveDomainConfigBody body) {
        DomainProfile domain = requireDomain(domainId);
        // Validate policy & weight IDs exist before persisting
        PolicyCatalog.SchedulingPolicyOption.fromPolicyName(body.defaultSchedulingPolicyId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown scheduling policy: '" + body.defaultSchedulingPolicyId() + "'"));
        PolicyCatalog.ResourcePolicyOption.fromPolicyName(body.defaultResourcePolicyId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown resource policy: '" + body.defaultResourcePolicyId() + "'"));
        appService.findStoredWeightProfile(body.weightProfileId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Unknown weight profile ID: '" + body.weightProfileId() + "'"));

        DomainConfigRecord record = new DomainConfigRecord(
                domain.getDomainId(),
                body.agingSaturationSeconds(),
                body.maxDebt(),
                body.debtIncrementStep(),
                body.defaultSchedulingPolicyId(),
                body.defaultResourcePolicyId(),
                body.weightProfileId());
        appService.saveDomainConfiguration(record);
        return toDomainDetail(domain);
    }

    @DeleteMapping("/domains/{id}/configuration")
    public DomainProfileDetailDto resetDomainConfiguration(@PathVariable("id") String domainId) {
        DomainProfile domain = requireDomain(domainId);
        appService.resetDomainConfiguration(domain.getDomainId());
        return toDomainDetail(domain);
    }

    @PostMapping("/ahp/calculate")
    public AhpCalculationResponseDto calculateAhp(@Valid @RequestBody AhpCalculateBody body) {
        AhpWeightCalculator.CalculationMethod method = body.method() == null
                ? AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR
                : body.method();
        WeightProfile computed = appService.computeAhpProfile(
                "ahp-preview",
                "1.0.0",
                "AHP Preview",
                body.urgencyVsAging(),
                body.urgencyVsFairnessDebt(),
                body.agingVsFairnessDebt(),
                method,
                false);
        return DtoMapper.toAhpCalculationResponse(computed);
    }

    @GetMapping("/weights/profiles")
    public WeightProfilesResponse listWeightProfiles() {
        List<StoredWeightProfileDto> items = appService.getStoredWeightProfiles().stream()
                .map(DtoMapper::toStoredWeightProfile)
                .toList();
        return new WeightProfilesResponse(items);
    }

    @PostMapping("/weights/profiles/ahp")
    public ResponseEntity<StoredWeightProfileDto> saveAhpProfile(@Valid @RequestBody SaveAhpProfileBody body) {
        AhpWeightCalculator.CalculationMethod method = body.method() == null
                ? AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR
                : body.method();
        String label = (body.label() == null || body.label().isBlank())
                ? "AHP Profile " + Instant.now().getEpochSecond()
                : body.label().trim();
        String profileId = "ahp-" + UUID.randomUUID().toString().substring(0, 8);

        WeightProfile computed = appService.computeAhpProfile(
                profileId,
                "1.0.0",
                label,
                body.urgencyVsAging(),
                body.urgencyVsFairnessDebt(),
                body.agingVsFairnessDebt(),
                method,
                false);

        ConsistencyAnalyzer.ConsistencyReport cr = computed.getConsistencyReport().orElseThrow();
        if (cr.warningTriggered() && !body.acknowledgeInconsistency()) {
            throw new IllegalArgumentException(
                    "Consistency ratio CR=" + String.format("%.4f", cr.consistencyRatio())
                            + " >= 0.10. Set acknowledgeInconsistency=true to save.");
        }

        StoredWeightProfile stored = new StoredWeightProfile(computed, WeightProfileOrigin.AHP_GENERATED);
        appService.saveStoredWeightProfile(stored);
        return ResponseEntity.status(HttpStatus.CREATED).body(DtoMapper.toStoredWeightProfile(stored));
    }

    @PostMapping("/weights/profiles/custom")
    public ResponseEntity<StoredWeightProfileDto> saveCustomProfile(@Valid @RequestBody SaveCustomProfileBody body) {
        String label = (body.label() == null || body.label().isBlank())
                ? "Custom Profile " + Instant.now().getEpochSecond()
                : body.label().trim();
        String profileId = "custom-" + UUID.randomUUID().toString().substring(0, 8);
        WeightProfile custom = WeightProfile.of(
                profileId,
                "1.0.0",
                label,
                body.urgencyWeight(),
                body.agingWeight(),
                body.fairnessDebtWeight(),
                Instant.now(),
                false);
        StoredWeightProfile stored = new StoredWeightProfile(custom, WeightProfileOrigin.USER_CUSTOM);
        appService.saveStoredWeightProfile(stored);
        return ResponseEntity.status(HttpStatus.CREATED).body(DtoMapper.toStoredWeightProfile(stored));
    }

    @PostMapping("/weights/profiles/{id}/duplicate")
    public ResponseEntity<StoredWeightProfileDto> duplicateProfile(
            @PathVariable("id") String profileId,
            @RequestBody(required = false) ProfileNameBody body) {
        StoredWeightProfile source = appService.findStoredWeightProfile(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown weight profile ID: '" + profileId + "'"));
        String newLabel = (body != null && body.label() != null && !body.label().isBlank())
                ? body.label().trim()
                : source.profile().getLabel() + " (Copy)";
        String newId = "copy-" + UUID.randomUUID().toString().substring(0, 8);
        StoredWeightProfile copy = appService.duplicateWeightProfile(source, newId, newLabel);
        return ResponseEntity.status(HttpStatus.CREATED).body(DtoMapper.toStoredWeightProfile(copy));
    }

    @PutMapping("/weights/profiles/{id}/rename")
    public StoredWeightProfileDto renameProfile(
            @PathVariable("id") String profileId,
            @Valid @RequestBody ProfileNameBody body) {
        StoredWeightProfile existing = appService.findStoredWeightProfile(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown weight profile ID: '" + profileId + "'"));
        StoredWeightProfile renamed = appService.renameWeightProfile(existing, profileId, body.label().trim());
        return DtoMapper.toStoredWeightProfile(renamed);
    }

    @DeleteMapping("/weights/profiles/{id}")
    public Map<String, Object> deleteProfile(@PathVariable("id") String profileId) {
        appService.findStoredWeightProfile(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown weight profile ID: '" + profileId + "'"));
        appService.deleteWeightProfile(profileId);
        return Map.of("deleted", true, "profileId", profileId);
    }

    @PostMapping("/weights/profiles/{id}/apply")
    public ApplicationStatusDto applyProfile(
            @PathVariable("id") String profileId,
            @RequestBody(required = false) ApplyProfileBody body) {
        StoredWeightProfile stored = appService.findStoredWeightProfile(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown weight profile ID: '" + profileId + "'"));
        boolean activateAfas = body == null || body.activateAfasPolicy();
        appService.applyWeightProfile(stored.profile(), activateAfas);
        return DtoMapper.toApplicationStatus(appService);
    }

    @PostMapping("/weights/apply-ahp")
    public ApplicationStatusDto applyAhpDirectly(@Valid @RequestBody ApplyAhpBody body) {
        AhpWeightCalculator.CalculationMethod method = body.method() == null
                ? AhpWeightCalculator.CalculationMethod.PRINCIPAL_EIGENVECTOR
                : body.method();
        WeightProfile computed = appService.computeAhpProfile(
                "ahp-live-" + UUID.randomUUID().toString().substring(0, 8),
                "1.0.0",
                "AHP Active Profile",
                body.urgencyVsAging(),
                body.urgencyVsFairnessDebt(),
                body.agingVsFairnessDebt(),
                method,
                false);
        ConsistencyAnalyzer.ConsistencyReport cr = computed.getConsistencyReport().orElseThrow();
        if (cr.warningTriggered() && !body.acknowledgeInconsistency()) {
            throw new IllegalArgumentException(
                    "Consistency ratio CR=" + String.format("%.4f", cr.consistencyRatio())
                            + " >= 0.10. Acknowledge inconsistency before applying.");
        }
        appService.applyWeightProfile(computed, body.activateAfasPolicy());
        return DtoMapper.toApplicationStatus(appService);
    }

    private DomainProfile requireDomain(String domainId) {
        return appService.findDomainProfile(domainId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown domain ID: '" + domainId + "'"));
    }

    private DomainProfileDetailDto toDomainDetail(DomainProfile domain) {
        QueueProfile effectiveProfile = appService.resolveEffectiveQueueProfile(domain);
        DomainConfigRecord override = appService.getDomainConfigOverride(domain.getDomainId()).orElse(null);
        String defaultSchedName = domain.getDefaultSchedulingPolicy().getName();
        if (override != null && override.defaultSchedulingPolicyId() != null) {
            defaultSchedName = PolicyCatalog.SchedulingPolicyOption
                    .fromPolicyName(override.defaultSchedulingPolicyId())
                    .map(opt -> opt.createPolicy().getName())
                    .orElse(defaultSchedName);
        }
        return DtoMapper.toDomainProfileDetail(domain, effectiveProfile, defaultSchedName, override);
    }
}
