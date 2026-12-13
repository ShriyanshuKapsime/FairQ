package com.fairqueue.simulation;

import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.integration.DomainRequestSpec;
import com.fairqueue.core.integration.DomainResourceSpec;
import com.fairqueue.core.model.ServiceResource;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Persistable user-created scheduling scenario bound to a domain profile.
 */
public record CustomScenario(
        String scenarioId,
        String name,
        String description,
        String domainId,
        List<ScenarioResourceEntry> resources,
        List<ScenarioRequestEntry> requests,
        Instant createdAt,
        Instant updatedAt) {

    public CustomScenario {
        scenarioId = scenarioId == null ? "" : scenarioId.trim();
        name = name == null ? "" : name.trim();
        description = description == null ? "" : description.trim();
        domainId = domainId == null ? "" : domainId.trim();
        Objects.requireNonNull(resources, "resources must not be null");
        Objects.requireNonNull(requests, "requests must not be null");
        resources = List.copyOf(resources);
        requests = List.copyOf(requests);
        createdAt = createdAt == null ? Instant.now() : createdAt;
        updatedAt = updatedAt == null ? createdAt : updatedAt;
    }

    public static CustomScenario fromDomainSample(String scenarioId, String name, DomainProfile profile) {
        Objects.requireNonNull(profile, "profile must not be null");
        List<ScenarioResourceEntry> resEntries = new ArrayList<>();
        for (DomainResourceSpec r : profile.getDefaultResources()) {
            resEntries.add(new ScenarioResourceEntry(
                    r.resourceId(),
                    r.displayName(),
                    profile.getDomainName() + " Resource",
                    r.capabilities(),
                    true,
                    r.roleDescription()));
        }
        List<ScenarioRequestEntry> reqEntries = new ArrayList<>();
        for (DomainRequestSpec q : profile.getIllustrativeSampleRequests()) {
            reqEntries.add(new ScenarioRequestEntry(
                    q.requestId(),
                    q.label(),
                    q.serviceCategory(),
                    q.priorityTier(),
                    q.requiredCapabilities(),
                    q.simulatedArrivalOffsetSeconds(),
                    q.simulatedServiceDurationSeconds(),
                    "Sample scenario item"));
        }
        Instant now = Instant.now();
        return new CustomScenario(
                scenarioId,
                name,
                profile.getDescription(),
                profile.getDomainId(),
                resEntries,
                reqEntries,
                now,
                now);
    }

    public CustomScenario renamed(String newId, String newName, Instant now) {
        return new CustomScenario(newId, newName, description, domainId, resources, requests, createdAt, now);
    }

    public SimulationWorkload toSimulationWorkload(DomainProfile domainProfile) {
        ScenarioValidationResult validation = new ScenarioValidator().validate(this, domainProfile);
        if (!validation.valid()) {
            throw new IllegalArgumentException(String.join(" ", validation.errors()));
        }
        List<ServiceResource> modelResources = new ArrayList<>();
        Set<String> offlineIds = new LinkedHashSet<>();
        for (ScenarioResourceEntry res : resources) {
            modelResources.add(ServiceResource.create(res.resourceId(), res.displayName(), res.capabilities()));
            if (!res.available()) {
                offlineIds.add(res.resourceId());
            }
        }
        List<SimulationRequestSpec> modelRequests = new ArrayList<>();
        for (ScenarioRequestEntry req : requests) {
            DomainRequestSpec domainSpec = new DomainRequestSpec(
                    req.requestId(),
                    req.label(),
                    req.serviceCategory(),
                    req.priorityTier(),
                    req.requiredCapabilities(),
                    req.arrivalOffsetSeconds(),
                    req.serviceDurationSeconds());
            modelRequests.add(SimulationRequestSpec.fromDomainSpec(domainSpec, domainProfile.getAdapter()));
        }
        return new SimulationWorkload(
                scenarioId,
                name,
                description,
                domainProfile.getQueueProfile(),
                modelResources,
                modelRequests,
                offlineIds);
    }
}
