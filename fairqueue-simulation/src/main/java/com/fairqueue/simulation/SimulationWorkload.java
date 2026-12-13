package com.fairqueue.simulation;

import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.integration.DomainRequestSpec;
import com.fairqueue.core.integration.DomainResourceSpec;
import com.fairqueue.core.model.ServiceResource;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable workload definition containing identical initial resources and arriving requests
 * so multiple scheduling policies can be compared fairly on the exact same inputs.
 */
public final class SimulationWorkload {

    private final String workloadId;
    private final String title;
    private final String description;
    private final QueueProfile baseProfile;
    private final List<ServiceResource> resources;
    private final List<SimulationRequestSpec> requests;
    private final Set<String> offlineResourceIds;

    public SimulationWorkload(
            String workloadId,
            String title,
            String description,
            QueueProfile baseProfile,
            List<ServiceResource> resources,
            List<SimulationRequestSpec> requests) {
        this(workloadId, title, description, baseProfile, resources, requests, Set.of());
    }

    public SimulationWorkload(
            String workloadId,
            String title,
            String description,
            QueueProfile baseProfile,
            List<ServiceResource> resources,
            List<SimulationRequestSpec> requests,
            Set<String> offlineResourceIds) {
        this.workloadId = Objects.requireNonNull(workloadId, "workloadId must not be null");
        this.title = Objects.requireNonNull(title, "title must not be null");
        this.description = Objects.requireNonNull(description, "description must not be null");
        this.baseProfile = Objects.requireNonNull(baseProfile, "baseProfile must not be null");
        this.resources = List.copyOf(resources);
        this.requests = List.copyOf(requests);
        this.offlineResourceIds = Set.copyOf(offlineResourceIds);
    }

    public static SimulationWorkload fromDomainProfile(DomainProfile domainProfile) {
        Objects.requireNonNull(domainProfile, "domainProfile must not be null");
        List<ServiceResource> resources = new ArrayList<>();
        for (DomainResourceSpec spec : domainProfile.getDefaultResources()) {
            resources.add(domainProfile.getAdapter().toServiceResource(spec));
        }
        List<SimulationRequestSpec> requests = new ArrayList<>();
        for (DomainRequestSpec spec : domainProfile.getIllustrativeSampleRequests()) {
            requests.add(SimulationRequestSpec.fromDomainSpec(spec, domainProfile.getAdapter()));
        }
        return new SimulationWorkload(
                "workload-" + domainProfile.getDomainId(),
                domainProfile.getDomainName() + " Illustrative Workload",
                domainProfile.getDescription(),
                domainProfile.getQueueProfile(),
                resources,
                requests,
                Set.of()
        );
    }

    public String getWorkloadId() {
        return workloadId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public QueueProfile getBaseProfile() {
        return baseProfile;
    }

    public List<ServiceResource> getResources() {
        return resources;
    }

    public List<SimulationRequestSpec> getRequests() {
        return requests;
    }

    public Set<String> getOfflineResourceIds() {
        return offlineResourceIds;
    }
}
