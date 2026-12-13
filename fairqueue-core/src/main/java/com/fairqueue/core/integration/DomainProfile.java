package com.fairqueue.core.integration;

import com.fairqueue.core.algorithm.SchedulingPolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.exception.InvalidProfileException;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Complete, self-contained configuration bundle describing how FairQueue adapts to a specific domain
 * without altering the core scheduling engine.
 */
public final class DomainProfile {

    private final String domainId;
    private final String domainName;
    private final String description;
    private final String disclaimerNote;
    private final List<String> requestCategories;
    private final Map<String, Double> urgencyCategoryScores;
    private final List<DomainResourceSpec> defaultResources;
    private final List<DomainRequestSpec> illustrativeSampleRequests;
    private final QueueProfile queueProfile;
    private final SchedulingPolicy defaultSchedulingPolicy;
    private final DomainAdapter<DomainRequestSpec> adapter;

    public DomainProfile(
            String domainId,
            String domainName,
            String description,
            String disclaimerNote,
            List<String> requestCategories,
            Map<String, Double> urgencyCategoryScores,
            List<DomainResourceSpec> defaultResources,
            List<DomainRequestSpec> illustrativeSampleRequests,
            QueueProfile queueProfile,
            SchedulingPolicy defaultSchedulingPolicy,
            DomainAdapter<DomainRequestSpec> adapter) {
        if (domainId == null || domainId.isBlank()) {
            throw new InvalidProfileException("domainId must not be null or blank");
        }
        if (domainName == null || domainName.isBlank()) {
            throw new InvalidProfileException("domainName must not be null or blank");
        }
        this.domainId = domainId.trim();
        this.domainName = domainName.trim();
        this.description = Objects.requireNonNull(description, "description must not be null").trim();
        this.disclaimerNote = Objects.requireNonNull(disclaimerNote, "disclaimerNote must not be null").trim();
        this.requestCategories = List.copyOf(requestCategories);
        this.urgencyCategoryScores = Map.copyOf(urgencyCategoryScores);
        this.defaultResources = List.copyOf(defaultResources);
        this.illustrativeSampleRequests = List.copyOf(illustrativeSampleRequests);
        this.queueProfile = Objects.requireNonNull(queueProfile, "queueProfile must not be null");
        this.defaultSchedulingPolicy = Objects.requireNonNull(
                defaultSchedulingPolicy, "defaultSchedulingPolicy must not be null");
        this.adapter = Objects.requireNonNull(adapter, "adapter must not be null");

        if (this.requestCategories.isEmpty()) {
            throw new InvalidProfileException("DomainProfile '" + domainId + "' must define request categories");
        }
        if (this.defaultResources.isEmpty()) {
            throw new InvalidProfileException("DomainProfile '" + domainId + "' must define default resources");
        }
    }

    public String getDomainId() {
        return domainId;
    }

    public String getDomainName() {
        return domainName;
    }

    public String getDescription() {
        return description;
    }

    public String getDisclaimerNote() {
        return disclaimerNote;
    }

    public List<String> getRequestCategories() {
        return requestCategories;
    }

    public Map<String, Double> getUrgencyCategoryScores() {
        return urgencyCategoryScores;
    }

    public List<DomainResourceSpec> getDefaultResources() {
        return defaultResources;
    }

    public List<DomainRequestSpec> getIllustrativeSampleRequests() {
        return illustrativeSampleRequests;
    }

    public QueueProfile getQueueProfile() {
        return queueProfile;
    }

    public SchedulingPolicy getDefaultSchedulingPolicy() {
        return defaultSchedulingPolicy;
    }

    public DomainAdapter<DomainRequestSpec> getAdapter() {
        return adapter;
    }

    @Override
    public String toString() {
        return domainName;
    }
}
