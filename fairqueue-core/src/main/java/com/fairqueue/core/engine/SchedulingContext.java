package com.fairqueue.core.engine;

import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.ServiceResource;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable read-only context passed to a {@code SchedulingPolicy} during an allocation opportunity.
 */
public final class SchedulingContext {

    private final Instant evaluationTime;
    private final QueueProfile profile;
    private final List<QueueRequest> eligibleRequests;
    private final Map<String, List<ServiceResource>> compatibleResourcesByRequestId;

    public SchedulingContext(
            Instant evaluationTime,
            QueueProfile profile,
            List<QueueRequest> eligibleRequests,
            Map<String, List<ServiceResource>> compatibleResourcesByRequestId) {
        this.evaluationTime = Objects.requireNonNull(evaluationTime, "evaluationTime must not be null");
        this.profile = Objects.requireNonNull(profile, "profile must not be null");
        this.eligibleRequests = List.copyOf(eligibleRequests);
        Map<String, List<ServiceResource>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, List<ServiceResource>> entry : compatibleResourcesByRequestId.entrySet()) {
            copy.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        this.compatibleResourcesByRequestId = Collections.unmodifiableMap(copy);
    }

    public Instant getEvaluationTime() {
        return evaluationTime;
    }

    public QueueProfile getProfile() {
        return profile;
    }

    public List<QueueRequest> getEligibleRequests() {
        return eligibleRequests;
    }

    public List<ServiceResource> getCompatibleResources(String requestId) {
        return compatibleResourcesByRequestId.getOrDefault(requestId, List.of());
    }

    public List<String> getCompatibleResourceIds(String requestId) {
        return getCompatibleResources(requestId).stream()
                .map(ServiceResource::getResourceId)
                .toList();
    }
}
