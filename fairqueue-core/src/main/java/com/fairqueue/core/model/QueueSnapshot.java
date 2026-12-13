package com.fairqueue.core.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Immutable point-in-time operational snapshot returned by {@code QueueEngine.getSnapshot()}.
 */
public final class QueueSnapshot {

    private final Instant capturedAt;
    private final Instant engineStartedAt;
    private final String profileId;
    private final String schedulingPolicyName;
    private final String resourceSelectionPolicyName;
    private final List<QueueRequest> requests;
    private final List<ServiceResource> resources;
    private final List<AllocationDecisionRecord> decisionHistory;
    private final List<QueueTimelineEvent> timelineEvents;

    public QueueSnapshot(
            Instant capturedAt,
            String profileId,
            String schedulingPolicyName,
            String resourceSelectionPolicyName,
            List<QueueRequest> requests,
            List<ServiceResource> resources,
            List<AllocationDecisionRecord> decisionHistory) {
        this(
                capturedAt,
                capturedAt,
                profileId,
                schedulingPolicyName,
                resourceSelectionPolicyName,
                requests,
                resources,
                decisionHistory,
                List.of()
        );
    }

    public QueueSnapshot(
            Instant capturedAt,
            Instant engineStartedAt,
            String profileId,
            String schedulingPolicyName,
            String resourceSelectionPolicyName,
            List<QueueRequest> requests,
            List<ServiceResource> resources,
            List<AllocationDecisionRecord> decisionHistory,
            List<QueueTimelineEvent> timelineEvents) {
        this.capturedAt = Objects.requireNonNull(capturedAt, "capturedAt must not be null");
        this.engineStartedAt = Objects.requireNonNull(engineStartedAt, "engineStartedAt must not be null");
        this.profileId = Objects.requireNonNull(profileId, "profileId must not be null");
        this.schedulingPolicyName = Objects.requireNonNull(schedulingPolicyName, "schedulingPolicyName must not be null");
        this.resourceSelectionPolicyName = Objects.requireNonNull(
                resourceSelectionPolicyName, "resourceSelectionPolicyName must not be null");
        this.requests = List.copyOf(requests);
        this.resources = List.copyOf(resources);
        this.decisionHistory = List.copyOf(decisionHistory);
        this.timelineEvents = List.copyOf(timelineEvents);
    }

    public Instant getCapturedAt() {
        return capturedAt;
    }

    public Instant getEngineStartedAt() {
        return engineStartedAt;
    }

    public String getProfileId() {
        return profileId;
    }

    public String getSchedulingPolicyName() {
        return schedulingPolicyName;
    }

    public String getResourceSelectionPolicyName() {
        return resourceSelectionPolicyName;
    }

    public List<QueueRequest> getRequests() {
        return requests;
    }

    public List<ServiceResource> getResources() {
        return resources;
    }

    public List<AllocationDecisionRecord> getDecisionHistory() {
        return decisionHistory;
    }

    public List<QueueTimelineEvent> getTimelineEvents() {
        return timelineEvents;
    }

    public List<QueueTimelineEvent> getTimelineEventsForRequest(String requestId) {
        return timelineEvents.stream()
                .filter(event -> event.getRequestId().equals(requestId))
                .toList();
    }

    public int countRequestsByStatus(RequestStatus status) {
        int count = 0;
        for (QueueRequest request : requests) {
            if (request.getStatus() == status) {
                count++;
            }
        }
        return count;
    }

    public int countResourcesByStatus(ResourceStatus status) {
        int count = 0;
        for (ServiceResource resource : resources) {
            if (resource.getStatus() == status) {
                count++;
            }
        }
        return count;
    }

    public int getTotalRequestCount() {
        return requests.size();
    }

    public int getTotalResourceCount() {
        return resources.size();
    }

    public int getWaitingCount() {
        return countRequestsByStatus(RequestStatus.WAITING);
    }

    public int getAssignedCount() {
        return countRequestsByStatus(RequestStatus.ASSIGNED);
    }

    public int getServingCount() {
        return countRequestsByStatus(RequestStatus.SERVING);
    }

    public int getCompletedCount() {
        return countRequestsByStatus(RequestStatus.COMPLETED);
    }

    public int getCancelledCount() {
        return countRequestsByStatus(RequestStatus.CANCELLED);
    }

    public int getExpiredCount() {
        return countRequestsByStatus(RequestStatus.EXPIRED);
    }

    public int getAvailableResourceCount() {
        return countResourcesByStatus(ResourceStatus.AVAILABLE);
    }

    public int getBusyResourceCount() {
        return countResourcesByStatus(ResourceStatus.BUSY);
    }

    public int getOfflineResourceCount() {
        return countResourcesByStatus(ResourceStatus.OFFLINE);
    }
}
